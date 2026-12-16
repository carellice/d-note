package app.dnote

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun ago(t: Long): String {
    val d = (System.currentTimeMillis() - t) / 1000
    return when {
        d < 60 -> "adesso"
        d < 3600 -> "${d / 60} min fa"
        d < 86400 -> "${d / 3600} h fa"
        d < 172800 -> "ieri"
        d < 604800 -> "${d / 86400} giorni fa"
        else -> SimpleDateFormat("d MMM yyyy", Locale.ITALIAN).format(Date(t))
    }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..12 -> "Buongiorno"
    in 13..17 -> "Buon pomeriggio"
    else -> "Buonasera"
}

// ---------- Home ----------

@Composable
fun HomeScreen(hub: Hub, wide: Boolean) {
    val store = hub.store
    val live = store.pages.filter { !it.trashed }
    val favorites = live.filter { it.favorite }.sortedByDescending { it.updated }
    val recent = live.sortedByDescending { it.updated }.take(if (wide) 12 else 8)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(if (wide) 220.dp else 158.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.statusBarsPadding()) {
                    if (!wide) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(1f, Modifier.size(30.dp))
                        Gap(w = 10.dp)
                        Text("D Note", style = Type.title)
                        Spacer(Modifier.weight(1f))
                        IconBtn(Icons.Rounded.Search, "Cerca") { hub.searchOpen = true }
                        Box {
                            IconBtn(Icons.Rounded.Tune, "Info e aggiornamenti") { hub.infoOpen = true }
                            if (hub.update is UpdateState.Available) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).clip(CircleShape).background(Palette.pink))
                        }
                    }
                    Gap(h = if (wide) 36.dp else 20.dp)
                    Text(greeting(), style = Type.hero, modifier = Modifier.appear(0))
                    Text(
                        "${SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(Date()).replaceFirstChar { it.uppercase() }} · ${live.size} pagine",
                        style = Type.body, modifier = Modifier.appear(1),
                    )
                    Gap(h = 16.dp)
                    UpdateBanner(hub)
                    if (!wide) SearchPill(hub, Modifier.appear(2))
                }
            }
            if (favorites.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Preferiti", Icons.Rounded.Star, Palette.amber) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 20.dp)) {
                        itemsIndexed(favorites, key = { _, p -> p.id }) { i, p -> FavoriteCard(hub, p, Modifier.appear(i + 3).animateItem()) }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Recenti", Icons.Rounded.History, Palette.teal) }
                itemsIndexed(recent, key = { _, p -> "r" + p.id }) { i, p -> PageCard(hub, p, Modifier.appear(i + 4).animateItem()) }
            }
            if (!wide) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Tutte le pagine", Icons.Rounded.AccountTree, Palette.violet) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Palette.panel.copy(alpha = 0.7f)).border(1.dp, Palette.line, RoundedCornerShape(24.dp)).padding(vertical = 6.dp)) {
                        PageTree(hub, null, 0)
                        TrashRow(hub)
                    }
                }
            }
            if (live.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📝", fontSize = 54.sp)
                    Gap(h = 10.dp)
                    Text("Nessuna pagina", style = Type.title)
                    Text("Tocca + per scrivere la prima", style = Type.body)
                }
            }
        }
        val fab = remember { Animatable(0f) }
        LaunchedEffect(Unit) { delay(300); fab.animateTo(1f, spring(0.45f, Spring.StiffnessLow)) }
        GradientButton(
            Icons.Rounded.Add, "Nuova pagina",
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(22.dp)
                .graphicsLayer { scaleX = fab.value; scaleY = fab.value; rotationZ = (1 - fab.value) * -90f },
            size = 64.dp,
        ) { hub.newPage() }
    }
}

@Composable
private fun SearchPill(hub: Hub, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(20.dp))
            .bouncy(0.98f) { hub.searchOpen = true }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Palette.muted)
        Gap(w = 10.dp)
        Text("Cerca nelle pagine", style = Type.body.copy(fontSize = 15.sp))
    }
}

@Composable
private fun SectionTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Row(Modifier.padding(top = 18.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Gap(w = 8.dp)
        Text(text.uppercase(), style = Type.label)
    }
}

@Composable
fun UpdateBanner(hub: Hub) {
    val release = (hub.update as? UpdateState.Available)?.release
    AnimatedVisibility(release != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Row(
            Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.horizontalGradient(listOf(Palette.teal.copy(alpha = 0.25f), Palette.violet.copy(alpha = 0.22f))))
                .bouncy { hub.infoOpen = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Download, null, tint = Palette.teal)
            Gap(w = 12.dp)
            Text("È uscita la versione ${release?.version}", style = Type.name, modifier = Modifier.weight(1f))
            Text("AGGIORNA", style = Type.label.copy(color = Palette.teal))
        }
    }
}

@Composable
private fun FavoriteCard(hub: Hub, p: Page, modifier: Modifier) {
    Column(
        modifier.width(150.dp).clip(RoundedCornerShape(22.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(22.dp))
            .bouncy(onLongPress = { hub.pageMenu = p.id }) { hub.open(p.id, root = true) },
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).background(coverBrush(p.cover)))
        Text(p.icon.ifEmpty { "📄" }, fontSize = 28.sp, modifier = Modifier.padding(start = 12.dp).offset(y = (-18).dp))
        Text(
            p.shownTitle, style = Type.name.copy(fontSize = 15.sp), maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp).offset(y = (-10).dp),
        )
    }
}

@Composable
private fun PageCard(hub: Hub, p: Page, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Palette.raised, Palette.panel)))
            .border(1.dp, Palette.line, RoundedCornerShape(24.dp))
            .bouncy(0.96f, onLongPress = { hub.pageMenu = p.id }) { hub.open(p.id, root = true) }
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(coverBrush(p.cover)), contentAlignment = Alignment.Center) {
                Text(p.icon.ifEmpty { "📄" }, fontSize = 20.sp)
            }
            Spacer(Modifier.weight(1f))
            if (p.favorite) Icon(Icons.Rounded.Star, null, tint = Palette.amber, modifier = Modifier.size(16.dp))
        }
        Gap(h = 12.dp)
        Text(p.shownTitle, style = Type.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Gap(h = 4.dp)
        Text(p.preview.ifBlank { "Pagina vuota" }, style = Type.small.copy(lineHeight = 17.sp), maxLines = 3, minLines = 3, overflow = TextOverflow.Ellipsis)
        Gap(h = 10.dp)
        val todos = p.blocks.filter { it.type == BType.Todo }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ago(p.updated), style = Type.small.copy(color = Palette.faint, fontSize = 11.sp), modifier = Modifier.weight(1f))
            if (todos.isNotEmpty()) {
                val done = todos.count { it.checked }
                Text("✓ $done/${todos.size}", style = Type.small.copy(color = if (done == todos.size) Palette.teal else Palette.faint, fontSize = 11.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

// ---------- Albero delle pagine ----------

@Composable
fun PageTree(hub: Hub, parent: String?, depth: Int) {
    hub.store.children(parent).forEach { p -> TreeRow(hub, p, depth) }
}

@Composable
private fun TreeRow(hub: Hub, p: Page, depth: Int) {
    var open by rememberSaveable(p.id) { mutableStateOf(false) }
    val kids = hub.store.children(p.id)
    val active = hub.current == p.id
    val bg by animateColorAsState(if (active) Palette.blue.copy(alpha = 0.16f) else Color.Transparent, label = "tree")
    val rot by animateFloatAsState(if (open) 90f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "treeArrow")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .bouncy(0.97f, onLongPress = { hub.pageMenu = p.id }) { hub.open(p.id, root = true) }
            .padding(start = (8 + depth * 16).dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).bouncy(0.8f) { open = !open }.graphicsLayer { alpha = if (kids.isEmpty()) 0.3f else 1f },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.ChevronRight, if (open) "Chiudi" else "Apri", tint = Palette.muted, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rot }) }
        Text(p.icon.ifEmpty { "📄" }, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 6.dp))
        Text(p.shownTitle, style = Type.name.copy(fontSize = 15.sp, color = if (active) Palette.text else Palette.text.copy(alpha = 0.88f)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(32.dp).clip(CircleShape).bouncy(0.8f) { hub.newPage(p.id); open = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, "Nuova sottopagina", tint = Palette.faint, modifier = Modifier.size(18.dp))
        }
    }
    AnimatedVisibility(open && kids.isNotEmpty(), enter = expandVertically(spring(0.8f, Spring.StiffnessMediumLow)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column { PageTree(hub, p.id, depth + 1) }
    }
}

@Composable
private fun TrashRow(hub: Hub) {
    val n = hub.store.pages.count { it.trashed }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp)).bouncy(0.97f) { hub.trashOpen = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.DeleteOutline, null, tint = Palette.muted, modifier = Modifier.size(20.dp))
        Gap(w = 12.dp)
        Text("Cestino", style = Type.name.copy(fontSize = 15.sp, color = Palette.muted), modifier = Modifier.weight(1f))
        if (n > 0) Text("$n", style = Type.small)
    }
}

/** Colonna laterale su tablet: cerca, preferiti, albero delle pagine. */
@Composable
fun Sidebar(hub: Hub, modifier: Modifier) {
    Column(modifier.fillMaxHeight().background(Palette.panel.copy(alpha = 0.75f)).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).bouncy { hub.home() }, contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(1f, Modifier.size(30.dp))
                    Gap(w = 10.dp)
                    Text("D Note", style = Type.title)
                }
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconBtn(Icons.Rounded.Tune, "Info e aggiornamenti") { hub.infoOpen = true }
                if (hub.update is UpdateState.Available) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).clip(CircleShape).background(Palette.pink))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SideItem(Icons.Rounded.Home, "Home", hub.current == null) { hub.home() }
            SideItem(Icons.Rounded.Search, "Cerca", false) { hub.searchOpen = true }
            SideItem(Icons.Rounded.Add, "Nuova pagina", false) { hub.newPage() }
            val favs = hub.store.pages.filter { it.favorite && !it.trashed }
            if (favs.isNotEmpty()) {
                Text("PREFERITI", style = Type.label, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 6.dp))
                favs.forEach { p ->
                    SideItem(null, p.shownTitle, hub.current == p.id, p.icon.ifEmpty { "📄" }) { hub.open(p.id, root = true) }
                }
            }
            Text("PAGINE", style = Type.label, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 6.dp))
            PageTree(hub, null, 0)
            Gap(h = 8.dp)
            TrashRow(hub)
            Gap(h = 20.dp)
        }
    }
}

@Composable
private fun SideItem(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, active: Boolean, emoji: String = "", onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Palette.blue.copy(alpha = 0.16f) else Color.Transparent, label = "side")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp)).background(bg).bouncy(0.97f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = if (active) Palette.teal else Palette.muted, modifier = Modifier.size(20.dp))
        else Text(emoji, fontSize = 16.sp)
        Gap(w = 12.dp)
        Text(label, style = Type.name.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Pannelli ----------

/** Foglio che sale dal basso, con il fondo scurito. */
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, spring(0.82f, Spring.StiffnessMediumLow)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = anim.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.6f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - anim.value) * 500f }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Palette.panel)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(40.dp, 4.dp).clip(CircleShape).background(Palette.line))
            Gap(h = 16.dp)
            content()
        }
    }
}

@Composable
fun PageMenu(hub: Hub, id: String) {
    val p = hub.store.page(id) ?: return
    val close = { hub.pageMenu = null }
    Sheet(close) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(coverBrush(p.cover)), contentAlignment = Alignment.Center) { Text(p.icon.ifEmpty { "📄" }, fontSize = 22.sp) }
            Column(Modifier.padding(start = 14.dp)) {
                Text(p.shownTitle, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Creata ${ago(p.created)} · modificata ${ago(p.updated)}", style = Type.small)
            }
        }
        Gap(h = 18.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuAction(if (p.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (p.favorite) "Preferita" else "Preferiti", Modifier.weight(1f), if (p.favorite) Palette.amber else Palette.text) {
                hub.store.update(id, touch = false) { it.copy(favorite = !it.favorite) }
            }
            MenuAction(Icons.Rounded.IosShare, "Condividi", Modifier.weight(1f)) { close(); hub.shareText(p) }
            MenuAction(Icons.Rounded.ContentCopy, "Duplica", Modifier.weight(1f)) {
                close(); hub.store.duplicate(id)?.let { hub.open(it.id, root = true); hub.say("Pagina duplicata") }
            }
        }
        Gap(h = 8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuAction(Icons.Rounded.NoteAdd, "Sottopagina", Modifier.weight(1f)) { close(); hub.newPage(id) }
            MenuAction(Icons.Rounded.VerticalAlignTop, "In cima", Modifier.weight(1f)) {
                hub.store.update(id, touch = false) { it.copy(parent = null) }; hub.say("Spostata tra le pagine principali")
            }
            MenuAction(Icons.Rounded.DeleteOutline, "Cestino", Modifier.weight(1f), Palette.danger) { close(); hub.trash(id) }
        }
    }
}

@Composable
fun InfoSheet(hub: Hub) {
    val context = LocalContext.current
    Sheet({ hub.infoOpen = false }) {
        val draw = remember { Animatable(0f) }
        LaunchedEffect(Unit) { draw.animateTo(1f, tween(1200)) }
        Logo(draw.value, Modifier.size(76.dp))
        Gap(h = 12.dp)
        Text("D Note", style = Type.hero)
        Text("Versione ${Updater.currentVersion(context)}", style = Type.body)
        Gap(h = 12.dp)
        Text(
            "Appunti, liste e idee in pagine fatte di blocchi. Tutto resta sul telefono.",
            style = Type.body.copy(textAlign = TextAlign.Center),
        )
        Gap(h = 14.dp)
        val pages = hub.store.pages.count { !it.trashed }
        val blocks = hub.store.pages.filter { !it.trashed }.sumOf { it.blocks.size }
        Text("$pages pagine · $blocks blocchi", style = Type.small)
        Gap(h = 20.dp)
        val state = hub.update
        val (label, action) = when (state) {
            is UpdateState.Available -> "Aggiorna alla ${state.release.version}" to { hub.downloadUpdate() }
            is UpdateState.Downloading -> "Download ${(state.progress * 100).roundToInt()}%" to {}
            is UpdateState.Ready -> "Installa" to { Updater.install(context, state.file) }
            UpdateState.Checking -> "Controllo…" to {}
            UpdateState.UpToDate -> "Sei all'ultima versione ✓" to { hub.checkUpdate(silent = false) }
            UpdateState.Idle -> "Controlla aggiornamenti" to { hub.checkUpdate(silent = false) }
        }
        val hot = state is UpdateState.Available || state is UpdateState.Ready || state is UpdateState.Downloading
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(CircleShape)
                .background(if (hot) Palette.brand else SolidColor(Palette.line))
                .bouncy(onClick = action),
            contentAlignment = Alignment.Center,
        ) {
            if (state is UpdateState.Downloading) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(state.progress).background(Color.White.copy(alpha = 0.25f)))
            }
            Text(label, style = Type.name.copy(color = if (hot) Color.White else Palette.text, fontWeight = FontWeight.Bold))
        }
        (state as? UpdateState.Available)?.release?.notes?.takeIf { it.isNotBlank() }?.let {
            Gap(h = 14.dp)
            Text(it.replace("#", "").replace("**", "").trim(), style = Type.small, modifier = Modifier.fillMaxWidth())
        }
        Gap(h = 12.dp)
        Text(
            "Codice su GitHub · licenza MIT",
            style = Type.name.copy(color = Palette.muted),
            modifier = Modifier.clip(CircleShape).bouncy {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/carellice/d-note")))
            }.padding(12.dp),
        )
    }
}

// ---------- Ricerca ----------

@Composable
fun SearchScreen(hub: Hub) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(200); runCatching { focus.requestFocus() } }
    val q = query.trim()
    val results = remember(q, hub.store.pages.toList()) {
        val live = hub.store.pages.filter { !it.trashed }
        if (q.isEmpty()) live.sortedByDescending { it.updated }.take(12).map { it to "" }
        else live.mapNotNull { p ->
            val hit = p.blocks.firstOrNull { plain(it.text).contains(q, true) || it.name.contains(q, true) }
            when {
                p.title.contains(q, true) -> p to (hit?.let { plain(it.text) } ?: p.preview)
                hit != null -> p to plain(hit.text).ifEmpty { hit.name }
                else -> null
            }
        }.sortedByDescending { (p, _) -> (if (p.title.contains(q, true)) 1L shl 50 else 0L) + p.updated }
    }
    Box(Modifier.fillMaxSize().background(Palette.ink.copy(alpha = 0.97f)).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().widthIn(max = 760.dp).align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Palette.panel).border(1.dp, Palette.blue.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Palette.teal)
                    Gap(w = 10.dp)
                    BasicTextField(
                        query, { query = it }, Modifier.weight(1f).focusRequester(focus),
                        textStyle = Type.name, singleLine = true, cursorBrush = SolidColor(Palette.teal),
                        decorationBox = { inner -> Box { if (query.isEmpty()) Text("Cerca titoli e testo", style = Type.name.copy(color = Palette.faint)); inner() } },
                    )
                    if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Cancella", tint = Palette.muted, modifier = Modifier.size(20.dp).clip(CircleShape).bouncy { query = "" })
                }
                Text("Chiudi", style = Type.name.copy(color = Palette.teal), modifier = Modifier.clip(CircleShape).bouncy { hub.searchOpen = false }.padding(12.dp))
            }
            Text(if (q.isEmpty()) "RECENTI" else "${results.size} RISULTATI", style = Type.label, modifier = Modifier.padding(start = 24.dp, top = 6.dp, bottom = 6.dp))
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 30.dp)) {
                itemsIndexed(results, key = { _, r -> r.first.id }) { i, (p, snippet) ->
                    Row(
                        Modifier.appear(i).animateItem().fillMaxWidth().clip(RoundedCornerShape(18.dp)).bouncy(0.97f) { hub.open(p.id, root = true) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(coverBrush(p.cover)), contentAlignment = Alignment.Center) { Text(p.icon.ifEmpty { "📄" }, fontSize = 20.sp) }
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(highlight(p.shownTitle, q), style = Type.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val s = snippet.ifEmpty { p.preview }
                            if (s.isNotEmpty()) Text(highlight(around(s, q), q), style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(ago(p.updated), style = Type.small.copy(fontSize = 11.sp, color = Palette.faint))
                    }
                }
            }
        }
    }
}

private fun around(s: String, q: String): String {
    val i = if (q.isEmpty()) -1 else s.indexOf(q, ignoreCase = true)
    return if (i > 40) "…" + s.substring(i - 30) else s
}

private fun highlight(s: String, q: String) = buildAnnotatedString {
    if (q.isEmpty()) return@buildAnnotatedString append(s)
    var start = 0
    while (true) {
        val i = s.indexOf(q, start, ignoreCase = true)
        if (i < 0) { append(s.substring(start)); break }
        append(s.substring(start, i))
        withStyle(SpanStyle(color = Palette.teal, fontWeight = FontWeight.Bold, background = Palette.teal.copy(alpha = 0.15f))) { append(s.substring(i, i + q.length)) }
        start = i + q.length
    }
}

// ---------- Cestino ----------

@Composable
fun TrashScreen(hub: Hub) {
    var confirm by remember { mutableStateOf<String?>(null) }
    val store = hub.store
    // Solo le pagine finite nel cestino da sole: le sottopagine tornano con la loro madre.
    val items = store.pages.filter { it.trashed && store.page(it.parent)?.trashed != true }.sortedByDescending { it.updated }
    Box(Modifier.fillMaxSize().background(Palette.ink.copy(alpha = 0.97f)).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().widthIn(max = 760.dp).align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") { hub.trashOpen = false }
                Text("Cestino", style = Type.title, modifier = Modifier.weight(1f).padding(start = 6.dp))
                if (items.isNotEmpty()) Text(
                    "Svuota", style = Type.name.copy(color = Palette.danger),
                    modifier = Modifier.clip(CircleShape).bouncy { confirm = "*" }.padding(12.dp),
                )
            }
            if (items.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🗑️", fontSize = 54.sp)
                Gap(h = 10.dp)
                Text("Il cestino è vuoto", style = Type.title)
                Text("Le pagine eliminate finiscono qui", style = Type.body)
            }
            LazyColumn(contentPadding = PaddingValues(12.dp)) {
                itemsIndexed(items, key = { _, p -> p.id }) { i, p ->
                    Row(
                        Modifier.appear(i).animateItem().fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(Palette.panel).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(p.icon.ifEmpty { "📄" }, fontSize = 22.sp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(p.shownTitle, style = Type.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ago(p.updated), style = Type.small)
                        }
                        IconBtn(Icons.Rounded.Restore, "Ripristina", tint = Palette.teal) { store.trash(p.id, false); hub.say("Pagina ripristinata") }
                        IconBtn(Icons.Rounded.DeleteForever, "Elimina per sempre", tint = Palette.danger) { confirm = p.id }
                    }
                }
            }
        }
        confirm?.let { target ->
            Sheet({ confirm = null }) {
                Text(if (target == "*") "Svuotare il cestino?" else "Eliminare per sempre?", style = Type.title)
                Gap(h = 8.dp)
                Text("Le pagine, le sottopagine e i loro allegati non si potranno più recuperare.", style = Type.body.copy(textAlign = TextAlign.Center))
                Gap(h = 20.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(52.dp).clip(CircleShape).background(Palette.line).bouncy { confirm = null }, contentAlignment = Alignment.Center) {
                        Text("Annulla", style = Type.name)
                    }
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(CircleShape).background(Palette.danger).bouncy {
                            if (target == "*") items.forEach { store.deleteForever(it.id) } else store.deleteForever(target)
                            confirm = null
                            hub.say("Eliminata per sempre")
                        },
                        contentAlignment = Alignment.Center,
                    ) { Text("Elimina", style = Type.name.copy(color = Color.White, fontWeight = FontWeight.Bold)) }
                }
            }
        }
    }
}

// ---------- Immagine a schermo intero ----------

@Composable
fun ImageViewer(hub: Hub, file: java.io.File) {
    val image by produceState<ImageBitmap?>(null, file) { value = withContext(Dispatchers.IO) { Images.load(file, 2600) } }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
    }
    val appear = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(0.7f, Spring.StiffnessMediumLow)) }
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures(onDoubleTap = {
                if (scale > 1f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f
            })
        },
    ) {
        image?.let {
            Image(
                it, "Immagine",
                Modifier.fillMaxSize().transformable(transform).graphicsLayer {
                    scaleX = scale * appear.value; scaleY = scale * appear.value
                    translationX = offset.x; translationY = offset.y
                },
            )
        }
        Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
            IconBtn(Icons.Rounded.IosShare, "Condividi") { hub.shareFile(file) }
            IconBtn(Icons.Rounded.Close, "Chiudi") { hub.viewer = null }
        }
    }
}
