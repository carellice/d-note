package app.dnote

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/** Stato dell'app: archivio, navigazione, pannelli aperti, aggiornamenti. */
class Hub(val context: Context, val scope: CoroutineScope) {
    val store = Store(context, scope)

    /** Pagine aperte, l'ultima è quella visibile. Vuota = Home. */
    val stack = mutableStateListOf<String>()
    val current: String? get() = stack.lastOrNull()

    var searchOpen by mutableStateOf(false)
    var trashOpen by mutableStateOf(false)
    var infoOpen by mutableStateOf(false)
    var pageMenu by mutableStateOf<String?>(null)
    var viewer by mutableStateOf<File?>(null)
    var toast by mutableStateOf<String?>(null)
    var update by mutableStateOf<UpdateState>(UpdateState.Idle)

    fun open(id: String, root: Boolean = false) {
        if (root) stack.clear() else stack.remove(id)
        stack.add(id)
        searchOpen = false
        trashOpen = false
    }

    fun home() = stack.clear()

    fun back(): Boolean = when {
        viewer != null -> { viewer = null; true }
        pageMenu != null -> { pageMenu = null; true }
        infoOpen -> { infoOpen = false; true }
        searchOpen -> { searchOpen = false; true }
        trashOpen -> { trashOpen = false; true }
        stack.isNotEmpty() -> { stack.removeAt(stack.lastIndex); true }
        else -> false
    }

    fun newPage(parent: String? = null): Page {
        val p = store.create(parent)
        open(p.id, root = parent == null)
        return p
    }

    fun trash(id: String) {
        store.trash(id)
        stack.removeAll { store.page(it)?.trashed != false }
        toast = "Spostata nel cestino"
    }

    fun say(message: String) { toast = message }

    fun attachment(name: String) = File(store.attachments, name)

    /** Apre un allegato con l'app adatta del telefono. */
    fun openFile(block: Block) {
        val file = attachment(block.ref)
        if (!file.exists()) return say("File non trovato")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val ext = block.name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        try {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    block.name,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: ActivityNotFoundException) {
            say("Nessuna app per aprire questo file")
        }
    }

    fun shareFile(file: File, name: String = file.name) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "*/*"
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                name,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun shareText(page: Page) {
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, page.shownTitle)
                    .putExtra(Intent.EXTRA_TEXT, toMarkdown(page, store)),
                page.shownTitle,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Testo o immagine condivisi da un'altra app: diventano una pagina nuova. */
    fun receive(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        @Suppress("DEPRECATION")
        val stream = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        scope.launch {
            val blocks = buildList {
                text?.split('\n')?.forEach { add(Block(text = it)) }
                stream?.let { store.importFile(it) }?.let { add(it) }
            }.ifEmpty { return@launch }
            val p = store.create(title = subject.ifBlank { if (stream != null && text == null) "Immagine condivisa" else "Nota condivisa" }, blocks = blocks)
            open(p.id, root = true)
            say("Nuova pagina creata")
        }
    }

    fun checkUpdate(silent: Boolean) {
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return
        update = UpdateState.Checking
        scope.launch {
            update = runCatching { Updater.check(context) }.getOrNull()?.let { UpdateState.Available(it) }
                ?: if (silent) UpdateState.Idle else UpdateState.UpToDate
        }
    }

    fun downloadUpdate() {
        val release = (update as? UpdateState.Available)?.release ?: return
        if (!Updater.canInstall(context)) {
            Updater.openInstallPermission(context)
            return
        }
        update = UpdateState.Downloading(release, 0f)
        scope.launch {
            update = try {
                val file = Updater.download(context, release) { p -> update = UpdateState.Downloading(release, p) }
                UpdateState.Ready(release, file)
            } catch (e: Exception) {
                toast = "Download non riuscito"
                UpdateState.Available(release)
            }
            (update as? UpdateState.Ready)?.let { Updater.install(context, it.file) }
        }
    }
}

/** Immagini degli allegati, ridotte e girate secondo l'EXIF, in una piccola cache. */
object Images {
    private val cache = LruCache<String, ImageBitmap>(30)

    fun load(file: File, max: Int = 1600): ImageBitmap? {
        val key = "${file.name}@$max"
        cache.get(key)?.let { return it }
        val bmp = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= max) sample *= 2
            val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            val rotation = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotation == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation) }, true)
        }.getOrNull()?.asImageBitmap() ?: return null
        cache.put(key, bmp)
        return bmp
    }
}
