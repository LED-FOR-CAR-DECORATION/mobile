package com.carled.app.presentation.screens.library

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.carled.app.domain.model.DevicePhoto
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val GALLERY_PAGE_SIZE = 8

private object GalleryThumbnailCache {
    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L)
        .coerceIn(4096L, 32768L)
        .toInt()

    val cache: LruCache<Uri, ImageBitmap> = object : LruCache<Uri, ImageBitmap>(maxKb) {
        override fun sizeOf(key: Uri, value: ImageBitmap): Int {
            val bytes = value.height * value.width * 4
            return (bytes / 1024).coerceAtLeast(1)
        }
    }
}

internal fun galleryPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun hasGalleryAccess(context: Context): Boolean =
    galleryPermissions().any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
internal fun DeviceGalleryContent(
    viewModel: ContentLibraryViewModel,
    onPhotoClick: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.galleryState.collectAsState()
    var currentPage by remember { mutableIntStateOf(0) }
    var hasAccess by remember { mutableStateOf(hasGalleryAccess(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAccess = hasGalleryAccess(context)
        permissionDenied = !hasAccess
    }

    LaunchedEffect(hasAccess, currentPage) {
        if (hasAccess) {
            viewModel.loadDeviceGallery(currentPage)
        } else if (!viewModel.galleryPermissionAutoRequested) {
            viewModel.galleryPermissionAutoRequested = true
            permissionLauncher.launch(galleryPermissions())
        }
    }

    val totalPages = ((state.totalCount + GALLERY_PAGE_SIZE - 1) / GALLERY_PAGE_SIZE).coerceAtLeast(1)
    LaunchedEffect(state.totalCount) {
        if (currentPage >= totalPages) {
            currentPage = (totalPages - 1).coerceAtLeast(0)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!hasAccess) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Cho phép ứng dụng đọc ảnh trong điện thoại để chọn ảnh chiếu lên LED.",
                    color = Ink,
                    fontSize = 14.sp
                )
                HardButton(
                    text = "Cấp quyền truy cập ảnh",
                    onClick = { permissionLauncher.launch(galleryPermissions()) },
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
                if (permissionDenied) {
                    HardButton(
                        text = "Mở cài đặt ứng dụng",
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        },
                        filled = false,
                        shadowOffset = HardStyle.CardOffset,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.totalCount > 0) "${state.totalCount} ảnh · Trang ${currentPage + 1}/$totalPages" else "",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
                Row(
                    Modifier
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                        .clickable(
                            enabled = !state.isLoading,
                            role = Role.Button,
                            onClickLabel = "Tải lại kho ảnh",
                            onClick = {
                                GalleryThumbnailCache.cache.evictAll()
                                viewModel.loadDeviceGallery(currentPage)
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Tải lại kho ảnh",
                            tint = Ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text("Tải lại", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            when {
                state.error != null -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    MirageButton(
                        "Thử lại",
                        { viewModel.loadDeviceGallery(currentPage) },
                        Modifier.fillMaxWidth()
                    )
                }

                state.isLoading && state.photos.isEmpty() -> Box(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Ink)
                }

                state.photos.isEmpty() -> EmptyRow("Không tìm thấy ảnh nào trong thư viện điện thoại.")

                else -> {
                    val pagePhotos = remember(state.photos) { state.photos.take(GALLERY_PAGE_SIZE) }
                    val rows = remember(pagePhotos) { pagePhotos.chunked(2) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rows.forEach { rowItems ->
                            val rowKey = rowItems.joinToString("_") { it.id.toString() }
                            key(rowKey) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowItems.forEach { photo ->
                                        DevicePhotoCell(
                                            photo = photo,
                                            onClick = { onPhotoClick(photo) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (totalPages > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GalleryPagerButton(
                                    label = "< Trước",
                                    enabled = !state.isLoading && currentPage > 0,
                                    onClick = { currentPage = (currentPage - 1).coerceAtLeast(0) },
                                    modifier = Modifier.weight(1f).height(40.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .flatSurface(color = GreenLight)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Trang ${currentPage + 1}/$totalPages",
                                        color = Ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                GalleryPagerButton(
                                    label = "Sau >",
                                    enabled = !state.isLoading && currentPage < totalPages - 1,
                                    onClick = { currentPage = (currentPage + 1).coerceAtMost(totalPages - 1) },
                                    modifier = Modifier.weight(1f).height(40.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryPagerButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(
                color = Cream,
                offset = HardStyle.CardOffset,
                borderWidth = 2.dp
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DevicePhotoCell(
    photo: DevicePhoto,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val dimensionsLabel = if (photo.width > 0 && photo.height > 0) {
        "${photo.width}×${photo.height}"
    } else {
        "Ảnh"
    }
    Column(
        modifier
            .hardSurface(color = Cream, borderWidth = HardStyle.Border * 2, shadowColor = Ink)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DevicePhotoThumbnail(
            photo = photo,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        )
        Text(
            text = photo.name,
            color = Ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (photo.isGif) "GIF · $dimensionsLabel" else dimensionsLabel,
            color = MirageMuted,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
internal fun DevicePhotoThumbnail(photo: DevicePhoto, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val cached = remember(photo.uri) { GalleryThumbnailCache.cache.get(photo.uri) }

    val bitmap by produceState(initialValue = cached, photo.uri) {
        if (value != null) return@produceState
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeThumbnail(appContext, photo.uri) }.getOrNull()
        }
        if (decoded != null) {
            GalleryThumbnailCache.cache.put(photo.uri, decoded)
            value = decoded
        }
    }

    Box(
        modifier = modifier.flatSurface(color = Cream, borderWidth = HardStyle.Border),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
        }
    }
}

private fun decodeThumbnail(context: Context, uri: Uri, targetPx: Int = 320): ImageBitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val thumb = resolver.loadThumbnail(uri, Size(targetPx, targetPx), null)
        if (thumb != null) return thumb.asImageBitmap()
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2

    return resolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }?.asImageBitmap()
}