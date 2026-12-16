package app.dnote

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var hub: Hub

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        hub = Hub(applicationContext, lifecycleScope)
        hub.store.load()
        hub.checkUpdate(silent = true)
        if (savedInstanceState == null) hub.receive(intent)
        setContent { Root(hub) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        hub.receive(intent)
    }

    override fun onStop() {
        hub.store.saveNow()
        super.onStop()
    }
}

@Composable
private fun Root(hub: Hub) {
    var intro by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1400); intro = false }
    LaunchedEffect(hub.toast) {
        if (hub.toast != null) { delay(2200); hub.toast = null }
    }
    BackHandler(hub.viewer != null || hub.pageMenu != null || hub.infoOpen || hub.searchOpen || hub.trashOpen || hub.stack.isNotEmpty()) { hub.back() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.ink)) {
        val wide = maxWidth >= 720.dp
        val sideWidth = if (maxWidth >= 1000.dp) 320.dp else 280.dp
        Aurora()
        if (wide) Row(Modifier.fillMaxSize()) {
            Sidebar(hub, Modifier.width(sideWidth))
            Box(Modifier.weight(1f).fillMaxHeight()) { Main(hub, wide = true) }
        } else Main(hub, wide = false)

        AnimatedVisibility(hub.searchOpen, enter = fadeIn() + slideInVertically { -it / 6 }, exit = fadeOut() + slideOutVertically { -it / 6 }) { SearchScreen(hub) }
        AnimatedVisibility(hub.trashOpen, enter = fadeIn() + slideInHorizontally { it / 4 }, exit = fadeOut() + slideOutHorizontally { it / 4 }) { TrashScreen(hub) }
        AnimatedVisibility(hub.pageMenu != null, enter = fadeIn(tween(1)), exit = fadeOut(tween(200))) {
            var last by remember { mutableStateOf("") }
            hub.pageMenu?.let { last = it }
            PageMenu(hub, last)
        }
        AnimatedVisibility(hub.infoOpen, enter = fadeIn(tween(1)), exit = fadeOut(tween(200))) { InfoSheet(hub) }
        AnimatedVisibility(hub.viewer != null, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            var last by remember { mutableStateOf<java.io.File?>(null) }
            hub.viewer?.let { last = it }
            last?.let { ImageViewer(hub, it) }
        }
        Toast(hub.toast, Modifier.align(Alignment.TopCenter))
        AnimatedVisibility(intro, enter = fadeIn(), exit = fadeOut(tween(500)) + scaleOut(targetScale = 1.15f)) { Intro() }
    }
}

/** Home o pagina aperta, con scorrimento laterale tra una e l'altra. */
@Composable
private fun Main(hub: Hub, wide: Boolean) {
    var depth by remember { mutableIntStateOf(0) }
    val target = hub.current
    val forward = hub.stack.size >= depth
    SideEffect { depth = hub.stack.size }
    AnimatedContent(
        target,
        transitionSpec = {
            val dir = if (forward) 1 else -1
            (slideInHorizontally(spring(0.86f, Spring.StiffnessLow)) { it * dir / 3 } + fadeIn(tween(300))) togetherWith
                (slideOutHorizontally(tween(280)) { -it * dir / 5 } + fadeOut(tween(200)) + scaleOut(targetScale = 0.96f))
        },
        label = "page",
    ) { id ->
        if (id == null) HomeScreen(hub, wide)
        else Editor(hub, id, wide, onBack = if (wide && hub.stack.size <= 1) null else ({ hub.back() }))
    }
}

/** Apertura: la D-foglio si disegna, poi arriva il nome. */
@Composable
private fun Intro() {
    val draw = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        draw.animateTo(1f, tween(900))
        word.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
    Box(Modifier.fillMaxSize().background(Palette.ink), contentAlignment = Alignment.Center) {
        Aurora()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(draw.value, Modifier.size(120.dp))
            Gap(h = 18.dp)
            Text(
                "D Note",
                style = Type.hero.copy(fontSize = 40.sp),
                modifier = Modifier.graphicsLayer { alpha = word.value.coerceIn(0f, 1f); translationY = (1 - word.value) * 40f },
            )
        }
    }
}
