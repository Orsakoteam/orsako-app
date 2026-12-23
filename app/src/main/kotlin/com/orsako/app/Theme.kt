@file:OptIn(ExperimentalTextApi::class)

package com.orsako.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The screen is black. Color appears only where it means something: the status of a reason. */
val Night = Color(0xFF000000)
val Raised = Color(0xFF16141F)
val Edge = Color(0xFF2E2A42)
val Snow = Color(0xFFF6F5FF)
val Soft = Color(0xFFA8A3C7)
/** For text on a bright color. */
val Ink = Color(0xFF0D0A1C)

val Status.color get() = when (this) {
    Status.ALIVE -> Color(0xFF49DC8F)
    Status.WEAKENED -> Color(0xFFFFBE33)
    Status.DEAD -> Color(0xFFFF7663)
    else -> Color(0xFFB9BCE0)
}

/** A reason that holds stands wide. One that lost its hold is squeezed. */
val Status.width get() = when (this) {
    Status.ALIVE -> 125f
    Status.WEAKENED -> 96f
    Status.DEAD -> 75f
    else -> 105f
}

private val faces = HashMap<Pair<Int, Float>, FontFamily>()
private fun mona(weight: Int, width: Float) = faces.getOrPut(weight to width) {
    FontFamily(Font(R.font.mona_sans, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width))))
}

fun type(size: Int, weight: Int = 450, width: Float = 100f, color: Color = Snow, tight: Boolean = size > 24) = TextStyle(
    color = color,
    fontSize = size.sp,
    fontFamily = mona(weight, width),
    fontWeight = FontWeight(weight),
    lineHeight = if (tight) 1.06.em else 1.42.em,
    letterSpacing = if (tight) (-0.022).em else 0.em,
)

@Composable
fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = lines)

/** Gives way a little under the finger, like something that hangs. */
fun Modifier.press(role: Role = Role.Button, label: String? = null, enabled: Boolean = true, onClick: () -> Unit) = composed {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val size by animateFloatAsState(if (down) 0.965f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    graphicsLayer { scaleX = size; scaleY = size }.clickable(touch, null, enabled, label, role, onClick)
}

@Composable
fun Action(text: String, modifier: Modifier = Modifier, back: Color = Snow, front: Color = Ink, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.press(enabled = enabled, onClick = onClick).background(if (enabled) back else Edge, RoundedCornerShape(18.dp)).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 14.dp),
        Alignment.Center,
    ) { Words(text, type(17, 650, 105f, front), lines = 2) }
}

@Composable
fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.press(Role.RadioButton, onClick = onClick).background(if (on) Snow else Raised, RoundedCornerShape(14.dp)).heightIn(min = 48.dp).padding(PaddingValues(horizontal = 16.dp, vertical = 10.dp)),
        Alignment.Center,
    ) { Words(text, type(15, 560, color = if (on) Ink else Snow)) }
}
