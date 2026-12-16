package app.dnote

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * Ogni campo inizia con un carattere invisibile: se sparisce, l'utente ha premuto Canc a inizio riga.
 * Le tastiere non mandano un tasto Canc affidabile sui campi vuoti, così funziona con tutte.
 */
private const val ZW = "​"

class EBlock(b: Block) {
    val id = b.id
    var type by mutableStateOf(b.type)
    var value by mutableStateOf(TextFieldValue(ZW + b.text, TextRange(1)))
    var checked by mutableStateOf(b.checked)
    var indent by mutableIntStateOf(b.indent)
    var ref by mutableStateOf(b.ref)
    var name by mutableStateOf(b.name)
    var size by mutableLongStateOf(b.size)
    val focus = FocusRequester()

    val text get() = value.text.removePrefix(ZW)
    fun setText(t: String, cursor: Int = t.length) { value = TextFieldValue(ZW + t, TextRange(cursor + 1)) }
    fun toBlock() = Block(id, type, text, checked, indent, ref, name, size)
}

/** Riga visibile dell'editor: il blocco, il suo numero se è in un elenco numerato. */
class Line(val b: EBlock, val number: Int)

class EditorState(private val hub: Hub, val pageId: String) {
    private val store get() = hub.store
    val blocks = mutableStateListOf<EBlock>().apply { addAll((store.page(pageId)?.blocks ?: listOf(Block())).map { EBlock(it) }) }
    var title by mutableStateOf(TextFieldValue(store.page(pageId)?.title ?: ""))
    var focused by mutableStateOf<String?>(null)
    var pendingFocus by mutableStateOf<Pair<String, Int>?>(null)
    var titleFocus = FocusRequester()
    var menuFor by mutableStateOf<String?>(null)
    var dragId by mutableStateOf<String?>(null)
    var dragOffset by mutableFloatStateOf(0f)
    /** Blocco che riceverà l'immagine o il file scelto. */
    var pickTarget: String? = null

    val focusedBlock get() = blocks.firstOrNull { it.id == focused }

    fun commit() {
        val t = title.text
        val list = blocks.map { it.toBlock() }
        store.update(pageId) { it.copy(title = t, blocks = list) }
    }

    fun index(b: EBlock) = blocks.indexOfFirst { it.id == b.id }

    fun focus(b: EBlock, cursor: Int) { pendingFocus = b.id to cursor }

    fun insertAfter(b: EBlock?, nb: Block): EBlock {
        val e = EBlock(nb)
        val i = b?.let { index(it) } ?: -1
        blocks.add(if (i < 0) blocks.size else i + 1, e)
        return e
    }

    fun onTitle(v: TextFieldValue) {
        if ('\n' in v.text) {
            title = TextFieldValue(v.text.replace("\n", ""))
            val first = blocks.firstOrNull()
            if (first != null && first.type == BType.Text && first.text.isEmpty()) focus(first, 0)
            else { val e = EBlock(Block()); blocks.add(0, e); focus(e, 0) }
        } else title = v
        commit()
    }

    fun onChange(b: EBlock, nv: TextFieldValue) {
        // La tastiera può mandare altri tasti a un blocco appena rimosso.
        if (index(b) < 0) return
        if (!nv.text.startsWith(ZW)) return backspaceAtStart(b)
        var v = nv
        if (v.selection.min < 1) v = v.copy(selection = TextRange(maxOf(1, v.selection.start), maxOf(1, v.selection.end)))
        val body = v.text.substring(1)
        if (b.type != BType.Code && '\n' in body) return enter(b, body)
        b.value = v
        if (b.type == BType.Text || b.type.isList) shortcut(b)
        commit()
    }

    /** Scorciatoie in stile Markdown all'inizio di una riga. */
    private fun shortcut(b: EBlock) {
        val t = b.text
        val rules = listOf(
            "# " to BType.H1, "## " to BType.H2, "### " to BType.H3,
            "- " to BType.Bullet, "* " to BType.Bullet, "1. " to BType.Numbered,
            "[] " to BType.Todo, "[ ] " to BType.Todo, "[x] " to BType.Todo,
            "> " to BType.Quote, "! " to BType.Callout, "```" to BType.Code,
        )
        if (t == "---") { b.setText(""); convert(b, BType.Divider); return }
        val (prefix, type) = rules.firstOrNull { (p, _) -> t.startsWith(p) && b.value.selection.max - 1 == p.length } ?: return
        if (b.type == type) return
        b.setText(t.removePrefix(prefix), 0)
        if (prefix == "[x] ") b.checked = true
        b.type = type
    }

    private fun enter(b: EBlock, body: String) {
        val lines = body.split('\n')
        // Invio su un elemento vuoto di un elenco: si esce dall'elenco, prima rientrando.
        if (lines.size == 2 && lines.all { it.isEmpty() } && b.type != BType.Text) {
            if (b.indent > 0) b.indent-- else { b.type = BType.Text; b.checked = false }
            b.setText("", 0)
            commit()
            return
        }
        b.setText(lines.first())
        val nextType = when {
            b.type.isList -> b.type
            else -> BType.Text
        }
        var last = b
        // Toggle aperto: la riga nuova finisce dentro.
        val childIndent = if (b.type == BType.Toggle && b.checked) b.indent + 1 else b.indent
        lines.drop(1).forEach { line ->
            last = insertAfter(last, Block(type = if (childIndent > b.indent) BType.Text else nextType, text = line, indent = childIndent))
        }
        focus(last, if (lines.size > 2) last.text.length else 0)
        commit()
    }

    private fun backspaceAtStart(b: EBlock) {
        when {
            b.type != BType.Text && b.type != BType.Code -> { b.type = BType.Text; b.checked = false; focus(b, 0) }
            b.type == BType.Code && b.text.isEmpty() -> { b.type = BType.Text; focus(b, 0) }
            b.type == BType.Code -> return
            b.indent > 0 -> { b.indent--; focus(b, 0) }
            else -> {
                val i = index(b)
                val prev = blocks.getOrNull(i - 1)
                if (prev == null) {
                    if (b.text.isEmpty() && blocks.size > 1) { blocks.removeAt(i); blocks.firstOrNull()?.let { focus(it, it.text.length) } }
                    else titleFocus.runCatching { requestFocus() }
                } else if (prev.type.hasText && prev.type != BType.Image) {
                    val at = prev.text.length
                    prev.setText(prev.text + b.text, at)
                    blocks.removeAt(i)
                    focus(prev, at)
                } else if (b.text.isEmpty()) {
                    blocks.removeAt(i)
                    blocks.getOrNull(i - 1)?.let { if (it.type.hasText) focus(it, it.text.length) }
                }
            }
        }
        commit()
    }

    fun convert(b: EBlock, type: BType, openPage: (String) -> Unit = {}, pick: (BType) -> Unit = {}) {
        if (b.text.startsWith("/")) b.setText("")
        when (type) {
            BType.Divider -> {
                b.type = BType.Divider
                b.setText("")
                val next = blocks.getOrNull(index(b) + 1)
                if (next != null && next.type == BType.Text && next.text.isEmpty()) focus(next, 0)
                else focus(insertAfter(b, Block(indent = b.indent)), 0)
            }
            BType.Image, BType.File -> { pickTarget = b.id; pick(type) }
            BType.Page -> {
                commit()
                val sub = store.create(pageId)
                if (b.text.isNotEmpty()) store.update(sub.id) { it.copy(title = b.text) }
                b.type = BType.Page
                b.ref = sub.id
                b.setText("")
                commit()
                openPage(sub.id)
            }
            else -> {
                b.type = type
                if (type == BType.Toggle) b.checked = true
                else if (type != BType.Todo) b.checked = false
                if (type == BType.Code && b.ref.isEmpty()) b.ref = ""
                focus(b, b.text.length)
            }
        }
        commit()
    }

    fun attach(block: Block) {
        val target = blocks.firstOrNull { it.id == pickTarget }
        pickTarget = null
        val e = if (target != null && target.type == BType.Text && target.text.isEmpty()) {
            target.type = block.type; target.ref = block.ref; target.name = block.name; target.size = block.size; target
        } else insertAfter(target ?: blocks.lastOrNull(), block.copy(indent = target?.indent ?: 0))
        val after = blocks.getOrNull(index(e) + 1)
        if (after == null || !after.type.hasText) focus(insertAfter(e, Block(indent = e.indent)), 0)
        commit()
    }

    fun indent(b: EBlock, delta: Int) {
        val prev = blocks.getOrNull(index(b) - 1)
        val max = if (prev == null) 0 else minOf(prev.indent + 1, 5)
        b.indent = (b.indent + delta).coerceIn(0, max)
        commit()
    }

    fun move(b: EBlock, delta: Int) {
        val i = index(b)
        val j = (i + delta).coerceIn(0, blocks.lastIndex)
        if (i == j) return
        blocks.add(j, blocks.removeAt(i))
        commit()
    }

    fun duplicate(b: EBlock) {
        val nb = b.toBlock().copy(id = newId())
        if (b.type == BType.Page) return
        val copy = if ((b.type == BType.Image || b.type == BType.File) && b.ref.isNotEmpty()) {
            val name = newId() + "." + b.ref.substringAfterLast('.', "bin")
            runCatching { hub.attachment(b.ref).copyTo(hub.attachment(name)) }
            nb.copy(ref = name)
        } else nb
        insertAfter(b, copy)
        commit()
    }

    fun delete(b: EBlock) {
        val i = index(b)
        if (i < 0) return
        blocks.removeAt(i)
        if (b.type == BType.Page && b.ref.isNotEmpty()) hub.trash(b.ref)
        // L'allegato resta finché la pagina non viene eliminata dal cestino: un errore si annulla rimettendolo.
        if ((b.type == BType.Image || b.type == BType.File) && b.ref.isNotEmpty() && store.pages.none { p -> p.id != pageId && p.blocks.any { it.ref == b.ref } }) {
            hub.attachment(b.ref).delete()
        }
        if (blocks.isEmpty()) blocks.add(EBlock(Block()))
        blocks.getOrNull((i - 1).coerceAtLeast(0))?.takeIf { it.type.hasText }?.let { focus(it, it.text.length) }
        commit()
    }

    /** Grassetto, corsivo, barrato, codice: segni Markdown attorno alla selezione. */
    fun format(mark: String) {
        val b = focusedBlock ?: return
        if (!b.type.hasText) return
        val v = b.value
        val s = v.selection.min
        val e = v.selection.max
        val t = v.text
        val before = t.substring(0, s)
        val after = t.substring(e)
        // Già formattato: si toglie.
        if (before.endsWith(mark) && after.startsWith(mark) && s - mark.length >= 1) {
            b.value = TextFieldValue(before.dropLast(mark.length) + t.substring(s, e) + after.drop(mark.length), TextRange(s - mark.length, e - mark.length))
        } else {
            b.value = TextFieldValue(before + mark + t.substring(s, e) + mark + after, TextRange(s + mark.length, e + mark.length))
        }
        commit()
    }

    fun addAtEnd() {
        val last = blocks.lastOrNull()
        if (last != null && last.type == BType.Text && last.text.isEmpty()) focus(last, 0)
        else focus(insertAfter(last, Block()), 0)
        commit()
    }

    /** Righe visibili: i figli dei toggle chiusi spariscono, gli elenchi numerati contano. */
    fun rows(): List<Line> {
        val out = ArrayList<Line>(blocks.size)
        val stack = ArrayList<Pair<Int, Boolean>>()
        val counters = IntArray(8)
        var prevNumbered = false
        var prevIndent = 0
        for (b in blocks) {
            while (stack.isNotEmpty() && stack.last().first >= b.indent) stack.removeAt(stack.lastIndex)
            val hidden = stack.any { !it.second }
            val ind = b.indent.coerceIn(0, 7)
            val number = if (b.type == BType.Numbered) {
                if (!prevNumbered && prevIndent <= ind) counters[ind] = 0
                for (k in ind + 1 until counters.size) counters[k] = 0
                counters[ind] += 1
                counters[ind]
            } else 0
            if (b.type != BType.Numbered) {
                // Un blocco diverso allo stesso livello interrompe la numerazione.
                for (k in ind until counters.size) counters[k] = 0
            }
            prevNumbered = b.type == BType.Numbered
            prevIndent = ind
            if (b.type == BType.Toggle) stack.add(b.indent to b.checked)
            if (!hidden) out.add(Line(b, number))
        }
        return out
    }
}

// ---------- Schermata ----------

@Composable
fun Editor(hub: Hub, pageId: String, wide: Boolean, onBack: (() -> Unit)?) {
    val state = remember(pageId) { EditorState(hub, pageId) }
    val page = hub.store.page(pageId) ?: return
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { hub.store.importFile(uri)?.let { state.attach(it) } ?: hub.say("Immagine non leggibile") }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { hub.store.importFile(uri)?.let { state.attach(it) } ?: hub.say("File non leggibile") }
    }
    val pick: (BType) -> Unit = { t ->
        if (t == BType.Image) pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        else pickFile.launch(arrayOf("*/*"))
    }
    val openPage: (String) -> Unit = { hub.open(it) }

    // Il cursore va nel blocco richiesto appena la riga esiste.
    LaunchedEffect(state.pendingFocus) {
        val (id, cursor) = state.pendingFocus ?: return@LaunchedEffect
        val b = state.blocks.firstOrNull { it.id == id } ?: return@LaunchedEffect
        val rowIndex = state.rows().indexOfFirst { it.b.id == id }
        if (rowIndex >= 0 && list.layoutInfo.visibleItemsInfo.none { it.key == id }) list.animateScrollToItem(rowIndex + 1)
        b.value = b.value.copy(selection = TextRange((cursor + 1).coerceIn(1, b.value.text.length)))
        repeat(10) {
            if (runCatching { b.focus.requestFocus() }.isSuccess) return@repeat
            delay(16)
        }
        state.pendingFocus = null
    }
    // Una pagina nuova e vuota parte dal titolo.
    LaunchedEffect(pageId) {
        if (page.title.isEmpty() && page.blocks.size == 1 && page.blocks[0].text.isEmpty()) {
            delay(350)
            runCatching { state.titleFocus.requestFocus() }
        }
    }
    DisposableEffect(pageId) { onDispose { state.commit(); hub.store.saveNow() } }

    val rows by remember(state) { derivedStateOf { state.rows() } }
    val maxWidth = 760.dp

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(hub, page, onBack)
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "__header") {
                    Header(hub, state, page, Modifier.widthIn(max = maxWidth))
                }
                items(rows, key = { it.b.id }) { row ->
                    val dragging = state.dragId == row.b.id
                    val mod = if (dragging) Modifier.zIndex(2f).graphicsLayer {
                        translationY = state.dragOffset
                        scaleX = 1.02f; scaleY = 1.02f
                        shadowElevation = 24f
                    } else Modifier.animateItem(fadeInSpec = tween(220), placementSpec = spring(0.8f, Spring.StiffnessMediumLow))
                    BlockRow(hub, state, row, list, mod.widthIn(max = maxWidth).fillMaxWidth(), openPage)
                }
                item(key = "__end") {
                    Box(
                        Modifier.widthIn(max = maxWidth).fillMaxWidth().height(220.dp)
                            .pointerInput(Unit) { detectTapGestures { state.addAtEnd() } },
                    )
                }
            }
            SlashMenu(state, openPage, pick)
            AnimatedVisibility(
                state.focused != null,
                enter = slideInVertically(spring(0.8f, Spring.StiffnessMedium)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Toolbar(state, pick, openPage) {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }
            }
            if (state.focused == null) Spacer(Modifier.navigationBarsPadding())
        }
        state.menuFor?.let { id ->
            state.blocks.firstOrNull { it.id == id }?.let { b -> BlockMenu(hub, state, b, openPage, pick) { state.menuFor = null } }
        }
    }
}

@Composable
private fun TopBar(hub: Hub, page: Page, onBack: (() -> Unit)?) {
    val parent = page.parent?.let { hub.store.page(it) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro", onClick = onBack) else Gap(w = 12.dp)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (parent != null) {
                Text(
                    "${parent.icon.ifEmpty { "📄" }} ${parent.shownTitle}",
                    style = Type.small, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).bouncy { hub.open(parent.id) }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text("/", style = Type.small.copy(color = Palette.faint))
            }
            Text(
                "${page.icon.ifEmpty { "📄" }} ${page.shownTitle}", style = Type.small.copy(color = Palette.text), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Star(page.favorite) { hub.store.update(page.id, touch = false) { it.copy(favorite = !it.favorite) } }
        IconBtn(Icons.Rounded.MoreHoriz, "Altro") { hub.pageMenu = page.id }
    }
}

@Composable
fun Star(on: Boolean, onClick: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val haptic = LocalHapticFeedback.current
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on) {
        if (first) { first = false; return@LaunchedEffect }
        scale.snapTo(0.5f)
        scale.animateTo(1f, spring(0.3f, Spring.StiffnessMedium))
    }
    val tint by animateColorAsState(if (on) Palette.amber else Palette.muted, label = "star")
    IconBtn(
        if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (on) "Togli dai preferiti" else "Aggiungi ai preferiti",
        Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, tint = tint,
    ) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }
}

@Composable
private fun Header(hub: Hub, state: EditorState, page: Page, modifier: Modifier) {
    var emojiOpen by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            Box(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(110.dp).clip(RoundedCornerShape(24.dp))
                    .background(coverBrush(page.cover))
                    .bouncy(0.98f) { hub.store.update(page.id, touch = false) { it.copy(cover = (it.cover + 1).mod(Covers.size)) } },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    for (i in 1..6) drawCircle(Color.White.copy(alpha = 0.07f), size.height * 0.4f * i, Offset(size.width * 0.9f, size.height * 1.1f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                }
                Text("Tocca per cambiare colore", style = Type.small.copy(color = Color.White.copy(alpha = 0.7f)), modifier = Modifier.align(Alignment.TopEnd).padding(12.dp))
            }
            Box(
                Modifier.padding(start = 28.dp).align(Alignment.BottomStart).size(76.dp).clip(RoundedCornerShape(24.dp))
                    .background(Palette.raised).border(2.dp, Palette.ink, RoundedCornerShape(24.dp)).bouncy(0.88f) { emojiOpen = !emojiOpen },
                contentAlignment = Alignment.Center,
            ) {
                if (page.icon.isNotEmpty()) Text(page.icon, fontSize = 40.sp)
                else Icon(Icons.Rounded.AddReaction, "Scegli un'icona", tint = Palette.muted, modifier = Modifier.size(30.dp))
            }
        }
        AnimatedVisibility(emojiOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            EmojiGrid { e ->
                hub.store.update(page.id, touch = false) { it.copy(icon = e) }
                emojiOpen = false
            }
        }
        BasicTextField(
            state.title, state::onTitle,
            Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 14.dp, bottom = 6.dp).focusRequester(state.titleFocus)
                .onFocusChanged { if (it.isFocused) state.focused = null },
            textStyle = Type.hero.copy(fontSize = 32.sp, lineHeight = 38.sp),
            cursorBrush = SolidColor(Palette.teal),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box {
                    if (state.title.text.isEmpty()) Text("Senza titolo", style = Type.hero.copy(fontSize = 32.sp, color = Palette.faint))
                    inner()
                }
            },
        )
        val words = state.blocks.sumOf { b -> plain(b.text).split(Regex("\\s+")).count { it.isNotBlank() } }
        Text(
            "Modificata ${java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.ITALIAN).format(Date(page.updated))} · $words ${if (words == 1) "parola" else "parole"}",
            style = Type.small.copy(color = Palette.faint), modifier = Modifier.padding(horizontal = 26.dp).padding(bottom = 14.dp),
        )
    }
}

private val emojis = listOf(
    "📄", "📝", "📒", "📓", "📚", "💡", "⭐", "🔥", "✅", "📌", "📎", "🗂️", "🗓️", "⏰", "🎯", "🚀",
    "💼", "🏠", "🛒", "🍝", "☕", "🍕", "🎵", "🎬", "📷", "🎨", "✈️", "🏖️", "⛰️", "🌱", "🌙", "☀️",
    "❤️", "💜", "💙", "💚", "🧠", "💪", "🏃", "🧘", "💰", "📈", "🧾", "🔑", "🔒", "🛠️", "💻", "📱",
    "🐶", "🐱", "🎁", "🎉", "🎓", "📖", "✏️", "🧩", "🎮", "⚽", "🍷", "🌍", "🧪", "🔭", "👋", "🤝",
)

@Composable
private fun EmojiGrid(onPick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(22.dp)).background(Palette.panel).padding(10.dp)) {
        emojis.chunked(8).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { e ->
                    Box(Modifier.size(38.dp).clip(CircleShape).bouncy(0.8f) { onPick(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 22.sp) }
                }
            }
        }
        Text(
            "Rimuovi icona", style = Type.small,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).bouncy { onPick("") }.padding(10.dp),
        )
    }
}

// ---------- Blocchi ----------

private fun textStyleFor(type: BType): TextStyle = when (type) {
    BType.H1 -> TextStyle(fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, color = Palette.text)
    BType.H2 -> TextStyle(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, color = Palette.text)
    BType.H3 -> TextStyle(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
    BType.Quote -> TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontStyle = FontStyle.Italic, color = Palette.text)
    BType.Code -> Type.mono
    BType.Image -> Type.small.copy(fontSize = 13.sp)
    else -> TextStyle(fontSize = 16.sp, lineHeight = 25.sp, color = Palette.text)
}

@Composable
private fun BlockRow(hub: Hub, state: EditorState, row: Line, list: LazyListState, modifier: Modifier, openPage: (String) -> Unit) {
    val b = row.b
    val focused = state.focused == b.id
    val top = when (b.type) { BType.H1 -> 18.dp; BType.H2 -> 14.dp; BType.H3 -> 8.dp; BType.Code, BType.Callout, BType.Image, BType.File -> 6.dp; else -> 0.dp }
    Row(modifier.padding(top = top).padding(start = 6.dp, end = 16.dp), verticalAlignment = Alignment.Top) {
        Handle(state, b, list, focused)
        Row(Modifier.weight(1f).padding(start = (22 * b.indent).dp), verticalAlignment = Alignment.Top) {
            when (b.type) {
                BType.Divider -> Divider(state, b)
                BType.Image -> ImageBlock(hub, state, b)
                BType.File -> FileBlock(hub, state, b)
                BType.Page -> PageLink(hub, state, b, openPage)
                BType.Code -> CodeBlock(hub, state, b)
                BType.Callout -> Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.blue.copy(alpha = 0.12f))
                        .border(1.dp, Palette.blue.copy(alpha = 0.25f), RoundedCornerShape(18.dp)).padding(14.dp),
                ) {
                    Text("💡", fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp, top = 1.dp))
                    Field(state, b, Modifier.weight(1f))
                }
                BType.Quote -> Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 4.dp)) {
                    Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(Palette.brand))
                    Field(state, b, Modifier.weight(1f).padding(start = 14.dp))
                }
                else -> {
                    Marker(state, b, row.number)
                    Field(state, b, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Maniglia a sinistra del blocco: tocco = menu del blocco, trascinamento = spostalo. */
@Composable
private fun Handle(state: EditorState, b: EBlock, list: LazyListState, focused: Boolean) {
    val haptic = LocalHapticFeedback.current
    val alpha by animateFloatAsState(if (focused || state.dragId == b.id) 1f else 0f, tween(200), label = "handle")
    Box(
        Modifier.padding(top = 2.dp).size(24.dp, 26.dp).graphicsLayer { this.alpha = alpha }
            .pointerInput(b.id) { detectTapGestures { state.menuFor = b.id } }
            .pointerInput(b.id) {
                detectDragGestures(
                    onDragStart = { state.dragId = b.id; state.dragOffset = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDragEnd = { state.dragId = null; state.dragOffset = 0f; state.commit() },
                    onDragCancel = { state.dragId = null; state.dragOffset = 0f; state.commit() },
                    onDrag = { change, amount ->
                        change.consume()
                        state.dragOffset += amount.y
                        val items = list.layoutInfo.visibleItemsInfo
                        val cur = items.firstOrNull { it.key == b.id } ?: return@detectDragGestures
                        val center = cur.offset + state.dragOffset + cur.size / 2f
                        val target = items.firstOrNull {
                            it.key != b.id && it.key is String && !(it.key as String).startsWith("__") &&
                                center > it.offset && center < it.offset + it.size &&
                                (if (it.index > cur.index) center > it.offset + it.size / 2f else center < it.offset + it.size / 2f)
                        } ?: return@detectDragGestures
                        val from = state.blocks.indexOfFirst { it.id == b.id }
                        val to = state.blocks.indexOfFirst { it.id == target.key }
                        if (from < 0 || to < 0) return@detectDragGestures
                        state.blocks.add(to, state.blocks.removeAt(from))
                        val newOffset = if (target.index > cur.index) cur.offset + target.size else target.offset
                        state.dragOffset += cur.offset - newOffset
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.DragIndicator, "Sposta o modifica il blocco", tint = Palette.faint, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun Marker(state: EditorState, b: EBlock, number: Int) {
    val haptic = LocalHapticFeedback.current
    val h = 25.dp
    when (b.type) {
        BType.Bullet -> Box(Modifier.size(26.dp, h), contentAlignment = Alignment.Center) {
            val c = Palette.teal
            Canvas(Modifier.size(7.dp)) {
                when (b.indent % 3) {
                    0 -> drawCircle(c)
                    1 -> drawCircle(c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f))
                    else -> drawRect(c)
                }
            }
        }
        BType.Numbered -> Box(Modifier.widthIn(min = 26.dp).height(h).padding(end = 4.dp), contentAlignment = Alignment.CenterStart) {
            Text("$number.", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Palette.blue))
        }
        BType.Todo -> Box(Modifier.size(30.dp, h), contentAlignment = Alignment.CenterStart) {
            Checkbox(b.checked) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                b.checked = !b.checked
                state.commit()
            }
        }
        BType.Toggle -> {
            val rot by animateFloatAsState(if (b.checked) 90f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "toggle")
            Box(
                Modifier.size(26.dp, h).clip(CircleShape).bouncy(0.8f) { b.checked = !b.checked; state.commit() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ChevronRight, if (b.checked) "Chiudi" else "Apri", tint = Palette.violet, modifier = Modifier.graphicsLayer { rotationZ = rot }) }
        }
        else -> {}
    }
}

/** Casella da spuntare: si riempie col gradiente e la spunta si disegna. */
@Composable
fun Checkbox(checked: Boolean, onToggle: () -> Unit) {
    val p by animateFloatAsState(if (checked) 1f else 0f, spring(0.55f, Spring.StiffnessMediumLow), label = "check")
    Box(
        Modifier.size(21.dp).clip(RoundedCornerShape(7.dp))
            .background(if (p > 0.01f) Brush.linearGradient(listOf(Palette.teal.copy(alpha = p), Palette.blue.copy(alpha = p))) else SolidColor(Color.Transparent))
            .border(2.dp, if (checked) Color.Transparent else Palette.muted, RoundedCornerShape(7.dp))
            .bouncy(0.75f, onClick = onToggle),
    ) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val a = Offset(0f, size.height * 0.55f)
            val m = Offset(size.width * 0.38f, size.height * 0.9f)
            val z = Offset(size.width, size.height * 0.1f)
            val first = (p * 2f).coerceIn(0f, 1f)
            val second = (p * 2f - 1f).coerceIn(0f, 1f)
            if (first > 0f) drawLine(Color.White, a, a + (m - a) * first, 5f, StrokeCap.Round)
            if (second > 0f) drawLine(Color.White, m, m + (z - m) * second, 5f, StrokeCap.Round)
        }
    }
}

@Composable
private fun Field(state: EditorState, b: EBlock, modifier: Modifier, style: TextStyle = textStyleFor(b.type), transform: VisualTransformation? = null) {
    val done = b.type == BType.Todo && b.checked
    val color by animateColorAsState(if (done) Palette.muted else style.color, label = "done")
    val st = style.copy(color = color, textDecoration = if (done) TextDecoration.LineThrough else null)
    val hint = when {
        b.type == BType.Text && state.focused != b.id -> ""
        b.type == BType.Image -> "Aggiungi una didascalia"
        else -> b.type.hint
    }
    BasicTextField(
        b.value, { state.onChange(b, it) },
        modifier.fillMaxWidth().focusRequester(b.focus).onFocusChanged {
            if (it.isFocused) state.focused = b.id else if (state.focused == b.id) state.focused = null
        },
        textStyle = st,
        cursorBrush = Brush.verticalGradient(listOf(Palette.teal, Palette.blue)),
        visualTransformation = transform ?: remember(state.focused == b.id) { InlineStyles(state.focused == b.id) },
        keyboardOptions = KeyboardOptions(capitalization = if (b.type == BType.Code) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, autoCorrectEnabled = b.type != BType.Code),
        decorationBox = { inner ->
            Box {
                if (b.text.isEmpty() && hint.isNotEmpty()) Text(hint, style = st.copy(color = Palette.faint, textDecoration = null))
                inner()
            }
        },
    )
}

@Composable
private fun Divider(state: EditorState, b: EBlock) {
    Box(
        Modifier.fillMaxWidth().height(28.dp).pointerInput(b.id) { detectTapGestures(onLongPress = { state.menuFor = b.id }, onTap = { state.menuFor = b.id }) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Palette.blue.copy(alpha = 0.6f), Palette.violet.copy(alpha = 0.6f), Color.Transparent))))
    }
}

@Composable
private fun CodeBlock(hub: Hub, state: EditorState, b: EBlock) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0E0C22)).border(1.dp, Palette.line, RoundedCornerShape(18.dp))) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.padding(end = 8.dp)) {
                listOf(Palette.danger, Palette.amber, Color(0xFF5BE08A)).forEach { Box(Modifier.padding(end = 5.dp).size(9.dp).clip(CircleShape).background(it.copy(alpha = 0.8f))) }
            }
            BasicTextField(
                b.ref, { b.ref = it.take(20).lowercase(); state.commit() }, Modifier.weight(1f),
                textStyle = Type.small.copy(color = Palette.muted, fontFamily = FontFamily.Monospace), singleLine = true,
                cursorBrush = SolidColor(Palette.teal),
                decorationBox = { inner -> Box { if (b.ref.isEmpty()) Text("linguaggio", style = Type.small.copy(color = Palette.faint, fontFamily = FontFamily.Monospace)); inner() } },
            )
            IconBtn(Icons.Rounded.ContentCopy, "Copia il codice", tint = Palette.muted, size = 38.dp) {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("codice", b.text))
                hub.say("Codice copiato")
            }
        }
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Field(state, b, Modifier.widthIn(min = 280.dp).padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 2.dp), Type.mono, remember { CodeColors() })
        }
    }
}

@Composable
private fun ImageBlock(hub: Hub, state: EditorState, b: EBlock) {
    val file = remember(b.ref) { hub.attachment(b.ref) }
    val image by produceState<ImageBitmap?>(null, b.ref) { value = withContext(Dispatchers.IO) { Images.load(file) } }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.panel)
                .pointerInput(b.id) { detectTapGestures(onLongPress = { state.menuFor = b.id }, onTap = { hub.viewer = file }) },
            contentAlignment = Alignment.Center,
        ) {
            val img = image
            if (img != null) {
                val anim = remember { Animatable(0f) }
                LaunchedEffect(Unit) { anim.animateTo(1f, tween(450)) }
                Image(
                    img, b.text.ifBlank { "Immagine" },
                    Modifier.fillMaxWidth().aspectRatio((img.width.toFloat() / img.height).coerceIn(0.5f, 3f))
                        .graphicsLayer { alpha = anim.value; scaleX = 1.04f - 0.04f * anim.value; scaleY = scaleX },
                    contentScale = ContentScale.Crop,
                )
            } else Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Image, null, tint = Palette.faint, modifier = Modifier.size(40.dp))
            }
        }
        Field(state, b, Modifier.padding(top = 6.dp, start = 4.dp))
    }
}

@Composable
private fun FileBlock(hub: Hub, state: EditorState, b: EBlock) {
    val ext = b.name.substringAfterLast('.', "").uppercase().take(4)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(18.dp))
            .pointerInput(b.id) { detectTapGestures(onLongPress = { state.menuFor = b.id }, onTap = { hub.openFile(b.toBlock()) }) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Palette.brand), contentAlignment = Alignment.Center) {
            if (ext.isNotEmpty()) Text(ext, style = Type.label.copy(color = Color.White, letterSpacing = 0.5.sp))
            else Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null, tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(b.name.ifEmpty { "File" }, style = Type.name.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(humanSize(b.size) + " · tocca per aprire", style = Type.small)
        }
        IconBtn(Icons.Rounded.IosShare, "Condividi", tint = Palette.muted, size = 38.dp) { hub.shareFile(hub.attachment(b.ref), b.name) }
    }
}

fun humanSize(n: Long): String = when {
    n >= 1 shl 20 -> "%.1f MB".format(n / 1048576.0)
    n >= 1024 -> "${n / 1024} KB"
    else -> "$n B"
}

@Composable
private fun PageLink(hub: Hub, state: EditorState, b: EBlock, openPage: (String) -> Unit) {
    val p = hub.store.page(b.ref)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .pointerInput(b.id) { detectTapGestures(onLongPress = { state.menuFor = b.id }, onTap = { if (p != null) openPage(p.id) }) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Palette.panel), contentAlignment = Alignment.Center) {
            Text(p?.icon?.ifEmpty { "📄" } ?: "🗑️", fontSize = 16.sp)
        }
        Text(
            p?.let { if (it.trashed) "${it.shownTitle} (nel cestino)" else it.shownTitle } ?: "Pagina eliminata",
            style = Type.name.copy(textDecoration = TextDecoration.Underline), modifier = Modifier.padding(start = 10.dp).weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Rounded.ChevronRight, null, tint = Palette.faint)
    }
}

// ---------- Menu "/" e barra sopra la tastiera ----------

private val pickerTypes = listOf(
    BType.Text, BType.H1, BType.H2, BType.H3, BType.Todo, BType.Bullet, BType.Numbered, BType.Toggle,
    BType.Quote, BType.Callout, BType.Code, BType.Divider, BType.Image, BType.File, BType.Page,
)

fun BType.icon(): ImageVector = when (this) {
    BType.Text -> Icons.AutoMirrored.Rounded.Notes
    BType.H1 -> Icons.Rounded.Title
    BType.H2 -> Icons.Rounded.TextFields
    BType.H3 -> Icons.Rounded.FormatSize
    BType.Bullet -> Icons.AutoMirrored.Rounded.FormatListBulleted
    BType.Numbered -> Icons.Rounded.FormatListNumbered
    BType.Todo -> Icons.Rounded.CheckBox
    BType.Toggle -> Icons.Rounded.ArrowRight
    BType.Quote -> Icons.Rounded.FormatQuote
    BType.Callout -> Icons.Rounded.Lightbulb
    BType.Code -> Icons.Rounded.Code
    BType.Divider -> Icons.Rounded.HorizontalRule
    BType.Image -> Icons.Rounded.Image
    BType.File -> Icons.Rounded.AttachFile
    BType.Page -> Icons.Rounded.Description
}

private fun BType.desc(): String = when (this) {
    BType.Text -> "Testo semplice"
    BType.H1 -> "Titolo grande di sezione"
    BType.H2 -> "Titolo medio"
    BType.H3 -> "Titolo piccolo"
    BType.Bullet -> "Elenco con i pallini"
    BType.Numbered -> "Elenco con i numeri"
    BType.Todo -> "Lista di cose da fare"
    BType.Toggle -> "Nasconde ciò che c'è dentro"
    BType.Quote -> "Una citazione"
    BType.Callout -> "Un riquadro in evidenza"
    BType.Code -> "Codice con i colori"
    BType.Divider -> "Una linea di separazione"
    BType.Image -> "Una foto dalla galleria"
    BType.File -> "Qualsiasi file"
    BType.Page -> "Una pagina dentro questa"
}

@Composable
private fun SlashMenu(state: EditorState, openPage: (String) -> Unit, pick: (BType) -> Unit) {
    val b = state.focusedBlock
    val query = b?.text?.takeIf { it.startsWith("/") && it.length <= 16 && ' ' !in it.trim() && '\n' !in it }?.drop(1)
    val matches = remember(query) {
        query?.let { q -> pickerTypes.filter { it.label.contains(q, true) || it.name.contains(q, true) || it.desc().contains(q, true) } }.orEmpty()
    }
    AnimatedVisibility(
        query != null && matches.isNotEmpty(),
        enter = scaleIn(spring(0.7f, Spring.StiffnessMedium), 0.9f, androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)) + fadeIn(),
        exit = fadeOut(tween(120)),
    ) {
        LazyColumnBox {
            Text("BLOCCHI", style = Type.label, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
            matches.forEach { t ->
                PickerRow(t) { if (b != null) state.convert(b, t, openPage, pick) }
            }
        }
    }
}

@Composable
private fun LazyColumnBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().heightIn(max = 280.dp)
            .clip(RoundedCornerShape(24.dp)).background(Palette.raised).border(1.dp, Palette.line, RoundedCornerShape(24.dp))
            .verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
        content = content,
    )
}

@Composable
private fun PickerRow(t: BType, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().bouncy(0.97f, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Palette.panel).border(1.dp, Palette.line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(t.icon(), null, tint = Palette.teal, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(t.label, style = Type.name.copy(fontSize = 15.sp))
            Text(t.desc(), style = Type.small)
        }
    }
}

@Composable
private fun Toolbar(state: EditorState, pick: (BType) -> Unit, openPage: (String) -> Unit, onDone: () -> Unit) {
    val b = state.focusedBlock
    Row(
        Modifier.fillMaxWidth().background(Palette.panel).border(1.dp, Palette.line).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool(Icons.Rounded.Add, "Blocchi") { if (b != null) state.menuFor = b.id }
            Tool(BType.Todo.icon(), "Da fare", b?.type == BType.Todo) { b?.let { state.convert(it, if (it.type == BType.Todo) BType.Text else BType.Todo) } }
            Tool(BType.Bullet.icon(), "Elenco puntato", b?.type == BType.Bullet) { b?.let { state.convert(it, if (it.type == BType.Bullet) BType.Text else BType.Bullet) } }
            Tool(BType.Numbered.icon(), "Elenco numerato", b?.type == BType.Numbered) { b?.let { state.convert(it, if (it.type == BType.Numbered) BType.Text else BType.Numbered) } }
            Tool(Icons.Rounded.Title, "Titolo", b?.type in listOf(BType.H1, BType.H2, BType.H3)) {
                b?.let { state.convert(it, when (it.type) { BType.H1 -> BType.H2; BType.H2 -> BType.H3; BType.H3 -> BType.Text; else -> BType.H1 }) }
            }
            Sep()
            Tool(Icons.Rounded.FormatBold, "Grassetto") { state.format("**") }
            Tool(Icons.Rounded.FormatItalic, "Corsivo") { state.format("*") }
            Tool(Icons.Rounded.FormatStrikethrough, "Barrato") { state.format("~~") }
            Tool(Icons.Rounded.Code, "Codice in linea") { state.format("`") }
            Sep()
            Tool(Icons.AutoMirrored.Rounded.FormatIndentIncrease, "Rientra") { b?.let { state.indent(it, 1) } }
            Tool(Icons.AutoMirrored.Rounded.FormatIndentDecrease, "Riduci rientro") { b?.let { state.indent(it, -1) } }
            Tool(Icons.Rounded.KeyboardArrowUp, "Sposta su") { b?.let { state.move(it, -1) } }
            Tool(Icons.Rounded.KeyboardArrowDown, "Sposta giù") { b?.let { state.move(it, 1) } }
            Sep()
            Tool(Icons.Rounded.Image, "Immagine") { b?.let { state.convert(it, BType.Image, openPage, pick) } }
            Tool(Icons.Rounded.AttachFile, "File") { b?.let { state.convert(it, BType.File, openPage, pick) } }
            Tool(Icons.Rounded.Code, "Blocco di codice", b?.type == BType.Code) { b?.let { state.convert(it, if (it.type == BType.Code) BType.Text else BType.Code) } }
        }
        Box(Modifier.padding(horizontal = 6.dp).size(42.dp).clip(RoundedCornerShape(14.dp)).background(Palette.brand).bouncy(0.85f, onClick = onDone), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.KeyboardHide, "Chiudi tastiera", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, desc: String, active: Boolean = false, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Palette.teal.copy(alpha = 0.18f) else Color.Transparent, label = "tool")
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            // Il tocco non deve rubare il fuoco al testo: così la tastiera resta aperta.
            .bouncy(0.82f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (active) Palette.teal else Palette.text, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun Sep() = Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 24.dp).background(Palette.line))

// ---------- Menu del blocco ----------

@Composable
private fun BlockMenu(hub: Hub, state: EditorState, b: EBlock, openPage: (String) -> Unit, pick: (BType) -> Unit, onClose: () -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, spring(0.8f, Spring.StiffnessMediumLow)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = anim.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - anim.value) * 400f }
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Palette.panel)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding().imePadding().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(CircleShape).background(Palette.line))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuAction(Icons.Rounded.KeyboardArrowUp, "Su", Modifier.weight(1f)) { state.move(b, -1) }
                MenuAction(Icons.Rounded.KeyboardArrowDown, "Giù", Modifier.weight(1f)) { state.move(b, 1) }
                MenuAction(Icons.Rounded.ContentCopy, "Duplica", Modifier.weight(1f)) { state.duplicate(b); onClose() }
                MenuAction(Icons.Rounded.DeleteOutline, "Elimina", Modifier.weight(1f), Palette.danger) { state.delete(b); onClose() }
            }
            if (b.type.hasText || b.type == BType.Divider) {
                Text("TRASFORMA IN", style = Type.label, modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 4.dp))
                pickerTypes.filter { it.hasText && it != b.type && it != BType.Image }.forEach { t ->
                    PickerRow(t) { onClose(); state.convert(b, t, openPage, pick) }
                }
                Text("AGGIUNGI SOTTO", style = Type.label, modifier = Modifier.padding(start = 18.dp, top = 10.dp, bottom = 4.dp))
            } else Text("AGGIUNGI SOTTO", style = Type.label, modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 4.dp))
            pickerTypes.filter { !it.hasText || it == BType.Image }.forEach { t ->
                PickerRow(t) {
                    onClose()
                    val e = state.insertAfter(b, Block(indent = b.indent))
                    state.convert(e, t, openPage, pick)
                }
            }
        }
    }
}

@Composable
fun MenuAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Palette.text, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Palette.raised).bouncy(0.92f, onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint)
        Gap(h = 4.dp)
        Text(label, style = Type.small.copy(color = tint))
    }
}

// ---------- Stili del testo ----------

/** Grassetto, corsivo, barrato, codice e link resi dal vivo; i segni restano visibili ma tenui. */
class InlineStyles(private val showMarks: Boolean = true) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = AnnotatedString.Builder(text)
        // Fuori dal blocco in scrittura i segni si nascondono: restano nel testo ma senza larghezza.
        val mark = if (showMarks) SpanStyle(color = Palette.faint) else SpanStyle(color = Color.Transparent, fontSize = 0.01.sp, letterSpacing = 0.sp)
        fun apply(re: Regex, style: SpanStyle, markLen: Int) {
            re.findAll(s).forEach { m ->
                out.addStyle(style, m.range.first, m.range.last + 1)
                out.addStyle(mark, m.range.first, m.range.first + markLen)
                out.addStyle(mark, m.range.last + 1 - markLen, m.range.last + 1)
            }
        }
        apply(Regex("""\*\*(?=\S)(.+?)(?<=\S)\*\*"""), SpanStyle(fontWeight = FontWeight.Bold), 2)
        apply(Regex("""(?<![*\w])\*(?=[^*\s])([^*]+?)(?<=\S)\*(?![*\w])"""), SpanStyle(fontStyle = FontStyle.Italic), 1)
        apply(Regex("""~~(?=\S)(.+?)(?<=\S)~~"""), SpanStyle(textDecoration = TextDecoration.LineThrough), 2)
        apply(Regex("""`([^`\n]+)`"""), SpanStyle(fontFamily = FontFamily.Monospace, color = Palette.pink, background = Palette.pink.copy(alpha = 0.12f)), 1)
        Regex("""https?://\S+""").findAll(s).forEach { m ->
            out.addStyle(SpanStyle(color = Palette.blue, textDecoration = TextDecoration.Underline), m.range.first, m.range.last + 1)
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}

/** Colori del codice: parole chiave, stringhe, numeri e commenti, validi per i linguaggi più comuni. */
class CodeColors : VisualTransformation {
    private val keywords = Regex(
        """\b(fun|val|var|class|object|interface|if|else|when|for|while|do|return|break|continue|import|package|def|function|const|let|async|await|public|private|protected|static|void|int|float|double|bool|boolean|string|true|false|null|None|True|False|new|this|self|try|catch|finally|throw|in|is|as|from|with|yield|lambda|struct|enum|impl|pub|match|select|insert|update|delete|where|and|or|not|echo|then|fi|elif)\b""",
    )
    private val strings = Regex(""""(\\.|[^"\\])*"|'(\\.|[^'\\])*'""")
    private val numbers = Regex("""\b\d+(\.\d+)?\b""")
    private val comments = Regex("""(//|#(?!include)).*$|/\*[\s\S]*?\*/""", RegexOption.MULTILINE)
    private val calls = Regex("""\b([A-Za-z_]\w*)(?=\()""")

    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = AnnotatedString.Builder(text)
        calls.findAll(s).forEach { out.addStyle(SpanStyle(color = Color(0xFF7CC4FF)), it.range.first, it.range.last + 1) }
        keywords.findAll(s).forEach { out.addStyle(SpanStyle(color = Color(0xFFC792FF), fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1) }
        numbers.findAll(s).forEach { out.addStyle(SpanStyle(color = Color(0xFFFFB86B)), it.range.first, it.range.last + 1) }
        strings.findAll(s).forEach { out.addStyle(SpanStyle(color = Color(0xFF8BE9B0)), it.range.first, it.range.last + 1) }
        comments.findAll(s).forEach { out.addStyle(SpanStyle(color = Palette.faint, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1) }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}
