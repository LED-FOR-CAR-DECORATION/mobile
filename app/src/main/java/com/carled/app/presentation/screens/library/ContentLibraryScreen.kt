package com.carled.app.presentation.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carled.app.core.common.Resource
import com.carled.app.presentation.components.HardTabRow
import com.carled.app.presentation.components.WindowFrame

@Composable
internal fun ContentLibraryScreen(
    viewModel: ContentLibraryViewModel,
    openCanvas: (String?) -> Unit,
    back: () -> Unit = {},
    draftsRefreshKey: Int = 0,
    /** Đảm bảo đã kết nối LED rồi mới chạy hành động chiếu. */
    requireLed: (() -> Unit) -> Unit = { it() }
) {
    var selectedItem by remember { mutableStateOf<PictureDetailItem?>(null) }

    val item = selectedItem
    if (item == null) {
        WindowFrame(
            title = "Thư viện nội dung",
            onClose = back,
            modifier = Modifier.fillMaxSize()
        ) {
            LibraryTabs(
                viewModel = viewModel,
                openCanvas = openCanvas,
                onSelect = { selectedItem = it },
                draftsRefreshKey = draftsRefreshKey
            )
        }
    } else {
        ProjectionEditorScreen(
            viewModel = viewModel,
            item = item,
            requireLed = requireLed,
            onClose = {
                selectedItem = null
                viewModel.resetEditor()
            }
        )
    }
}

@Composable
private fun LibraryTabs(
    viewModel: ContentLibraryViewModel,
    openCanvas: (String?) -> Unit,
    onSelect: (PictureDetailItem) -> Unit,
    modifier: Modifier = Modifier,
    draftsRefreshKey: Int = 0
) {
    val filters = PictureFilter.entries
    var filter by remember { mutableStateOf(PictureFilter.OWNED_CHARACTERS) }
    var ownedPage by remember { mutableIntStateOf(0) }
    val ownedCharactersState by viewModel.ownedCharacters.collectAsState()

    LaunchedEffect(filter) { ownedPage = 0 }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HardTabRow(
            tabs = filters.map { it.label },
            selectedIndex = filters.indexOf(filter).coerceAtLeast(0),
            onSelectTab = { index -> filter = filters[index] },
            modifier = Modifier.fillMaxWidth()
        )

        when (filter) {
            PictureFilter.CREATE_DESIGN -> {
                CreateDesignContent(
                    openCanvas = openCanvas,
                    onProject = { draft -> onSelect(PictureDetailItem.LocalDraft(draft)) },
                    externalRefreshKey = draftsRefreshKey
                )
            }

            PictureFilter.DEVICE_GALLERY -> {
                DeviceGalleryContent(
                    viewModel = viewModel,
                    onPhotoClick = { photo -> onSelect(PictureDetailItem.DeviceImage(photo)) }
                )
            }

            PictureFilter.OWNED_CHARACTERS -> {
                OwnedCharactersHeader(
                    refreshing = ownedCharactersState is Resource.Loading,
                    onRefresh = {
                        ownedPage = 0
                        viewModel.loadOwnedCharacters()
                    }
                )
                OwnedCharactersContent(
                    state = ownedCharactersState,
                    page = ownedPage,
                    onPageChange = { ownedPage = it },
                    onRetry = viewModel::loadOwnedCharacters,
                    onSelect = { character -> onSelect(PictureDetailItem.OwnedCharacter(character)) }
                )
            }
        }
    }
}