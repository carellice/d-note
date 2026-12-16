package app.dnote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object Palette {
    val ink = Color(0xFF07051A)
    val panel = Color(0xFF14122A)
    val raised = Color(0xFF1C1938)
    val line = Color(0x1FFFFFFF)
    val text = Color(0xFFF3F2FF)
    val muted = Color(0xFF9C99BF)
    val faint = Color(0xFF5F5C80)
    val teal = Color(0xFF3FD8C2)
    val blue = Color(0xFF4D8BFF)
    val violet = Color(0xFFA070FF)
    val pink = Color(0xFFFF6FB5)
    val amber = Color(0xFFFFB347)
    val danger = Color(0xFFFF7A7A)
    val brand = Brush.linearGradient(listOf(teal, blue, violet))
}

object Type {
    val hero = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp, color = Palette.text)
    val title = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, color = Palette.text)
    val name = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
    val body = TextStyle(fontSize = 14.sp, color = Palette.muted, lineHeight = 20.sp)
    val small = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Palette.muted, letterSpacing = 0.3.sp)
    val label = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Palette.muted, letterSpacing = 1.6.sp)
    val mono = TextStyle(fontSize = 13.5.sp, fontFamily = FontFamily.Monospace, color = Color(0xFFDCDAF5), lineHeight = 20.sp)
}

fun coverBrush(cover: Int): Brush {
    val (a, b) = Covers.list[cover.mod(Covers.size)]
    return Brush.linearGradient(listOf(Color(a), Color(b)))
}

fun coverColor(cover: Int) = Color(Covers.list[cover.mod(Covers.size)].first)

/** Sfondo vivo: tre nebulose che derivano piano, nei colori del marchio. */
@Composable
fun Aurora(modifier: Modifier = Modifier, a: Color = Palette.teal, b: Color = Palette.violet) {
    val t = rememberInfiniteTransition(label = "aurora")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "phase")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Palette.ink)
        fun blob(color: Color, cx: Float, cy: Float, r: Float) = drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0f)), Offset(cx, cy), r), r, Offset(cx, cy),
        )
        val w = size.width
        val h = size.height
        val r = maxOf(w, h * 0.6f)
        blob(a, w * (0.15f + 0.15f * sin(phase)), h * (0.08f + 0.05f * cos(phase * 2)), r * 0.8f)
        blob(b, w * (0.92f + 0.08f * cos(phase)), h * (0.32f + 0.08f * sin(phase)), r * 0.7f)
        blob(Palette.blue.copy(alpha = 0.7f), w * (0.4f + 0.2f * cos(phase + 1)), h * (1f + 0.04f * sin(phase * 2)), r * 0.8f)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Palette.ink.copy(alpha = 0.6f), Palette.ink)))
    }
}

/** Pressione a molla: si rimpicciolisce sotto il dito e torna su con un rimbalzo. */
@Composable
fun Modifier.bouncy(scaleTo: Float = 0.94f, onLongPress: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) scaleTo else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLongPress)
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(onLongPress != null) {
            detectTapGestures(
                onPress = {
                    val press = PressInteraction.Press(it)
                    source.emit(press)
                    val released = tryAwaitRelease()
                    source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                },
                onLongPress = if (onLongPress != null) { _: Offset -> long?.invoke() } else null,
                onTap = { click() },
            )
        }
}

/** Ingresso a cascata: i primi elementi arrivano uno dopo l'altro, dal basso. */
@Composable
fun Modifier.appear(index: Int): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (index < 14) delay(index * 40L)
        anim.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    }
    return graphicsLayer {
        alpha = anim.value.coerceIn(0f, 1f)
        translationY = (1f - anim.value) * 60f
        val s = 0.96f + 0.04f * anim.value
        scaleX = s; scaleY = s
    }
}

/** Il marchio: una D a forma di foglio con l'angolo piegato e tre righe, che si disegna da sola. */
@Composable
fun Logo(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = s * 0.09f
        val brush = Brush.linearGradient(listOf(Palette.teal, Palette.blue, Palette.violet), Offset.Zero, Offset(s, s))
        val left = s * 0.2f
        val top = s * 0.12f
        val bottom = s * 0.88f
        val fold = s * 0.12f
        val h = bottom - top
        val body = (progress * 2f).coerceIn(0f, 1f)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(left, top + fold)
            lineTo(left + fold, top)
            lineTo(left + h * 0.32f, top)
            arcTo(androidx.compose.ui.geometry.Rect(left + h * 0.32f - h / 2, top, left + h * 0.32f + h / 2, bottom), -90f, 180f, false)
            lineTo(left, bottom)
            close()
        }
        val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
        val partial = androidx.compose.ui.graphics.Path()
        measure.getSegment(0f, measure.length * body, partial, true)
        drawPath(partial, brush, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lines = listOf(0.36f to 0.72f, 0.5f to 0.8f, 0.64f to 0.72f)
        lines.forEachIndexed { i, (y, len) ->
            val p = (progress * 3f - 1.2f - i * 0.35f).coerceIn(0f, 1f)
            if (p > 0f) {
                val x0 = left + s * 0.14f
                drawLine(brush, Offset(x0, top + h * y), Offset(x0 + (h * len - s * 0.14f) * 0.62f * p, top + h * y), stroke * 0.45f, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, modifier: Modifier = Modifier, tint: Color = Palette.text, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).bouncy(0.86f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/** Pulsante tondo pieno col gradiente del marchio. */
@Composable
fun GradientButton(icon: ImageVector, desc: String, modifier: Modifier = Modifier, size: Dp = 60.dp, onClick: () -> Unit) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(Palette.brand).bouncy(0.88f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = Color.White, modifier = Modifier.size(size * 0.45f)) }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape)
            .background(if (active) Palette.blue.copy(alpha = 0.22f) else Palette.panel)
            .border(1.dp, if (active) Palette.blue.copy(alpha = 0.5f) else Palette.line, CircleShape)
            .bouncy(0.92f, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
    ) { Text(text, style = Type.small.copy(color = if (active) Palette.text else Palette.muted, fontWeight = FontWeight.Bold)) }
}

@Composable
fun Toast(message: String?, modifier: Modifier = Modifier) {
    var last by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    if (message != null) last = message
    AnimatedVisibility(
        message != null, modifier.statusBarsPadding().padding(top = 12.dp),
        enter = slideInVertically(spring(0.6f, Spring.StiffnessMediumLow)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically { -it * 2 } + fadeOut(),
    ) {
        Box(
            Modifier.clip(CircleShape).background(Palette.raised).border(1.dp, Palette.line, CircleShape).padding(horizontal = 18.dp, vertical = 11.dp),
        ) { Text(last, style = Type.name.copy(fontSize = 14.sp)) }
    }
}

@Composable
fun Gap(h: Dp = 0.dp, w: Dp = 0.dp) = Spacer(Modifier.height(h).width(w))

