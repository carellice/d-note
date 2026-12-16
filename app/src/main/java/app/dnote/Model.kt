package app.dnote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class BType(val label: String, val hint: String) {
    Text("Testo", "Scrivi qualcosa, o / per i blocchi"),
    H1("Titolo", "Titolo"),
    H2("Sottotitolo", "Sottotitolo"),
    H3("Intestazione", "Intestazione"),
    Bullet("Elenco puntato", "Elemento"),
    Numbered("Elenco numerato", "Elemento"),
    Todo("Da fare", "Da fare"),
    Toggle("Elenco a scomparsa", "Elemento a scomparsa"),
    Quote("Citazione", "Citazione"),
    Callout("Riquadro", "Scrivi una nota in evidenza"),
    Code("Codice", "Codice"),
    Divider("Separatore", ""),
    Image("Immagine", "Didascalia"),
    File("File", ""),
    Page("Sottopagina", "");

    val isList get() = this == Bullet || this == Numbered || this == Todo || this == Toggle
    val hasText get() = this != Divider && this != File && this != Page
}

data class Block(
    val id: String = newId(),
    val type: BType = BType.Text,
    val text: String = "",
    val checked: Boolean = false,
    val indent: Int = 0,
    /** Codice: linguaggio. Immagine/file: nome del file negli allegati. Sottopagina: id della pagina. */
    val ref: String = "",
    /** File: nome originale mostrato all'utente. */
    val name: String = "",
    val size: Long = 0,
)

data class Page(
    val id: String = newId(),
    val title: String = "",
    val icon: String = "",
    val cover: Int = 0,
    val parent: String? = null,
    val favorite: Boolean = false,
    val trashed: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    val updated: Long = System.currentTimeMillis(),
    val blocks: List<Block> = listOf(Block()),
) {
    val shownTitle get() = title.ifBlank { "Senza titolo" }

    /** Prima riga di testo, per le anteprime delle card. */
    val preview: String
        get() = blocks.asSequence().filter { it.type.hasText && it.type != BType.Image }
            .map { plain(it.text) }.filter { it.isNotBlank() }.take(3).joinToString(" · ")
}

fun newId(): String = UUID.randomUUID().toString().take(12)

/** Il testo senza i segni di formattazione in linea. */
fun plain(s: String) = s.replace(Regex("""\*\*|~~|`|(?<!\w)[*_](?=\S)|(?<=\S)[*_](?!\w)"""), "")

// ---------- JSON ----------

private fun Block.toJson() = JSONObject().apply {
    put("id", id); put("t", type.name); put("x", text)
    if (checked) put("c", true)
    if (indent > 0) put("i", indent)
    if (ref.isNotEmpty()) put("r", ref)
    if (name.isNotEmpty()) put("n", name)
    if (size > 0) put("s", size)
}

private fun blockOf(o: JSONObject) = Block(
    id = o.optString("id").ifEmpty { newId() },
    type = runCatching { BType.valueOf(o.optString("t")) }.getOrDefault(BType.Text),
    text = o.optString("x"),
    checked = o.optBoolean("c"),
    indent = o.optInt("i"),
    ref = o.optString("r"),
    name = o.optString("n"),
    size = o.optLong("s"),
)

private fun Page.toJson() = JSONObject().apply {
    put("id", id); put("title", title); put("icon", icon); put("cover", cover)
    put("parent", parent ?: JSONObject.NULL)
    put("favorite", favorite); put("trashed", trashed)
    put("created", created); put("updated", updated)
    put("blocks", JSONArray().apply { blocks.forEach { put(it.toJson()) } })
}

private fun pageOf(o: JSONObject): Page {
    val arr = o.optJSONArray("blocks") ?: JSONArray()
    return Page(
        id = o.getString("id"),
        title = o.optString("title"),
        icon = o.optString("icon"),
        cover = o.optInt("cover"),
        parent = if (o.isNull("parent")) null else o.optString("parent"),
        favorite = o.optBoolean("favorite"),
        trashed = o.optBoolean("trashed"),
        created = o.optLong("created"),
        updated = o.optLong("updated"),
        blocks = (0 until arr.length()).map { blockOf(arr.getJSONObject(it)) }.ifEmpty { listOf(Block()) },
    )
}

fun encodePages(pages: List<Page>): String = JSONArray().apply { pages.forEach { put(it.toJson()) } }.toString()

fun decodePages(json: String): List<Page> {
    val arr = JSONArray(json)
    return (0 until arr.length()).mapNotNull { runCatching { pageOf(arr.getJSONObject(it)) }.getOrNull() }
}

// ---------- Archivio ----------

/**
 * Tutte le pagine in un solo file JSON, scritto in modo atomico poco dopo ogni modifica.
 * shortcut: un file unico riscritto per intero, ok fino a qualche migliaio di pagine; oltre conviene un file per pagina o SQLite.
 */
class Store(private val context: Context, private val scope: CoroutineScope) {
    val pages = mutableStateListOf<Page>()
    private val file = File(context.filesDir, "pages.json")
    val attachments = File(context.filesDir, "attachments").apply { mkdirs() }
    private var saveJob: Job? = null

    fun load() {
        val loaded = runCatching { if (file.exists()) decodePages(file.readText()) else null }.getOrNull()
            ?: runCatching { File(context.filesDir, "pages.json.bak").takeIf { it.exists() }?.let { decodePages(it.readText()) } }.getOrNull()
        pages.clear()
        pages.addAll(loaded ?: welcomePages())
        if (loaded == null) saveNow()
    }

    fun page(id: String?) = pages.firstOrNull { it.id == id }

    fun upsert(page: Page) {
        val i = pages.indexOfFirst { it.id == page.id }
        if (i >= 0) pages[i] = page else pages.add(page)
        scheduleSave()
    }

    fun update(id: String, touch: Boolean = true, change: (Page) -> Page) {
        val i = pages.indexOfFirst { it.id == id }
        if (i < 0) return
        val p = change(pages[i])
        pages[i] = if (touch) p.copy(updated = System.currentTimeMillis()) else p
        scheduleSave()
    }

    fun create(parent: String? = null, title: String = "", blocks: List<Block> = listOf(Block())): Page {
        val p = Page(parent = parent, title = title, cover = (0 until Covers.size).random(), blocks = blocks)
        pages.add(p)
        scheduleSave()
        return p
    }

    fun children(id: String?) = pages.filter { it.parent == id && !it.trashed }.sortedBy { it.created }

    /** La pagina e tutte le sue sottopagine. */
    private fun subtree(id: String): List<String> = listOf(id) + pages.filter { it.parent == id }.flatMap { subtree(it.id) }

    fun trash(id: String, value: Boolean = true) {
        val ids = subtree(id).toSet()
        for (i in pages.indices) if (pages[i].id in ids) pages[i] = pages[i].copy(trashed = value)
        // Ripristinata da sola mentre la madre è nel cestino: torna in cima.
        if (!value) page(id)?.parent?.let { pid -> if (page(pid)?.trashed != false) update(id, false) { it.copy(parent = null) } }
        scheduleSave()
    }

    fun deleteForever(id: String) {
        val ids = subtree(id).toSet()
        val gone = pages.filter { it.id in ids }
        pages.removeAll { it.id in ids }
        gone.flatMap { it.blocks }.filter { (it.type == BType.Image || it.type == BType.File) && it.ref.isNotEmpty() }
            .forEach { File(attachments, it.ref).delete() }
        // Le sottopagine collegate da altre pagine spariscono con la loro pagina.
        for (i in pages.indices) {
            val p = pages[i]
            if (p.blocks.any { it.type == BType.Page && it.ref in ids }) {
                pages[i] = p.copy(blocks = p.blocks.filterNot { it.type == BType.Page && it.ref in ids }.ifEmpty { listOf(Block()) })
            }
        }
        scheduleSave()
    }

    fun duplicate(id: String): Page? {
        val src = page(id) ?: return null
        val copy = src.copy(
            id = newId(), title = src.title + " (copia)", favorite = false,
            created = System.currentTimeMillis(), updated = System.currentTimeMillis(),
            blocks = src.blocks.filter { it.type != BType.Page }.map { b ->
                if ((b.type == BType.Image || b.type == BType.File) && b.ref.isNotEmpty()) {
                    val name = newId() + "." + b.ref.substringAfterLast('.', "bin")
                    runCatching { File(attachments, b.ref).copyTo(File(attachments, name)) }
                    b.copy(id = newId(), ref = name)
                } else b.copy(id = newId())
            }.ifEmpty { listOf(Block()) },
        )
        pages.add(copy)
        scheduleSave()
        return copy
    }

    /** Copia un file scelto dall'utente negli allegati dell'app: resta leggibile anche se l'originale sparisce. */
    suspend fun importFile(uri: Uri): Block? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            var name = "file"
            var size = 0L
            cr.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
                }
            }
            val ext = name.substringAfterLast('.', "").lowercase().take(8)
            val stored = newId() + if (ext.isNotEmpty()) ".$ext" else ""
            val out = File(attachments, stored)
            cr.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
            val mime = cr.getType(uri) ?: ""
            val isImage = mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp")
            Block(type = if (isImage) BType.Image else BType.File, ref = stored, name = name, size = out.length().takeIf { it > 0 } ?: size)
        }.getOrNull()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(350)
            write(encodePages(pages.toList()))
        }
    }

    /** Salvataggio immediato, all'uscita dall'app. */
    fun saveNow() {
        saveJob?.cancel()
        val json = encodePages(pages.toList())
        scope.launch { write(json) }
    }

    private suspend fun write(json: String) = withContext(Dispatchers.IO) {
        synchronized(this@Store) {
            val tmp = File(context.filesDir, "pages.json.tmp")
            tmp.writeText(json)
            if (file.exists()) file.copyTo(File(context.filesDir, "pages.json.bak"), overwrite = true)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }
}

/** Le pagine del primo avvio: mostrano cosa si può fare. */
private fun welcomePages(): List<Page> {
    val guide = Page(
        title = "Benvenuto in D Note", icon = "👋", cover = 0, favorite = true,
        blocks = listOf(
            Block(type = BType.Text, text = "D Note è il tuo quaderno: pagine, sottopagine e blocchi di ogni tipo."),
            Block(type = BType.H2, text = "Come si scrive"),
            Block(type = BType.Bullet, text = "Scrivi **/** in una riga vuota per scegliere un blocco"),
            Block(type = BType.Bullet, text = "Oppure usa le scorciatoie: **#** titolo, **-** elenco, **1.** numeri, **[]** da fare, **>** citazione"),
            Block(type = BType.Bullet, text = "Tocca la maniglia a sinistra del blocco in scrittura per cambiarlo o eliminarlo, trascinala per spostarlo"),
            Block(type = BType.Bullet, text = "Si può anche rientrare", indent = 1),
            Block(type = BType.H2, text = "Da fare"),
            Block(type = BType.Todo, text = "Creare la prima pagina", checked = true),
            Block(type = BType.Todo, text = "Aggiungere un'immagine dalla barra sopra la tastiera"),
            Block(type = BType.Todo, text = "Mettere questa pagina tra i preferiti ⭐"),
            Block(type = BType.Callout, text = "Il testo si formatta con **grassetto**, *corsivo*, ~~barrato~~ e `codice`."),
            Block(type = BType.Code, ref = "kotlin", text = "fun main() {\n    println(\"Ciao da D Note\")\n}"),
            Block(type = BType.Quote, text = "Le idee migliori arrivano quando hai dove scriverle."),
            Block(type = BType.Divider),
            Block(type = BType.Toggle, text = "Tocca la freccia per aprire"),
            Block(type = BType.Text, text = "Qui dentro c'è un segreto: tutto resta sul telefono, niente cloud.", indent = 1),
        ),
    )
    val ideas = Page(title = "Idee", icon = "💡", cover = 3, blocks = listOf(Block(type = BType.Bullet, text = "")))
    return listOf(guide, ideas)
}

// ---------- Esportazione ----------

fun toMarkdown(page: Page, store: Store): String = buildString {
    if (page.title.isNotBlank()) append("# ").append(page.icon.let { if (it.isNotEmpty()) "$it " else "" }).append(page.title).append("\n\n")
    var n = 0
    page.blocks.forEach { b ->
        val pad = "  ".repeat(b.indent)
        n = if (b.type == BType.Numbered) n + 1 else 0
        when (b.type) {
            BType.Text -> append(pad).append(b.text)
            BType.H1 -> append("# ").append(b.text)
            BType.H2 -> append("## ").append(b.text)
            BType.H3 -> append("### ").append(b.text)
            BType.Bullet, BType.Toggle -> append(pad).append("- ").append(b.text)
            BType.Numbered -> append(pad).append(n).append(". ").append(b.text)
            BType.Todo -> append(pad).append(if (b.checked) "- [x] " else "- [ ] ").append(b.text)
            BType.Quote -> append("> ").append(b.text.replace("\n", "\n> "))
            BType.Callout -> append("> 💡 ").append(b.text.replace("\n", "\n> "))
            BType.Code -> append("```").append(b.ref).append('\n').append(b.text).append("\n```")
            BType.Divider -> append("---")
            BType.Image -> append("![").append(b.text.ifBlank { b.name }).append("](").append(b.name.ifBlank { b.ref }).append(')')
            BType.File -> append("📎 ").append(b.name)
            BType.Page -> append("📄 ").append(store.page(b.ref)?.shownTitle ?: "")
        }
        append("\n\n")
    }
}.trimEnd() + "\n"

/** Sfondi delle copertine: coppie di colori del marchio. */
object Covers {
    val list = listOf(
        0xFF3FD8C2 to 0xFF4D8BFF,
        0xFF4D8BFF to 0xFFA070FF,
        0xFFA070FF to 0xFFFF6FB5,
        0xFFFFB347 to 0xFFFF6F6F,
        0xFF5BE08A to 0xFF3FD8C2,
        0xFFFF6FB5 to 0xFFFFB347,
        0xFF6F7BFF to 0xFF3FD8C2,
        0xFF2B2A40 to 0xFF4A4870,
    )
    val size get() = list.size
}
