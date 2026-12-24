package com.carled.app.presentation.screens.marquee

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.delay
import kotlin.math.max

private data class ProfileComparableSettings(
    val text: String,
    val size: Int,
    val speed: Int,
    val mode: String,
    val r: Int,
    val g: Int,
    val b: Int,
    val rainbow: Boolean,
    val blinkSpeed: Int
)

private fun MarqueeUiState.toComparableSettings() = ProfileComparableSettings(
    text = text,
    size = size.coerceIn(1, 2),
    speed = speed,
    mode = scrollMode,
    r = r,
    g = g,
    b = b,
    rainbow = rainbow,
    blinkSpeed = blinkSpeed
)

private fun TextProfile.toComparableSettings() = ProfileComparableSettings(
    text = text,
    size = size.coerceIn(1, 2),
    speed = speed,
    mode = mode,
    r = r,
    g = g,
    b = b,
    rainbow = rainbow,
    blinkSpeed = blinkSpeed
)

@Composable
fun MirageMarqueeScreen(
    vm: MarqueeViewModel,
    back: () -> Unit,
    onOpenDeviceInfo: () -> Unit = {},
    initialChoosing: Boolean = false
) {
    val state by vm.uiState.collectAsState()
    val connection by vm.connection.collectAsState()
    val profiles by vm.profiles.collectAsState()

    val selectedCanvas by vm.canvasSize.collectAsState()
    val effectiveSize = state.size.coerceIn(1, 2)

    val layout = remember(state.text, effectiveSize, selectedCanvas.width, selectedCanvas.height) {
        MarqueeLayout.fit(state.text, effectiveSize, selectedCanvas.width, selectedCanvas.height)
    }
    val static = state.scrollMode != "scroll_left"
    val valid = state.text.isNotBlank() && state.text.all { it.code in 32..126 }
    val connected = connection is ConnectionState.Connected
    val canSend = connected && !state.isSending && valid && (!static || layout.fits)
    val enabled = !state.isSending

    var showMenuSheet by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }

    var choosing by remember(initialChoosing) { mutableStateOf(initialChoosing) }
    var saving by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<TextProfile?>(null) }
    var upgrade by remember { mutableStateOf(false) }
    var pendingSwitchProfile by remember { mutableStateOf<TextProfile?>(null) }
    var saveAfterUnsavedPrompt by remember { mutableStateOf(false) }

    val profileSettingsEnabled = enabled
    val editable = !profiles.busy && !state.isSending
    val selected = profiles.entries.firstOrNull { it.id == profiles.selectedId }
    val contentValid = valid && (!static || layout.fits)

    val baselineSettings = remember(selected?.id, selected) {
        selected?.toComparableSettings() ?: MarqueeUiState().toComparableSettings()
    }
    val hasProfileChanges = remember(state, baselineSettings) {
        state.toComparableSettings() != baselineSettings
    }

    var dialogNameInput by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshPlan()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(state.isSending) { }

    var scrollOffset by remember { mutableIntStateOf(0) }
    var blinkLit by remember { mutableStateOf(true) }
    var rainbowHue by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.scrollMode, state.speed, state.text) {
        scrollOffset = 0
        if (state.scrollMode == "scroll_left") {
            while (true) {
                delay((130L - (state.speed.coerceIn(1, 100) * 1.1f).toLong()).coerceAtLeast(16L))
                scrollOffset += 1
            }
        }
    }

    LaunchedEffect(state.scrollMode, state.blinkSpeed) {
        blinkLit = true
        if (state.scrollMode == "blink") {
            val halfPeriod = (MarqueeViewModel.blinkDelayMs(state.blinkSpeed) / 2).coerceAtLeast(75)
            while (true) {
                delay(halfPeriod.toLong())
                blinkLit = !blinkLit
            }
        }
    }

    LaunchedEffect(layout.fits, state.scrollMode) {
        if (!layout.fits && state.scrollMode != "scroll_left") {
            vm.updateScrollMode("scroll_left")
        }
    }

    LaunchedEffect(state.rainbow) {
        if (state.rainbow) {
            while (true) {
                delay(40L)
                rainbowHue = (rainbowHue + 5f) % 360f
            }
        } else {
            rainbowHue = 0f
        }
    }

    val activeColorInt = remember(state.r, state.g, state.b, state.rainbow, rainbowHue) {
        if (state.rainbow) AndroidColor.HSVToColor(floatArrayOf(rainbowHue, 1f, 1f))
        else AndroidColor.rgb(state.r, state.g, state.b)
    }

    val previewDoc = remember(
        state.text,
        effectiveSize,
        state.scrollMode,
        activeColorInt,
        scrollOffset,
        blinkLit,
        layout,
        selectedCanvas.width,
        selectedCanvas.height
    ) {
        when (state.scrollMode) {
            "scroll_left" -> MarqueeLayout.scrollingPreview(
                text = state.text,
                size = effectiveSize,
                color = activeColorInt,
                offsetColumns = scrollOffset,
                width = selectedCanvas.width,
                height = selectedCanvas.height
            )
            "blink" -> if (blinkLit) layout.render(activeColorInt)
            else PixelDocument(selectedCanvas.width, selectedCanvas.height)
            else -> layout.render(activeColorInt)
        }
    }

    val previewAspect = remember(selectedCanvas) {
        (selectedCanvas.width.toFloat() / max(1, selectedCanvas.height).toFloat()).coerceIn(0.5f, 4f)
    }

    val isEditingProfile = selected != null
    val canSaveProfile = editable && contentValid &&
            (if (isEditingProfile) true else profiles.entries.size < profiles.plan.limit)

    val completeProfileSwitch: (TextProfile) -> Unit = { target ->
        pendingSwitchProfile = null
        choosing = false
        vm.selectProfile(target.id)
    }

    val requestProfileSwitch: (TextProfile) -> Unit = { target ->
        if (target.id != profiles.selectedId) {
            if (hasProfileChanges) {
                pendingSwitchProfile = target
            } else {
                completeProfileSwitch(target)
            }
        }
    }

    val triggerSaveProfile: () -> Unit = {
        if (selected != null) {
            if (hasProfileChanges) {
                vm.saveProfile(selected.name, update = true) {
                    back()
                }
            }
        } else {
            vm.prepareNewProfile()
            updating = false
            dialogNameInput = ""
            saving = true
        }
    }

    val triggerRenameProfile: () -> Unit = {
        if (selected != null) {
            updating = true
            dialogNameInput = selected.name
            vm.clearProfileError()
            saving = true
        }
    }

    val sendWithSelectedCanvas: () -> Unit = {
        vm.sendMarquee(targetWidth = selectedCanvas.width, targetHeight = selectedCanvas.height)
    }

    val guideController = LocalUserGuideController.current
    val isMarqueeSurface = !showMenuSheet &&
        !showColorDialog &&
        !choosing &&
        !saving &&
        deleting == null &&
        !upgrade &&
        pendingSwitchProfile == null

    LaunchedEffect(guideController, isMarqueeSurface) {
        guideController?.setActivityScreenContext(
            if (isMarqueeSurface) GuideScreenContext.MARQUEE_EDITOR else GuideScreenContext.NONE
        )
    }

    Scaffold(
        containerColor = Ink,
        bottomBar = {
            Box(modifier = Modifier.guideTarget(GuideTargetId.MARQUEE_BOTTOM_BAR)) {
                MarqueeBottomBar(
                    r = state.r,
                    g = state.g,
                    b = state.b,
                    scrollMode = state.scrollMode,
                    speed = state.speed,
                    blinkSpeed = state.blinkSpeed,
                    isSending = state.isSending,
                    enabled = enabled,
                    canSend = canSend,
                    staticModesFit = layout.fits,
                    sizeLabel = "${selectedCanvas.width}×${selectedCanvas.height}",
                    hasProfiles = vm.hasProfiles,
                    profileSettingsEnabled = profileSettingsEnabled,
                    isEditingProfile = isEditingProfile,
                    hasProfileChanges = hasProfileChanges,
                    canSaveProfile = canSaveProfile,
                    onSaveProfile = triggerSaveProfile,
                    onOpenColor = { showColorDialog = true },
                    onSelectMode = vm::updateScrollMode,
                    onSpeedChange = vm::updateSpeed,
                    onBlinkSpeedChange = vm::updateBlinkSpeed,
                    onSend = sendWithSelectedCanvas,
                    onOpenMenu = { showMenuSheet = true },
                    onSwitchProfile = { vm.clearProfileError(); choosing = true }
                )
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Ink)
        ) {
            val bodyHeight = (maxHeight - 40.dp).coerceAtLeast(0.dp)

            WindowFrame(
                title = selected?.name?.ifBlank { null } ?: "Chạy mẫu chữ",
                onClose = {
                    if (enabled) {
                        vm.resetUiState()
                        back()
                    }
                },
                initialName = selected?.name.orEmpty(),
                onSaveTitle = if (editable && selected != null) { newName ->
                    vm.saveProfile(newName, update = true) {}
                } else null,
                modifier = Modifier.fillMaxSize()
            ){
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = bodyHeight)
                        .background(Color(0xFF23261F))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MarqueePreviewSection(
                        previewDoc = previewDoc,
                        previewAspect = previewAspect,
                        layout = layout,
                        staticMode = static,
                        scrollMode = state.scrollMode,
                        size = effectiveSize,
                        connected = connected
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .guideTarget(GuideTargetId.MARQUEE_INPUT_AREA),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MarqueeLetterSizeDropdown(
                            size = effectiveSize,
                            enabled = enabled,
                            onSizeChange = vm::updateSize
                        )
                        MarqueeInputSection(
                            text = state.text,
                            enabled = enabled,
                            onTextChange = vm::updateText
                        )
                    }
                    if (state.isSending) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = GreenLight,
                            trackColor = Color(0xFF1A221B)
                        )
                    }
                    state.feedbackMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = Cream,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF121814))
                                .border(1.dp, Green.copy(alpha = 0.6f))
                                .padding(10.dp)
                        )
                    }
                }
            }
        }
    }

    if (showMenuSheet) {
        MarqueeMenuSheet(
            isSending = state.isSending,
            canSend = canSend,
            connected = connected,
            enabled = enabled,
            onOpenDeviceInfo = onOpenDeviceInfo,
            onSend = sendWithSelectedCanvas,
            onStop = vm::stopMarquee,
            onDismiss = { showMenuSheet = false }
        )
    }

    if (showColorDialog) {
        MarqueeColorWheelDialog(
            r = state.r,
            g = state.g,
            b = state.b,
            rainbow = state.rainbow,
            onToggleRainbow = vm::toggleRainbow,
            onSelectColor = { r, g, b -> vm.updateColor(r, g, b) },
            onDismiss = { showColorDialog = false }
        )
    }

    pendingSwitchProfile?.let { target ->
        UnsavedProfileChangesDialog(
            isExistingProfile = isEditingProfile,
            canSave = canSaveProfile,
            busy = profiles.busy,
            onDismiss = { pendingSwitchProfile = null },
            onDiscard = { completeProfileSwitch(target) },
            onSave = {
                if (selected != null) {
                    vm.saveProfile(selected.name, update = true) {
                        completeProfileSwitch(target)
                    }
                } else {
                    saveAfterUnsavedPrompt = true
                    vm.prepareNewProfile()
                    updating = false
                    dialogNameInput = ""
                    saving = true
                }
            }
        )
    }

    MarqueeProfileDialogs(
        profiles = profiles,
        editable = editable,
        choosing = choosing,
        saving = saving,
        updating = updating,
        dialogNameInput = dialogNameInput,
        deleting = deleting,
        upgrade = upgrade,
        onDialogNameChange = { dialogNameInput = it.take(40) },
        onDismissChoosing = { choosing = false },
        onSelectProfile = requestProfileSwitch,
        onRequestDelete = { deleting = it },
        onDismissSaving = {
            saving = false
            saveAfterUnsavedPrompt = false
        },
        onConfirmSave = {
            val cleanName = dialogNameInput.trim()
            val pendingTarget = if (saveAfterUnsavedPrompt) pendingSwitchProfile else null
            val wasRenaming = updating
            vm.saveProfile(cleanName, updating) {
                saving = false
                saveAfterUnsavedPrompt = false
                if (pendingTarget != null) {
                    completeProfileSwitch(pendingTarget)
                } else if (!wasRenaming) {
                    back()
                }
            }
        },
        onDismissDelete = { deleting = null },
        onConfirmDelete = { profile ->
            vm.deleteProfile(profile.id) {
                deleting = null
            }
        },
        onDismissUpgrade = { upgrade = false }
    )
}