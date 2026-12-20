package com.carled.app.presentation.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.repository.CharacterRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.screens.upload.PanelSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

internal fun quickKey(draft: PixelDraft) = "draft:${draft.id}"

/** Kích thước màn khớp với LED báo về; không khớp thì dùng 64×32 (màn phổ biến nhất). */
internal fun panelSizeFor(width: Int, height: Int): PanelSize =
    PanelSize.entries.firstOrNull { it.width == width && it.height == height } ?: PanelSize.S64x32

internal class ContentLibraryViewModel(
    private val repository: CharacterRepository = ServiceLocator.characterRepository,
    private val ble: BleUseCases = ServiceLocator.bleUseCases,
    httpClient: OkHttpClient = ServiceLocator.plainHttpClient
) : ViewModel() {

    private val projection = ProjectionController(viewModelScope, ble, httpClient)
    val editorState: StateFlow<LibraryProjectionEditorState> = projection.state

    private val _ownedCharacters = MutableStateFlow<Resource<List<CustomerOwnedCharacterResponse>>>(Resource.Loading)
    val ownedCharacters: StateFlow<Resource<List<CustomerOwnedCharacterResponse>>> = _ownedCharacters.asStateFlow()

    init {
        loadOwnedCharacters()

        // Re-fetch automatically whenever something elsewhere in the app
        // (e.g. approving a commission's deliverable card) reports that the
        // owned-character library may have changed, instead of relying on
        // the user tapping "Tải lại" manually.
        viewModelScope.launch {
            ServiceLocator.characterLibraryEvents.collect {
                loadOwnedCharacters()
            }
        }
    }

    fun loadOwnedCharacters() {
        viewModelScope.launch {
            _ownedCharacters.value = Resource.Loading
            _ownedCharacters.value = repository.getOwnedCharacters()
        }
    }

    fun prepareCharacter(character: CustomerOwnedCharacterResponse) = projection.prepareCharacter(character)
    fun prepareDraft(draft: PixelDraft) = projection.prepareDraft(draft)

    fun setFitMode(mode: FitMode) = projection.setFitMode(mode)
    fun setContrast(percent: Int) = projection.setContrast(percent)
    fun pan(dx: Float, dy: Float) = projection.pan(dx, dy)

    fun project() = projection.project()

    // ───── Trình chiếu ảnh (chiếu nhanh từ màn hình chính) ─────

    private val _quickTarget = MutableStateFlow<String?>(null)
    /** Khoá của bản nháp vừa chọn để chiếu nhanh ("draft:<id>"), để đánh dấu trên lưới. */
    val quickTarget: StateFlow<String?> = _quickTarget.asStateFlow()

    fun quickProjectDraft(draft: PixelDraft) {
        if (projection.state.value.status.isBusy) return
        _quickTarget.value = quickKey(draft)
        projection.quickProjectDraft(draft)
    }

    fun clearQuickProjection() {
        _quickTarget.value = null
        projection.reset()
    }

    fun resetEditor() = projection.reset()
}