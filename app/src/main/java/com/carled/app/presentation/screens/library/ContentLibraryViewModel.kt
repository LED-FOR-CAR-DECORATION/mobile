package com.carled.app.presentation.screens.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.DevicePhoto
import com.carled.app.domain.repository.CharacterRepository
import com.carled.app.domain.repository.DeviceGalleryRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.screens.upload.PanelSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

internal fun quickKey(draft: PixelDraft) = "draft:${draft.id}"
internal fun quickKey(photo: DevicePhoto) = "photo:${photo.id}"

/** Kích thước màn khớp với LED báo về; không khớp thì dùng 64×32 (màn phổ biến nhất). */
internal fun panelSizeFor(width: Int, height: Int): PanelSize =
    PanelSize.entries.firstOrNull { it.width == width && it.height == height } ?: PanelSize.S64x32

internal class ContentLibraryViewModel(
    private val repository: CharacterRepository = ServiceLocator.characterRepository,
    private val galleryRepository: DeviceGalleryRepository,
    private val ble: BleUseCases = ServiceLocator.bleUseCases,
    httpClient: OkHttpClient = ServiceLocator.plainHttpClient
) : ViewModel() {

    private val projection = ProjectionController(viewModelScope, ble, httpClient)
    val editorState: StateFlow<LibraryProjectionEditorState> = projection.state

    private val _ownedCharacters = MutableStateFlow<Resource<List<CustomerOwnedCharacterResponse>>>(Resource.Loading)
    val ownedCharacters: StateFlow<Resource<List<CustomerOwnedCharacterResponse>>> = _ownedCharacters.asStateFlow()

    private val _galleryState = MutableStateFlow(DeviceGalleryState())
    val galleryState: StateFlow<DeviceGalleryState> = _galleryState.asStateFlow()
    private var galleryJob: Job? = null

    var galleryPermissionAutoRequested: Boolean = false

    init {
        loadOwnedCharacters()
    }

    fun loadOwnedCharacters() {
        viewModelScope.launch {
            _ownedCharacters.value = Resource.Loading
            _ownedCharacters.value = repository.getOwnedCharacters()
        }
    }

    fun loadDeviceGallery(page: Int = 0) {
        galleryJob?.cancel()
        _galleryState.update { it.copy(isLoading = true, error = null) }
        galleryJob = viewModelScope.launch {
            try {
                val result = galleryRepository.queryPhotos(page, DEVICE_GALLERY_PAGE_SIZE)
                _galleryState.value = DeviceGalleryState(
                    isLoading = false,
                    page = result.page,
                    totalCount = result.total,
                    photos = result.photos
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                _galleryState.update {
                    it.copy(isLoading = false, error = "Ứng dụng chưa có quyền đọc ảnh trong điện thoại.")
                }
            } catch (e: Exception) {
                _galleryState.update {
                    it.copy(isLoading = false, error = "Không đọc được thư viện ảnh: ${e.message ?: "lỗi không xác định"}")
                }
            }
        }
    }

    fun prepareCharacter(character: CustomerOwnedCharacterResponse) = projection.prepareCharacter(character)
    fun prepareDraft(draft: PixelDraft) = projection.prepareDraft(draft)
    fun prepareDevicePhoto(context: Context, photo: DevicePhoto) = projection.prepareDevicePhoto(context, photo)

    fun setFitMode(mode: FitMode) = projection.setFitMode(mode)
    fun setPanelSize(size: PanelSize) = projection.setPanelSize(size)
    fun pan(dx: Float, dy: Float) = projection.pan(dx, dy)

    fun project() = projection.project()

    // ───── Trình chiếu ảnh (chiếu nhanh từ màn hình chính) ─────

    private val _quickTarget = MutableStateFlow<String?>(null)
    /** Khoá của ảnh vừa chọn để chiếu nhanh ("draft:<id>" / "photo:<id>"), để đánh dấu trên lưới. */
    val quickTarget: StateFlow<String?> = _quickTarget.asStateFlow()

    fun quickProjectDraft(draft: PixelDraft) {
        if (projection.state.value.status.isBusy) return
        _quickTarget.value = quickKey(draft)
        projection.quickProjectDraft(draft, connectedPanelSize())
    }

    fun quickProjectDevicePhoto(context: Context, photo: DevicePhoto) {
        if (projection.state.value.status.isBusy) return
        _quickTarget.value = quickKey(photo)
        projection.quickProjectDevicePhoto(context, photo, connectedPanelSize())
    }

    fun clearQuickProjection() {
        _quickTarget.value = null
        projection.reset()
    }

    private fun connectedPanelSize(): PanelSize {
        val status = ble.getTelemetryStatus().value
        return panelSizeFor(status.panelWidth, status.panelHeight)
    }
    fun resetEditor() = projection.reset()
}