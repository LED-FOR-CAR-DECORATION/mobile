package com.carled.app.presentation.screens.profile

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.carled.app.R
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun EditProfileScreen(
    viewModel: EditProfileViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onAvatarPicked(uri)
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onCoverPicked(uri)
    }

    EditProfileScreenContent(
        state = uiState,
        onFullNameChange = viewModel::onFullNameChange,
        onPhoneChange = viewModel::onPhoneChange,
        onBirthDateChange = viewModel::onBirthDateChange,
        onPickAvatar = {
            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRemoveAvatar = viewModel::onRemoveAvatar,
        onPickCover = {
            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRemoveCover = viewModel::onRemoveCover,
        onSubmit = viewModel::submit,
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
private fun EditProfileScreenContent(
    state: EditProfileUiState,
    onFullNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onBirthDateChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onPickCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        WindowFrame(
            title = "Chỉnh sửa thông tin cá nhân",
            onClose = onClose,
            compact = true,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .wrapContentHeight()
        ) {
            ProfileImagesEditorCard(
                initial = (state.fullName.trim().ifBlank { state.email }.firstOrNull() ?: '?').uppercase(),
                avatarUrl = state.avatarUrl,
                coverUrl = state.coverUrl,
                uploadingTarget = state.uploadingTarget,
                enabled = !state.isBusy,
                onPickAvatar = onPickAvatar,
                onRemoveAvatar = onRemoveAvatar,
                onPickCover = onPickCover,
                onRemoveCover = onRemoveCover
            )

            Text(
                "Thông tin cá nhân",
                color = Ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Email", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(state.email, color = MirageMuted, fontSize = 15.sp)
                }
            }

            HardTextField(
                value = state.fullName,
                onValueChange = onFullNameChange,
                label = "Họ và tên",
                enabled = !state.isBusy,
                imeAction = ImeAction.Next,
                modifier = Modifier.fillMaxWidth()
            )

            HardTextField(
                value = state.phone,
                onValueChange = onPhoneChange,
                label = "Số điện thoại",
                enabled = !state.isBusy,
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
                modifier = Modifier.fillMaxWidth()
            )

            BirthDateField(
                value = state.birthDate,
                onValueChange = onBirthDateChange,
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            )

            state.errorMessage?.let { Text(it, color = ErrorRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            state.successMessage?.let {
                Text(it, color = GreenDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            HardButton(
                text = "Lưu thay đổi",
                onClick = onSubmit,
                enabled = !state.isBusy,
                loading = state.isSaving,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(min = 160.dp)
            )
        }
    }
}

@Composable
private fun ProfileImagesEditorCard(
    initial: String,
    avatarUrl: String?,
    coverUrl: String?,
    uploadingTarget: String?,
    enabled: Boolean,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onPickCover: () -> Unit,
    onRemoveCover: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Cover banner + overlay actions
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .background(GreenLight)
                .border(0.dp, Color.Transparent)
        ) {
            if (!coverUrl.isNullOrBlank()) {
                ProfileRemoteImage(
                    url = coverUrl,
                    contentDescription = "Ảnh bìa hồ sơ",
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.45f))
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GreenLight.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có ảnh bìa",
                        color = GreenDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactImageActionButton(
                    label = if (coverUrl.isNullOrBlank()) "Thêm ảnh bìa" else "Đổi ảnh bìa",
                    loading = uploadingTarget == "cover",
                    enabled = enabled,
                    icon = { Icon(Icons.Default.Image, contentDescription = null, tint = Ink, modifier = Modifier.size(14.dp)) },
                    onClick = onPickCover
                )
                if (!coverUrl.isNullOrBlank()) {
                    CompactIconRemoveButton(
                        contentDescription = "Xóa ảnh bìa",
                        enabled = enabled,
                        onClick = onRemoveCover
                    )
                }
            }
        }

        // Divider between cover and avatar area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Ink)
        )

        // Avatar preview + action buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .flatSurface(color = GreenLight, borderWidth = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uploadingTarget == "avatar" -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Ink,
                        strokeWidth = 2.dp
                    )
                    !avatarUrl.isNullOrBlank() -> ProfileRemoteImage(
                        url = avatarUrl,
                        contentDescription = "Ảnh đại diện",
                        modifier = Modifier.fillMaxSize(),
                        fallback = {
                            Text(
                                text = initial,
                                color = Ink,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    )
                    else -> Text(
                        text = initial,
                        color = Ink,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Ảnh đại diện & Ảnh bìa",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactImageActionButton(
                        label = if (avatarUrl.isNullOrBlank()) "Thêm ảnh đại diện" else "Đổi ảnh đại diện",
                        loading = uploadingTarget == "avatar",
                        enabled = enabled,
                        icon = { Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Ink, modifier = Modifier.size(14.dp)) },
                        onClick = onPickAvatar
                    )
                    if (!avatarUrl.isNullOrBlank()) {
                        CompactIconRemoveButton(
                            contentDescription = "Xóa ảnh đại diện",
                            enabled = enabled,
                            onClick = onRemoveAvatar
                        )
                    }
                }
            }
        }

        Text(
            text = "PNG, JPG, WEBP hoặc GIF, tối đa 10MB.",
            color = MirageMuted,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        )
    }
}

@Composable
private fun CompactImageActionButton(
    label: String,
    loading: Boolean,
    enabled: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .hardSurface(color = Cream, offset = 2.dp, borderWidth = 1.5.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(13.dp), color = Ink, strokeWidth = 1.8.dp)
        } else {
            icon()
        }
        Text(
            text = label,
            color = Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactIconRemoveButton(
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .hardSurface(color = Color(0xFFFEE2E2), offset = 2.dp, borderWidth = 1.5.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = contentDescription,
            tint = ErrorRed,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
internal fun ProfileRemoteImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .okHttpClient { ServiceLocator.plainHttpClient }
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
    val request = remember(context, url) {
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(true)
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        imageLoader = imageLoader,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Ink, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            }
        },
        error = { fallback() }
    )
}

private fun birthDateFormat(): SimpleDateFormat =
    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }

private fun utcMillisYearsAgo(yearsAgo: Int): Long =
    Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        add(Calendar.YEAR, -yearsAgo)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDateField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Ngày sinh", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Row(
            Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream)
                .clickable(enabled = enabled) { showPicker = true }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value.ifBlank { "dd/MM/yyyy" },
                color = if (value.isBlank()) MirageMuted else Ink,
                fontSize = 15.sp
            )
            Icon(
                painter = painterResource(R.drawable.ic_calendar),
                contentDescription = null,
                tint = Ink
            )
        }
    }

    if (showPicker) {
        val maxSelectableMillis = remember { utcMillisYearsAgo(13) }
        val maxSelectableYear = remember(maxSelectableMillis) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                .apply { timeInMillis = maxSelectableMillis }
                .get(Calendar.YEAR)
        }
        val selectableDates = remember(maxSelectableMillis) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= maxSelectableMillis

                override fun isSelectableYear(year: Int): Boolean =
                    year <= maxSelectableYear
            }
        }

        val initialMillis = remember(value) {
            runCatching { value.takeIf { it.isNotBlank() }?.let { birthDateFormat().parse(it)?.time } }
                .getOrNull()
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = selectableDates
        )

        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onValueChange(birthDateFormat().format(Date(millis)))
                    }
                    showPicker = false
                }) { Text("Chọn") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Hủy") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun EditProfileScreenPreview() {
    EditProfileScreenContent(
        state = EditProfileUiState(email = "user@example.com", fullName = "Nguyễn Văn A", phone = "0901234567", birthDate = "01/01/2000"),
        onFullNameChange = {}, onPhoneChange = {}, onBirthDateChange = {},
        onPickAvatar = {}, onRemoveAvatar = {}, onPickCover = {}, onRemoveCover = {},
        onSubmit = {}, onClose = {}
    )
}
