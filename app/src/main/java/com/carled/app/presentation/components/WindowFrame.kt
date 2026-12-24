package com.carled.app.presentation.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.R
import com.carled.app.presentation.guide.GuideOverlayHost
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

@Composable
fun WindowFrame(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
    guideHost: GuideOverlayHost = GuideOverlayHost.ACTIVITY,
    initialName: String = "",
    onSaveTitle: ((String) -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    compact: Boolean = false,
    scrollState: ScrollState = rememberScrollState(),
    fillContent: Boolean = false,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    var showEditModal by remember { mutableStateOf(false) }

    val editAction: (() -> Unit)? = when {
        onSaveTitle != null -> { { showEditModal = true } }
        onEdit != null -> onEdit
        else -> null
    }

    Column(modifier.background(Cream).border(1.5.dp, Ink)) {
        WindowTitleBar(title, editAction, onClose, trailingAction, guideHost)
        Divider()
        Column(
            Modifier
                .weight(1f, fill = fillContent || !scrollable)
                .fillMaxWidth()
                .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                .padding(
                    horizontal = if (compact) 14.dp else 20.dp,
                    vertical = if (compact) 10.dp else 20.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
            content = content
        )
        if (footer != null) {
            Divider()
            Column(Modifier.fillMaxWidth().background(GreenLight).padding(12.dp), content = footer)
        }
    }

    if (showEditModal && onSaveTitle != null) {
        WindowNameEditModal(
            initialName = initialName,
            onDismiss = { showEditModal = false },
            onSave = { updated ->
                onSaveTitle(updated)
                showEditModal = false
            }
        )
    }
}

@Composable
private fun WindowNameEditModal(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Đổi tên profile",
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 420.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditGlyph()
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Đặt tên mới cho profile đang dùng.",
                        color = MirageMuted,
                        fontSize = 12.sp
                    )
                }
                HardTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(40) },
                    label = "Tên profile",
                    modifier = Modifier.fillMaxWidth().testTag("profileNameDialogField")
                )
                HardButton(
                    text = "Lưu",
                    onClick = { onSave(nameInput.trim()) },
                    enabled = nameInput.isNotBlank(),
                    shadowOffset = 3.dp,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirmSaveProfileButton")
                )
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
}

@Composable
private fun WindowTitleBar(
    title: String,
    onEdit: (() -> Unit)?,
    onClose: (() -> Unit)?,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
    guideHost: GuideOverlayHost = GuideOverlayHost.ACTIVITY
) {
    Row(
        Modifier.fillMaxWidth().height(32.dp).background(Color.White),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .padding(start = 8.dp)
                .size(16.dp)
                .clip(CircleShape)
                .background(Green)
                .border(1.dp, Ink, CircleShape)
        )
        Text(
            title,
            color = Ink,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 6.dp).weight(1f)
        )
        if (trailingAction != null) {
            trailingAction()
        }
        if (onEdit != null) {
            WindowButton(GreenLight, "Edit profile name", width = 48.dp, onClick = onEdit, repeatable = true) { EditGlyph() }
        }
        if (onClose != null) {
            WindowButton(
                color = GreenDark,
                label = "Close",
                width = 72.dp,
                onClick = onClose,
                modifier = Modifier.guidePassthrough(GuidePassthroughId.WINDOW_CLOSE_BUTTON, host = guideHost)
            ) { CloseGlyph() }
        }
    }
}

@Composable
private fun EditGlyph() {
    Icon(
        painter = painterResource(R.drawable.ic_edit),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = Modifier.size(16.dp)
    )
}

@Composable
private fun WindowButton(
    color: Color,
    label: String,
    width: Dp,
    onClick: (() -> Unit)?,
    repeatable: Boolean = false,
    modifier: Modifier = Modifier,
    glyph: @Composable () -> Unit
) {
    var triggered by remember { mutableStateOf(false) }

    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .background(color)
            .border(0.75.dp, Ink)
            .semantics { contentDescription = label }
            .clickable(
                enabled = onClick != null && (repeatable || !triggered),
                role = Role.Button,
                onClickLabel = label
            ) {
                if (!repeatable) triggered = true
                onClick?.invoke()
            },
        contentAlignment = Alignment.Center
    ) { glyph() }
}