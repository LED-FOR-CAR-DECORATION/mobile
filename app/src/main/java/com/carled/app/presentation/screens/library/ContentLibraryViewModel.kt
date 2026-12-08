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

internal class ContentLibraryViewModel(
    private val repository: CharacterRepository = ServiceLocator.characterRepository,
    private val galleryRepository: DeviceGalleryRepository,
    ble: BleUseCases = ServiceLocator.bleUseCases,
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
    fun setBrightness(percent: Int) = projection.setBrightness(percent)
    fun setContrast(percent: Int) = projection.setContrast(percent)
    fun pan(dx: Float, dy: Float) = projection.pan(dx, dy)

    fun project() = projection.project()
    fun resetEditor() = projection.reset()
}