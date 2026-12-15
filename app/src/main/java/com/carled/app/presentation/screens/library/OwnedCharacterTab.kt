package com.carled.app.presentation.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.RemoteThumbnail
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Ink

@Composable
internal fun OwnedCharactersHeader(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                .clickable(
                    enabled = !refreshing,
                    role = Role.Button,
                    onClickLabel = "Tải lại danh sách Character",
                    onClick = onRefresh
                )
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (refreshing) {
                CircularProgressIndicator(Modifier.size(14.dp), color = Ink, strokeWidth = 2.dp)
            } else {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Tải lại danh sách Character",
                    tint = Ink,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(text = "Tải lại", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun OwnedCharactersContent(
    state: Resource<List<CustomerOwnedCharacterResponse>>,
    page: Int,
    pageSize: Int = 4,
    onPageChange: (Int) -> Unit,
    onRetry: () -> Unit,
    onSelect: (CustomerOwnedCharacterResponse) -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        is Resource.Loading -> Box(
            modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Ink)
        }

        is Resource.Error -> Column(
            modifier = modifier
                .fillMaxWidth()
                .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(state.message, color = MaterialTheme.colorScheme.error)
            MirageButton("Thử lại", onRetry, Modifier.fillMaxWidth())
        }

        is Resource.Success -> {
            if (state.data.isEmpty()) {
                Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    EmptyRow("Bạn chưa sở hữu ảnh nào. Mua trong Store để xem tại đây.")
                }
            } else {
                val totalPages = calculateTotalPages(state.data.size, pageSize)
                val safePage = page.coerceIn(0, totalPages - 1)
                val pageItems = remember(state.data, safePage, pageSize) {
                    state.data.drop(safePage * pageSize).take(pageSize)
                }
                val rows = remember(pageItems) { pageItems.chunked(2) }

                Column(
                    modifier = modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Always allocate 2 equal-height rows for up to 4 items so the screen fits
                    // cleanly on 1 phone viewport with zero scrolling and perfectly aligned cards.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (rowIndex in 0 until 2) {
                            val rowItems = rows.getOrNull(rowIndex).orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (rowItems.isNotEmpty()) {
                                    rowItems.forEach { character ->
                                        OwnedCharacterCell(
                                            character = character,
                                            onClick = { onSelect(character) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HardButton(
                                text = "Trước",
                                onClick = { onPageChange((safePage - 1).coerceAtLeast(0)) },
                                enabled = safePage > 0,
                                filled = false,
                                shadowOffset = HardStyle.SmallOffset,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${safePage + 1} / $totalPages",
                                    color = Ink,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            HardButton(
                                text = "Sau",
                                onClick = { onPageChange((safePage + 1).coerceAtMost(totalPages - 1)) },
                                enabled = safePage < totalPages - 1,
                                filled = true,
                                shadowOffset = HardStyle.SmallOffset,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnedCharacterCell(
    character: CustomerOwnedCharacterResponse,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .hardSurface(color = Cream, borderWidth = 2.dp, shadowColor = Ink)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RemoteThumbnail(
            url = character.previewGifUrl,
            label = character.characterName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        Text(
            text = character.characterName,
            color = Ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = ownedCharacterSourceLabel(character.sourceType),
            color = MirageMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
