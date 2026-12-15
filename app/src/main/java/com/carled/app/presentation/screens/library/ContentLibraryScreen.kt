package com.carled.app.presentation.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.HardTabRow
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.RemoteThumbnail
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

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
    var detailCharacter by remember { mutableStateOf<CustomerOwnedCharacterResponse?>(null) }
    var filter by remember { mutableStateOf(PictureFilter.CREATE_DESIGN) }

    val item = selectedItem
    if (item == null) {
        WindowFrame(
            title = "Kho ảnh",
            onClose = back,
            compact = true,
            fillContent = true,
            scrollable = false,
            modifier = Modifier.fillMaxSize()
        ) {
            LibraryTabs(
                viewModel = viewModel,
                filter = filter,
                onFilterChange = { filter = it },
                openCanvas = openCanvas,
                onSelectDraft = { draft ->
                    requireLed { selectedItem = PictureDetailItem.LocalDraft(draft) }
                },
                onSelectCharacter = { character ->
                    detailCharacter = character
                },
                draftsRefreshKey = draftsRefreshKey,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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

    detailCharacter?.let { character ->
        OwnedCharacterDetailModal(
            character = character,
            onDismiss = { detailCharacter = null },
            onProject = {
                detailCharacter = null
                requireLed {
                    selectedItem = PictureDetailItem.OwnedCharacter(character)
                }
            }
        )
    }
}

@Composable
private fun LibraryTabs(
    viewModel: ContentLibraryViewModel,
    filter: PictureFilter,
    onFilterChange: (PictureFilter) -> Unit,
    openCanvas: (String?) -> Unit,
    onSelectDraft: (com.carled.app.presentation.screens.main.PixelDraft) -> Unit,
    onSelectCharacter: (CustomerOwnedCharacterResponse) -> Unit,
    modifier: Modifier = Modifier,
    draftsRefreshKey: Int = 0
) {
    val filters = PictureFilter.entries
    var ownedPage by remember { mutableIntStateOf(0) }
    val ownedCharactersState by viewModel.ownedCharacters.collectAsState()

    LaunchedEffect(filter) { ownedPage = 0 }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HardTabRow(
            tabs = filters.map { it.label },
            selectedIndex = filters.indexOf(filter).coerceAtLeast(0),
            onSelectTab = { index -> onFilterChange(filters[index]) },
            modifier = Modifier.fillMaxWidth()
        )

        when (filter) {
            PictureFilter.CREATE_DESIGN -> {
                CreateDesignContent(
                    openCanvas = openCanvas,
                    onProject = onSelectDraft,
                    externalRefreshKey = draftsRefreshKey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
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
                    pageSize = 4,
                    onPageChange = { ownedPage = it },
                    onRetry = viewModel::loadOwnedCharacters,
                    onSelect = onSelectCharacter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

internal fun ownedCharacterSourceLabel(sourceType: String?): String = when (sourceType?.uppercase()) {
    CustomerOwnedCharacterResponse.SOURCE_COMMISSION -> "Đặt vẽ"
    "SUBSCRIPTION" -> "Gói đăng ký"
    "GRANT" -> "Quà tặng"
    else -> "Mua hàng"
}

@Composable
private fun OwnedCharacterDetailModal(
    character: CustomerOwnedCharacterResponse,
    onDismiss: () -> Unit,
    onProject: () -> Unit
) {
    val sourceLabel = ownedCharacterSourceLabel(character.sourceType)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Chi tiết ảnh",
            onClose = onDismiss,
            compact = true,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Full image container with fixed aspect ratio on Cream background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .flatSurface(color = Cream, borderWidth = 2.dp)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RemoteThumbnail(
                        url = character.previewGifUrl,
                        label = character.characterName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Detail info card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = character.characterName,
                            color = Ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = sourceLabel,
                                color = Ink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    character.productName?.takeIf { it.isNotBlank() && it != character.characterName }?.let {
                        Text("Bộ sản phẩm: $it", color = Ink, fontSize = 13.sp)
                    }
                    if (character.frameCount > 1) {
                        Text(
                            text = "Ảnh động GIF: ${character.frameCount} khung · ${character.frameDelayMs} ms/khung",
                            color = MirageMuted,
                            fontSize = 12.sp
                        )
                    }
                    character.purchasedAt?.takeIf { it.isNotBlank() }?.let { date ->
                        Text(
                            text = "Ngày sở hữu: ${date.take(10)}",
                            color = MirageMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                HardButton(
                    text = "Chiếu ảnh",
                    onClick = onProject,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                )
            }
        }
    }
}
