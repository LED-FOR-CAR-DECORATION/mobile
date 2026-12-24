package com.carled.app.presentation.screens.reel

import com.carled.app.core.common.httpError
import com.carled.app.core.common.userMessage
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.ImageReel
import com.carled.app.data.local.ImageReelSlide
import com.carled.app.data.local.ImageReelStore
import com.carled.app.data.media.GifFrameReader
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.GifTimeline
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.RemoteThumbnail
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.screens.library.SavedDraftCell
import com.carled.app.presentation.screens.library.calculateTotalPages
import com.carled.app.presentation.screens.library.ownedCharacterSourceLabel
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.screens.upload.PhotoRasterizer
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.UUID

data class ImageReelEditorUiState(
    val reelId: String,
    val isEditing: Boolean,
    val name: String,
    val intervalSeconds: Int = ImageReelStore.DEFAULT_INTERVAL_SECONDS,
    val slides: List<ImageReelSlide> = emptyList(),
    val isProcessingImage: Boolean = false,
    val error: String? = null
) {
    val canAddMore: Boolean get() = slides.size < ImageReelStore.MAX_SLIDES_PER_REEL && !isProcessingImage
    val canSave: Boolean get() = name.isNotBlank() && slides.isNotEmpty() && !isProcessingImage
}

class ImageReelEditorViewModel(
    context: Context,
    reelId: String?,
    accountId: String? = null,
    private val httpClient: OkHttpClient = ServiceLocator.plainHttpClient
) : ViewModel() {

    private val store = ImageReelStore(context, accountId)

    private val _uiState: MutableStateFlow<ImageReelEditorUiState>
    val uiState: StateFlow<ImageReelEditorUiState>

    init {
        val existing = reelId?.takeIf { it.isNotBlank() }?.let { store.reelById(it) }
        val count = store.reels().size
        _uiState = MutableStateFlow(
            if (existing != null) {
                ImageReelEditorUiState(
                    reelId = existing.id,
                    isEditing = true,
                    name = existing.name,
                    intervalSeconds = existing.intervalSeconds,
                    slides = existing.slides
                )
            } else {
                ImageReelEditorUiState(
                    reelId = UUID.randomUUID().toString(),
                    isEditing = false,
                    name = "Cuộn ảnh ${count + 1}",
                    intervalSeconds = ImageReelStore.DEFAULT_INTERVAL_SECONDS,
                    slides = emptyList()
                )
            }
        )
        uiState = _uiState.asStateFlow()
    }

    fun updateName(value: String) {
        _uiState.update { it.copy(name = value.take(32), error = null) }
    }

    fun setIntervalSeconds(seconds: Int) {
        _uiState.update {
            it.copy(
                intervalSeconds = seconds.coerceIn(
                    ImageReelStore.MIN_INTERVAL_SECONDS,
                    ImageReelStore.MAX_INTERVAL_SECONDS
                ),
                error = null
            )
        }
    }

    fun addOrReplaceFromDraft(draft: PixelDraft, replaceIndex: Int?) {
        if (_uiState.value.isProcessingImage) return
        if (replaceIndex == null && _uiState.value.slides.size >= ImageReelStore.MAX_SLIDES_PER_REEL) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        val doc = draft.document
        val normalized = if (doc.width == TARGET_WIDTH && doc.height == TARGET_HEIGHT) {
            doc
        } else {
            PhotoRasterizer.process(
                source = doc.composite().toIntArray(),
                sourceWidth = doc.width,
                sourceHeight = doc.height,
                fit = PhotoFit.CONTAIN,
                targetWidth = TARGET_WIDTH,
                targetHeight = TARGET_HEIGHT
            )
        }
        applySlide(
            ImageReelSlide(
                id = UUID.randomUUID().toString(),
                name = draft.name,
                document = normalized
            ),
            replaceIndex
        )
    }

    fun addMultipleFromDrafts(drafts: List<PixelDraft>) {
        if (_uiState.value.isProcessingImage || drafts.isEmpty()) return
        val remaining = (ImageReelStore.MAX_SLIDES_PER_REEL - _uiState.value.slides.size).coerceAtLeast(0)
        if (remaining == 0) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        val toAdd = drafts.take(remaining).map { draft ->
            val doc = draft.document
            val normalized = if (doc.width == TARGET_WIDTH && doc.height == TARGET_HEIGHT) {
                doc
            } else {
                PhotoRasterizer.process(
                    source = doc.composite().toIntArray(),
                    sourceWidth = doc.width,
                    sourceHeight = doc.height,
                    fit = PhotoFit.CONTAIN,
                    targetWidth = TARGET_WIDTH,
                    targetHeight = TARGET_HEIGHT
                )
            }
            ImageReelSlide(id = UUID.randomUUID().toString(), name = draft.name, document = normalized)
        }
        _uiState.update { state ->
            state.copy(
                slides = (state.slides + toAdd).take(ImageReelStore.MAX_SLIDES_PER_REEL),
                error = null
            )
        }
    }

    fun addMultipleFromOwnedCharacters(characters: List<CustomerOwnedCharacterResponse>) {
        if (_uiState.value.isProcessingImage || characters.isEmpty()) return
        val remaining = (ImageReelStore.MAX_SLIDES_PER_REEL - _uiState.value.slides.size).coerceAtLeast(0)
        if (remaining == 0) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        val batch = characters.take(remaining)
        _uiState.update { it.copy(isProcessingImage = true, error = null) }
        viewModelScope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    batch.map { character ->
                        val req = Request.Builder().url(character.previewGifUrl).get().build()
                        val bytes = httpClient.newCall(req).execute().use { resp ->
                            check(resp.isSuccessful) { httpError("Không tải được ảnh \"${character.characterName}\".", resp.code) }
                            requireNotNull(resp.body?.bytes()) { "Ảnh rỗng." }
                        }
                        ImageReelSlide(
                            id = UUID.randomUUID().toString(),
                            name = character.characterName,
                            document = rasterizeEncodedBytes(bytes)
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        slides = (state.slides + added).take(ImageReelStore.MAX_SLIDES_PER_REEL),
                        isProcessingImage = false,
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingImage = false,
                        error = e.userMessage("Không tải được ảnh từ Kho Web.")
                    )
                }
            }
        }
    }

    fun addMultipleFromPhoneUris(context: Context, uris: List<Uri>) {
        if (_uiState.value.isProcessingImage || uris.isEmpty()) return
        val remaining = (ImageReelStore.MAX_SLIDES_PER_REEL - _uiState.value.slides.size).coerceAtLeast(0)
        if (remaining == 0) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        val baseIndex = _uiState.value.slides.size
        val batch = uris.take(remaining)
        _uiState.update { it.copy(isProcessingImage = true, error = null) }
        viewModelScope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    batch.mapIndexed { offset, uri ->
                        val bytes = context.contentResolver.openInputStream(uri).use { input ->
                            val source = requireNotNull(input) { "Không đọc được file ảnh." }
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = source.read(buf)
                                if (n < 0) break
                                require(out.size() + n <= 8 * 1024 * 1024) { "Ảnh tối đa 8 MB." }
                                out.write(buf, 0, n)
                            }
                            out.toByteArray()
                        }
                        ImageReelSlide(
                            id = UUID.randomUUID().toString(),
                            name = "Ảnh máy #${baseIndex + offset + 1}",
                            document = rasterizeEncodedBytes(bytes)
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        slides = (state.slides + added).take(ImageReelStore.MAX_SLIDES_PER_REEL),
                        isProcessingImage = false,
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingImage = false,
                        error = e.userMessage("Không đọc được ảnh từ điện thoại.")
                    )
                }
            }
        }
    }

    fun addOrReplaceFromOwnedCharacter(character: CustomerOwnedCharacterResponse, replaceIndex: Int?) {
        if (_uiState.value.isProcessingImage) return
        if (replaceIndex == null && _uiState.value.slides.size >= ImageReelStore.MAX_SLIDES_PER_REEL) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        _uiState.update { it.copy(isProcessingImage = true, error = null) }
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(character.previewGifUrl).get().build()
                    val bytes = httpClient.newCall(req).execute().use { resp ->
                        check(resp.isSuccessful) { httpError("Không tải được ảnh.", resp.code) }
                        requireNotNull(resp.body?.bytes()) { "Ảnh rỗng." }
                    }
                    rasterizeEncodedBytes(bytes)
                }
                applySlide(
                    ImageReelSlide(
                        id = UUID.randomUUID().toString(),
                        name = character.characterName,
                        document = doc
                    ),
                    replaceIndex
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingImage = false,
                        error = e.userMessage("Không tải được ảnh từ Kho Web.")
                    )
                }
            }
        }
    }

    fun addOrReplaceFromPhoneUri(context: Context, uri: Uri, replaceIndex: Int?) {
        if (_uiState.value.isProcessingImage) return
        if (replaceIndex == null && _uiState.value.slides.size >= ImageReelStore.MAX_SLIDES_PER_REEL) {
            _uiState.update { it.copy(error = "Mỗi cuộn tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh.") }
            return
        }
        _uiState.update { it.copy(isProcessingImage = true, error = null) }
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri).use { input ->
                        val source = requireNotNull(input) { "Không đọc được file ảnh." }
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = source.read(buf)
                            if (n < 0) break
                            require(out.size() + n <= 8 * 1024 * 1024) { "Ảnh tối đa 8 MB." }
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                    rasterizeEncodedBytes(bytes)
                }
                val slideNumber = (replaceIndex ?: _uiState.value.slides.size) + 1
                applySlide(
                    ImageReelSlide(
                        id = UUID.randomUUID().toString(),
                        name = "Ảnh máy #$slideNumber",
                        document = doc
                    ),
                    replaceIndex
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingImage = false,
                        error = e.userMessage("Không đọc được ảnh từ điện thoại.")
                    )
                }
            }
        }
    }

    fun removeSlide(slideId: String) {
        _uiState.update { state ->
            state.copy(slides = state.slides.filterNot { it.id == slideId }, error = null)
        }
    }

    fun moveSlide(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.slides.indices || target !in state.slides.indices) return@update state
            val list = state.slides.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(slides = list, error = null)
        }
    }

    fun save(onSaved: () -> Unit) {
        val state = _uiState.value
        if (!state.canSave) return
        try {
            store.save(
                ImageReel(
                    id = state.reelId,
                    name = state.name.trim(),
                    intervalSeconds = state.intervalSeconds,
                    slides = state.slides
                )
            )
            onSaved()
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.userMessage("Không lưu được cuộn ảnh.")) }
        }
    }

    fun deleteReel(onDeleted: () -> Unit) {
        val state = _uiState.value
        if (!state.isEditing) return
        try {
            store.delete(state.reelId)
            onDeleted()
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.userMessage("Không xóa được cuộn ảnh.")) }
        }
    }

    private fun applySlide(slide: ImageReelSlide, replaceIndex: Int?) {
        _uiState.update { state ->
            val updated = state.slides.toMutableList()
            if (replaceIndex != null && replaceIndex in updated.indices) {
                updated[replaceIndex] = slide
            } else if (updated.size < ImageReelStore.MAX_SLIDES_PER_REEL) {
                updated += slide
            }
            state.copy(slides = updated, isProcessingImage = false, error = null)
        }
    }

    private fun rasterizeEncodedBytes(bytes: ByteArray): PixelDocument {
        val bitmap: Bitmap = if (GifTimeline.isGif(bytes.take(6).toByteArray())) {
            val frames = GifFrameReader.read(bytes).first
            require(frames.isNotEmpty()) { "GIF không có khung hình hợp lệ." }
            frames.first()
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Định dạng ảnh chưa được hỗ trợ." }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
            requireNotNull(
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
            ) { "Không giải mã được ảnh." }
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return PhotoRasterizer.process(
            source = pixels,
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            fit = PhotoFit.CONTAIN,
            targetWidth = TARGET_WIDTH,
            targetHeight = TARGET_HEIGHT
        )
    }

    companion object {
        private const val TARGET_WIDTH = 64
        private const val TARGET_HEIGHT = 32
    }
}

private enum class ReelSourceTab { MENU, DIY, OWNED }

@Composable
fun ImageReelEditorScreen(
    vm: ImageReelEditorViewModel,
    back: () -> Unit
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()

    // null = closed; -1 = add new slide; >= 0 = replace existing slide at index
    var pickerTargetIndex by remember { mutableStateOf<Int?>(null) }
    var pendingPhoneTargetIndex by remember { mutableStateOf<Int?>(null) }

    val guideController = LocalUserGuideController.current
    LaunchedEffect(guideController, pickerTargetIndex) {
        guideController?.setActivityScreenContext(
            if (pickerTargetIndex == null) GuideScreenContext.REEL_EDITOR else GuideScreenContext.NONE
        )
    }

    val phonePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = pendingPhoneTargetIndex
        pendingPhoneTargetIndex = null
        if (uri != null && target != null) {
            vm.addOrReplaceFromPhoneUri(context, uri, replaceIndex = target.takeIf { it >= 0 })
        }
    }
    val phoneMultiPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = ImageReelStore.MAX_SLIDES_PER_REEL)
    ) { uris ->
        pendingPhoneTargetIndex = null
        if (uris.isNotEmpty()) {
            vm.addMultipleFromPhoneUris(context, uris)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = if (state.isEditing) "Sửa cuộn ảnh" else "Tạo cuộn ảnh",
            onClose = back,
            compact = true,
            fillContent = true,
            modifier = Modifier.fillMaxSize(),
            footer = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.error?.let { msg ->
                        Text(
                            text = msg,
                            color = ErrorRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.isEditing) {
                            HardButton(
                                text = "Xóa cuộn",
                                onClick = { vm.deleteReel(back) },
                                enabled = !state.isProcessingImage,
                                filled = false,
                                shadowOffset = HardStyle.SmallOffset,
                                modifier = Modifier
                                    .weight(0.75f)
                                    .height(46.dp)
                            )
                        }
                        HardButton(
                            text = "Lưu cuộn ảnh",
                            onClick = { vm.save(back) },
                            enabled = state.canSave,
                            loading = state.isProcessingImage,
                            filled = true,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(46.dp)
                                .guideTarget(GuideTargetId.REEL_SAVE_BUTTON)
                        )
                    }
                }
            }
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = vm::updateName,
                singleLine = true,
                label = { Text("Tên cuộn ảnh", color = Ink, fontSize = 12.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                    focusedBorderColor = Ink,
                    unfocusedBorderColor = Ink
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Compact slide duration row: 1s, 2s, 3s presets + custom seconds input
            var customIntervalText by remember(state.reelId) {
                mutableStateOf(
                    if (state.intervalSeconds !in ImageReelStore.PRESET_INTERVAL_SECONDS) {
                        state.intervalSeconds.toString()
                    } else {
                        ""
                    }
                )
            }
            val isCustomActive = customIntervalText.isNotEmpty() ||
                state.intervalSeconds !in ImageReelStore.PRESET_INTERVAL_SECONDS

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Đổi ảnh sau:",
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                ImageReelStore.PRESET_INTERVAL_SECONDS.forEach { sec ->
                    val selected = !isCustomActive && state.intervalSeconds == sec
                    Box(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(34.dp)
                            .flatSurface(
                                color = if (selected) Green else Cream,
                                borderWidth = if (selected) 2.dp else 1.5.dp
                            )
                            .clickable {
                                customIntervalText = ""
                                vm.setIntervalSeconds(sec)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${sec}s",
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1.35f)
                        .height(34.dp)
                        .flatSurface(
                            color = if (isCustomActive) GreenLight else Color.White,
                            borderWidth = if (isCustomActive) 2.dp else 1.5.dp
                        )
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (customIntervalText.isEmpty()) {
                            Text(
                                text = "Nhập",
                                color = MirageMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = customIntervalText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).trimStart('0').take(2)
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && parsed > ImageReelStore.MAX_INTERVAL_SECONDS) {
                                    customIntervalText = ImageReelStore.MAX_INTERVAL_SECONDS.toString()
                                    vm.setIntervalSeconds(ImageReelStore.MAX_INTERVAL_SECONDS)
                                } else {
                                    customIntervalText = digits
                                    if (parsed != null && parsed >= ImageReelStore.MIN_INTERVAL_SECONDS) {
                                        vm.setIntervalSeconds(parsed)
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            ),
                            cursorBrush = SolidColor(Ink),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = "s",
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            DeviceSection(
                title = "Ảnh trong cuộn (${state.slides.size}/${ImageReelStore.MAX_SLIDES_PER_REEL})",
                onAdd = if (state.canAddMore) { { pickerTargetIndex = -1 } } else null
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.isProcessingImage) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .flatSurface(color = Cream)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Ink
                            )
                            Text("Đang xử lý ảnh…", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (state.slides.isEmpty()) {
                        EmptyRow("Chưa có ảnh nào. Nhấn \"+ Thêm ảnh\" để thêm (tối đa ${ImageReelStore.MAX_SLIDES_PER_REEL} ảnh).")
                    } else {
                        state.slides.forEachIndexed { index, slide ->
                            ReelSlideRow(
                                index = index,
                                total = state.slides.size,
                                slide = slide,
                                enabled = !state.isProcessingImage,
                                onMoveUp = { vm.moveSlide(index, -1) },
                                onMoveDown = { vm.moveSlide(index, +1) },
                                onEdit = { pickerTargetIndex = index },
                                onDelete = { vm.removeSlide(slide.id) }
                            )
                        }
                    }

                    if (state.canAddMore) {
                        HardButton(
                            text = "+ Thêm ảnh",
                            onClick = { pickerTargetIndex = -1 },
                            filled = false,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .guideTarget(GuideTargetId.REEL_ADD_IMAGES)
                        )
                    }
                }
            }
        }
    }

    pickerTargetIndex?.let { targetIndex ->
        val maxSelectable = if (targetIndex >= 0) {
            1
        } else {
            (ImageReelStore.MAX_SLIDES_PER_REEL - state.slides.size).coerceAtLeast(1)
        }
        ReelImageSourceDialog(
            title = if (targetIndex >= 0) "Sửa ảnh #${targetIndex + 1}" else "Thêm ảnh vào cuộn",
            maxSelectable = maxSelectable,
            onDismiss = { pickerTargetIndex = null },
            onSelectDrafts = { drafts ->
                pickerTargetIndex = null
                if (targetIndex >= 0) {
                    drafts.firstOrNull()?.let { vm.addOrReplaceFromDraft(it, replaceIndex = targetIndex) }
                } else {
                    vm.addMultipleFromDrafts(drafts)
                }
            },
            onSelectOwnedList = { characters ->
                pickerTargetIndex = null
                if (targetIndex >= 0) {
                    characters.firstOrNull()?.let { vm.addOrReplaceFromOwnedCharacter(it, replaceIndex = targetIndex) }
                } else {
                    vm.addMultipleFromOwnedCharacters(characters)
                }
            },
            onPickPhone = {
                pickerTargetIndex = null
                pendingPhoneTargetIndex = targetIndex
                if (maxSelectable > 1) {
                    phoneMultiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else {
                    phonePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        )
    }
}

@Composable
private fun ReelSlideRow(
    index: Int,
    total: Int,
    slide: ImageReelSlide,
    enabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "${index + 1}",
            color = Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.width(18.dp)
        )
        Box(
            modifier = Modifier
                .width(72.dp)
                .height(38.dp)
                .background(MirageInk)
                .border(1.dp, Ink),
            contentAlignment = Alignment.Center
        ) {
            PixelPreview(
                document = slide.document,
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            text = slide.name,
            color = Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (total > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .flatSurface(color = if (index > 0) Color.White else Cream, borderWidth = 1.dp)
                        .clickable(enabled = enabled && index > 0, onClick = onMoveUp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        contentDescription = "Lên",
                        tint = if (index > 0) Ink else MirageMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .flatSurface(color = if (index < total - 1) Color.White else Cream, borderWidth = 1.dp)
                        .clickable(enabled = enabled && index < total - 1, onClick = onMoveDown),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.ArrowDownward,
                        contentDescription = "Xuống",
                        tint = if (index < total - 1) Ink else MirageMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .flatSurface(color = GreenLight, borderWidth = HardStyle.Border)
                .clickable(enabled = enabled, onClick = onEdit),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Sửa ảnh",
                tint = Ink,
                modifier = Modifier.size(16.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                .clickable(enabled = enabled, onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Xóa ảnh",
                tint = ErrorRed,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

private const val ReelOwnedPageSize = 4

@Composable
private fun ReelImageSourceDialog(
    title: String,
    maxSelectable: Int,
    onDismiss: () -> Unit,
    onSelectDrafts: (List<PixelDraft>) -> Unit,
    onSelectOwnedList: (List<CustomerOwnedCharacterResponse>) -> Unit,
    onPickPhone: () -> Unit
) {
    val context = LocalContext.current
    val multiSelect = maxSelectable > 1
    var currentTab by remember { mutableStateOf(ReelSourceTab.MENU) }
    var drafts by remember { mutableStateOf<List<PixelDraft>>(emptyList()) }
    var ownedState by remember { mutableStateOf<Resource<List<CustomerOwnedCharacterResponse>>>(Resource.Loading) }
    var selectedDraftIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedOwnedIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var ownedPage by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentTab) {
        if (currentTab == ReelSourceTab.DIY) {
            selectedDraftIds = emptyList()
            drafts = withContext(Dispatchers.IO) {
                runCatching {
                    PixelDraftStore(
                        context,
                        ServiceLocator.diyDesignPlanProvider,
                        ServiceLocator.userPreferences.getUserId()
                    ).drafts()
                }.getOrDefault(emptyList())
            }
        } else if (currentTab == ReelSourceTab.OWNED) {
            selectedOwnedIds = emptyList()
            ownedPage = 0
            ownedState = Resource.Loading
            ownedState = ServiceLocator.characterRepository.getOwnedCharacters()
        }
    }

    val dialogTitle = when (currentTab) {
        ReelSourceTab.MENU -> title
        ReelSourceTab.DIY -> "Kho tự thiết kế (DIY)"
        ReelSourceTab.OWNED -> "Kho ảnh đã mua"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = dialogTitle,
            onClose = onDismiss,
            compact = true,
            scrollable = false,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 430.dp)
                .heightIn(max = 580.dp),
            footer = when {
                multiSelect && currentTab == ReelSourceTab.DIY && drafts.isNotEmpty() -> {
                    {
                        HardButton(
                            text = if (selectedDraftIds.isEmpty()) "Chọn ảnh (tối đa $maxSelectable)" else "Thêm ${selectedDraftIds.size} ảnh",
                            onClick = {
                                val byId = drafts.associateBy { it.id }
                                val ordered = selectedDraftIds.mapNotNull { byId[it] }
                                if (ordered.isNotEmpty()) onSelectDrafts(ordered)
                            },
                            enabled = selectedDraftIds.isNotEmpty(),
                            filled = true,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        )
                    }
                }
                multiSelect && currentTab == ReelSourceTab.OWNED && ownedState is Resource.Success && (ownedState as Resource.Success).data.isNotEmpty() -> {
                    {
                        val allOwned = (ownedState as Resource.Success).data
                        HardButton(
                            text = if (selectedOwnedIds.isEmpty()) "Chọn ảnh (tối đa $maxSelectable)" else "Thêm ${selectedOwnedIds.size} ảnh",
                            onClick = {
                                val byId = allOwned.associateBy { it.characterId }
                                val ordered = selectedOwnedIds.mapNotNull { byId[it] }
                                if (ordered.isNotEmpty()) onSelectOwnedList(ordered)
                            },
                            enabled = selectedOwnedIds.isNotEmpty(),
                            filled = true,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        )
                    }
                }
                else -> null
            }
        ) {
            if (currentTab != ReelSourceTab.MENU) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .flatSurface(color = Cream, borderWidth = 1.5.dp)
                            .clickable { currentTab = ReelSourceTab.MENU }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Ink,
                            modifier = Modifier.size(15.dp)
                        )
                        Text("Quay lại", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (multiSelect) {
                        val pickedCount = if (currentTab == ReelSourceTab.DIY) selectedDraftIds.size else selectedOwnedIds.size
                        Text(
                            text = "Đã chọn $pickedCount/$maxSelectable",
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            when (currentTab) {
                ReelSourceTab.MENU -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(106.dp)
                                    .hardSurface(color = GreenLight, offset = HardStyle.SmallOffset, borderWidth = 2.dp)
                                    .clickable { currentTab = ReelSourceTab.DIY }
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.Brush, null, tint = Ink, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("Kho DIY", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(106.dp)
                                    .hardSurface(color = GreenLight, offset = HardStyle.SmallOffset, borderWidth = 2.dp)
                                    .clickable { currentTab = ReelSourceTab.OWNED }
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.Storefront, null, tint = Ink, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("Kho ảnh mua", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hardSurface(color = GreenLight, offset = HardStyle.SmallOffset, borderWidth = 2.dp)
                                .clickable(onClick = onPickPhone)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, null, tint = Ink, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (multiSelect) "Thư viện điện thoại (chọn nhiều)" else "Thư viện điện thoại",
                                color = Ink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                ReelSourceTab.DIY -> {
                    if (drafts.isEmpty()) {
                        EmptyRow("Chưa có bản vẽ DIY nào.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(drafts, key = { it.id }) { draft ->
                                val order = selectedDraftIds.indexOf(draft.id)
                                val selected = order >= 0
                                Box(modifier = Modifier.aspectRatio(0.95f)) {
                                    SavedDraftCell(
                                        draft = draft,
                                        onClick = {
                                            if (!multiSelect) {
                                                onSelectDrafts(listOf(draft))
                                            } else {
                                                selectedDraftIds = if (selected) {
                                                    selectedDraftIds - draft.id
                                                } else if (selectedDraftIds.size < maxSelectable) {
                                                    selectedDraftIds + draft.id
                                                } else {
                                                    selectedDraftIds
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (multiSelect && selected) {
                                        SelectionOrderBadge(
                                            order = order + 1,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ReelSourceTab.OWNED -> {
                    when (val state = ownedState) {
                        is Resource.Loading -> Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Ink)
                        }
                        is Resource.Error -> Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            EmptyRow(state.message)
                        }
                        is Resource.Success -> {
                            val characters = state.data
                            if (characters.isEmpty()) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    EmptyRow("Chưa có ảnh nào trong Kho ảnh mua.")
                                }
                            } else {
                                val totalPages = calculateTotalPages(characters.size, ReelOwnedPageSize)
                                val safePage = ownedPage.coerceIn(0, totalPages - 1)
                                val fromIndex = (safePage * ReelOwnedPageSize).coerceAtMost(characters.size)
                                val toIndex = (fromIndex + ReelOwnedPageSize).coerceAtMost(characters.size)
                                val pageItems = characters.subList(fromIndex, toIndex)
                                val rows = pageItems.chunked(2)

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Exact 2x2 grid copied from Kho ảnh (OwnedCharacterTab) — 4 items per page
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
                                                    rowItems.forEach { ch ->
                                                        val order = selectedOwnedIds.indexOf(ch.characterId)
                                                        val selected = order >= 0
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                        ) {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .hardSurface(
                                                                        color = if (selected) GreenLight else Cream,
                                                                        borderWidth = 2.dp,
                                                                        shadowColor = Ink
                                                                    )
                                                                    .clickable {
                                                                        if (!multiSelect) {
                                                                            onSelectOwnedList(listOf(ch))
                                                                        } else {
                                                                            selectedOwnedIds = if (selected) {
                                                                                selectedOwnedIds - ch.characterId
                                                                            } else if (selectedOwnedIds.size < maxSelectable) {
                                                                                selectedOwnedIds + ch.characterId
                                                                            } else {
                                                                                selectedOwnedIds
                                                                            }
                                                                        }
                                                                    }
                                                                    .padding(8.dp),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                RemoteThumbnail(
                                                                    url = ch.previewGifUrl,
                                                                    label = ch.characterName,
                                                                    contentScale = ContentScale.Fit,
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .weight(1f)
                                                                )
                                                                Text(
                                                                    text = ch.characterName,
                                                                    color = Ink,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = ownedCharacterSourceLabel(ch.sourceType),
                                                                    color = MirageMuted,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            if (multiSelect && selected) {
                                                                SelectionOrderBadge(
                                                                    order = order + 1,
                                                                    modifier = Modifier
                                                                        .align(Alignment.TopEnd)
                                                                        .padding(6.dp)
                                                                )
                                                            }
                                                        }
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

                                    // Pagination bar mirroring Kho ảnh: Trước | 1 / N | Sau
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HardButton(
                                            text = "Trước",
                                            onClick = { ownedPage = (safePage - 1).coerceAtLeast(0) },
                                            enabled = safePage > 0,
                                            filled = false,
                                            shadowOffset = HardStyle.SmallOffset,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                            onClick = { ownedPage = (safePage + 1).coerceAtMost(totalPages - 1) },
                                            enabled = safePage < totalPages - 1,
                                            filled = true,
                                            shadowOffset = HardStyle.SmallOffset,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionOrderBadge(
    order: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(Green, CircleShape)
            .border(1.5.dp, Ink, CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = Ink,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = "$order",
            color = Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
