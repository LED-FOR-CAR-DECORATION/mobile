package com.carled.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.FieldGrey
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

data class GalleryThumb(val id: String, val hasContent: Boolean = true)
object HardStyle {
    val Border = 1.5.dp
    val CardOffset = 8.dp
    val SmallOffset = 6.dp
    val CornerRadius = 0.dp
}

fun Modifier.hardSurface(
    color: Color = Green,
    offset: Dp = HardStyle.CardOffset,
    verticalOffset: Dp = offset,
    borderWidth: Dp = HardStyle.Border,
    shadowColor: Color = GreenDark
): Modifier = this
    .drawBehind {
        drawRect(
            color = shadowColor,
            topLeft = Offset(offset.toPx(), verticalOffset.toPx())
        )
    }
    .padding(end = offset, bottom = verticalOffset)
    .background(color)
    .border(borderWidth, Ink)

fun Modifier.flatSurface(
    color: Color = Cream,
    borderWidth: Dp = HardStyle.Border
): Modifier = this
    .background(color)
    .border(borderWidth, Ink)

@Composable
fun Modifier.imageSurface(
    @androidx.annotation.DrawableRes imageRes: Int,
    offset: Dp = HardStyle.CardOffset,
    verticalOffset: Dp = offset,
    borderWidth: Dp = HardStyle.Border,
    shadowColor: Color = GreenDark
): Modifier = this
    .drawBehind {
        drawRect(
            color = shadowColor,
            topLeft = Offset(offset.toPx(), verticalOffset.toPx())
        )
    }
    .padding(end = offset, bottom = verticalOffset)
    .clipToBounds()
    .paint(painterResource(imageRes), contentScale = ContentScale.Crop)
    .border(borderWidth, Ink)

@Composable
fun HardButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    filled: Boolean = true,
    textColor: Color = Ink,
    shadowOffset: Dp = 0.dp
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .hardSurface(color = if (filled) GreenLight else Cream, offset = shadowOffset)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = textColor, strokeWidth = 2.dp)
        } else {
            Text(text, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun HardCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .size(14.dp)
                .background(if (checked) Green else FieldGrey)
                .border(1.dp, Ink),
            contentAlignment = Alignment.Center
        ) {
            if (checked) CheckGlyph()
        }
        Text(label, color = Ink, fontSize = 11.sp)
    }
}

@Composable
fun HardTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    leadingIcon: (@Composable () -> Unit)? = null
) {
    var passwordVisible by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FieldGrey)
                .then(if (error != null) Modifier.border(1.5.dp, ErrorRed) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.invoke()
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                cursorBrush = SolidColor(Ink),
                visualTransformation =
                    if (isPassword && !passwordVisible) PasswordVisualTransformation()
                    else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
                    imeAction = imeAction
                ),
                keyboardActions = KeyboardActions(onAny = { onImeAction() })
            )
            if (isPassword) {
                Text(
                    text = if (passwordVisible) "Hide" else "Show",
                    color = GreenDark,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { passwordVisible = !passwordVisible }
                )
            }
        }
        if (error != null) Text(error, color = ErrorRed, fontSize = 12.sp)
    }
}

@Composable
fun SocialLoginBar(
    onProviderClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    providers: List<String> = listOf("Google", "Facebook", "Apple", "X"),
    enabled: Boolean = true
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= 360.dp

        Box(Modifier.fillMaxWidth()) {
            LoginWithLabel(Modifier.align(Alignment.CenterStart))

            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(top = 10.dp)
            ) {
                SocialButtons(
                    providers = providers,
                    size = if (wide) 40.dp else 38.dp,
                    spacing = if (wide) 14.dp else 10.dp,
                    enabled = enabled,
                    onProviderClick = onProviderClick
                )
            }
        }
    }
}

@Composable
private fun SocialButtons(
    providers: List<String>,
    size: Dp,
    spacing: Dp,
    enabled: Boolean,
    onProviderClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        providers.forEach { name ->
            Box(
                Modifier
                    .height(size)
                    .hardSurface(
                        color = Cream,
                        offset = HardStyle.SmallOffset,
                        shadowColor = Ink
                    )
                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Login with $name") {
                        onProviderClick(name)
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name.uppercase(),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LoginWithLabel(modifier: Modifier = Modifier) {
    Text(
        "Login with",
        color = Ink,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.drawBehind {
            drawRect(
                color = GreenDark,
                topLeft = Offset(size.width * 0.13f, size.height * 0.51f),
                size = Size(size.width * 1.07f, size.height * 0.79f)
            )
        }
    )
}

data class HardMenuItem(
    val label: String,
    val onClick: (() -> Unit)? = null
)

@Composable
fun HardMenuList(items: List<HardMenuItem>, modifier: Modifier = Modifier) {
    Column(modifier.hardSurface(color = Cream)) {
        items.forEachIndexed { index, item ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (item.onClick != null) 1f else 0.4f)
                    .clickable(enabled = item.onClick != null, role = Role.Button, onClick = item.onClick ?: {})
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(item.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            if (index != items.lastIndex) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.copy(alpha = 0.15f)))
            }
        }
    }
}
@Composable
fun HardTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (selected) GreenLight else Cream)
                    .border(1.dp, Ink)
                    .selectable(selected, role = Role.Tab) { onSelectTab(index) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HardSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.Center
    ) {
        // Full-width track underneath so the remaining adjustable range is always visible
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(FieldGrey)
                .border(1.dp, Ink)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Green)
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Ink,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = Ink,
                disabledActiveTrackColor = Color.Transparent,
                disabledInactiveTrackColor = Color.Transparent
            )
        )
    }
}