package app.dnote

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.io.*
import java.util.UUID

data class Stroke(val color: Int, val points: FloatArray)
typealias Sheet = List<Stroke>

data class Note(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val sheets: List<Sheet> = emptyList(),
    val modified: Long = System.currentTimeMillis()
) {
    val ink get() = sheets.isNotEmpty()
    val blank get() = text.isBlank() && sheets.all { it.isEmpty() }
}

internal fun pack(sheets: List<Sheet>): ByteArray {
    val buffer = ByteArrayOutputStream()
    DataOutputStream(buffer).use { out ->
        out.writeInt(sheets.size)
        sheets.forEach { sheet ->
            out.writeInt(sheet.size)
            sheet.forEach { stroke ->
                out.writeInt(stroke.color)
                out.writeInt(stroke.points.size)
                stroke.points.forEach { out.writeShort((it.coerceIn(0f,1f)*65535).toInt()) }
            }
        }
    }
    return buffer.toByteArray()
}

internal fun unpack(bytes: ByteArray) = DataInputStream(bytes.inputStream()).use { input ->
    List(input.readInt()) {
        List(input.readInt()) {
            val color = input.readInt()
            val n = input.readInt()
            require(n >= 2 && n % 2 == 0 && n <= input.available()/2)
            Stroke(color, FloatArray(n) { input.readUnsignedShort()/65535f })
        }
    }
}

/** Each operation runs on the same IO queue. The original pages.json remains untouched. */
class Notebook(context: Context, name:String?="notebook.db") : SQLiteOpenHelper(context, name, null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(id TEXT PRIMARY KEY, body TEXT, modified INTEGER)")
        db.execSQL("CREATE TABLE sheets(note TEXT, pos INTEGER, part INTEGER, data BLOB, PRIMARY KEY(note,pos,part))")
        onUpgrade(db,1,2)
    }
    /** Version 2: the notes changed here that the home server does not have yet (Server.kt). */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = db.execSQL("CREATE TABLE pending(id TEXT PRIMARY KEY)")

    /** Every note, or only the one with this [only] id. */
    fun load(only:String?=null): List<Note> = readableDatabase.rawQuery("SELECT id,body,modified FROM notes"+
        (if(only==null)"" else " WHERE id=?")+" ORDER BY modified DESC",only?.let { arrayOf(it) }).use { rows ->
        buildList {
            while(rows.moveToNext()) {
                val id=rows.getString(0)
                val pages=readableDatabase.rawQuery("SELECT pos,data FROM sheets WHERE note=? ORDER BY pos,part",arrayOf(id)).use { cursor ->
                    buildList<Sheet> {
                        val bytes=ByteArrayOutputStream()
                        while(cursor.moveToNext()){
                            if(cursor.getInt(0)!=size){
                                addAll(unpack(bytes.toByteArray()))
                                bytes.reset()
                            }
                            bytes.write(cursor.getBlob(1))
                        }
                        if(bytes.size()>0)addAll(unpack(bytes.toByteArray()))
                    }
                }
                add(Note(id,rows.getString(1),pages,rows.getLong(2)))
            }
        }
    }

    /** [track]: the server has to know too. */
    fun save(note: Note, track:Boolean=false) = transaction {
        write(note)
        if(track)execSQL("INSERT OR IGNORE INTO pending VALUES(?)",arrayOf(note.id))
    }

    fun pending():List<String> = readableDatabase.rawQuery("SELECT id FROM pending",null).use { rows ->
        buildList { while(rows.moveToNext())add(rows.getString(0)) }
    }
    fun forgetPending() { writableDatabase.delete("pending",null,null) }

    /** The server has [note]: it waits no longer, unless it changed again meanwhile. */
    fun sent(note:Note) = transaction {
        val now=dates()[note.id]
        if(now==null && note.blank || now==note.modified)delete("pending","id=?",arrayOf(note.id))
    }

    /**
     * What the server says; what still waits here wins. With [reset] it is not what changed but all it has: the first
     * connection, or a server started again from another database. Then the two sides are joined, the latest version of
     * a note stays and what the server lacks waits to be sent: a server without data never empties the phone.
     * True if something changed here.
     */
    fun receive(notes:List<Note>, reset:Boolean):Boolean = transaction {
        val waiting=pending().toSet()
        val here=if(reset)dates()-waiting else emptyMap()
        val there=notes.associate { it.id to it.modified }
        val news=notes.filter { it.id !in waiting && it.modified>(here[it.id] ?: -1) }
        news.forEach { write(it) }
        here.forEach { (id,modified) -> if(modified>(there[id] ?: -1))execSQL("INSERT INTO pending VALUES(?)",arrayOf(id)) }
        news.isNotEmpty()
    }

    private fun dates():Map<String,Long> = readableDatabase.rawQuery("SELECT id,modified FROM notes",null).use { rows ->
        buildMap { while(rows.moveToNext())put(rows.getString(0),rows.getLong(1)) }
    }

    private fun <T> transaction(work:SQLiteDatabase.()->T):T {
        val db=writableDatabase
        db.beginTransaction()
        try { return db.work().also { db.setTransactionSuccessful() } }
        finally { db.endTransaction() }
    }

    /** A blank note is a deleted one. */
    private fun SQLiteDatabase.write(note: Note) {
        delete("sheets","note=?",arrayOf(note.id))
        delete("notes","id=?",arrayOf(note.id))
        if(note.blank)return
        insertOrThrow("notes",null,ContentValues().apply {
            put("id",note.id); put("modified",note.modified); put("body",note.text)
        })
        note.sheets.forEachIndexed { index, sheet ->
            // Keep even very long sketches below the Android CursorWindow row limit.
            val bytes=pack(listOf(sheet))
            val chunk=256*1024
            for(offset in bytes.indices step chunk){
                insertOrThrow("sheets",null,ContentValues().apply {
                    put("note",note.id); put("pos",index); put("part",offset/chunk)
                    put("data",bytes.copyOfRange(offset,minOf(bytes.size,offset+chunk)))
                })
            }
        }
    }
}

data class OldPage(val title:String, val text:String, val files:List<Pair<String,File>>, val trashed:Boolean)

fun oldPages(context:Context):List<OldPage> {
    val files=File(context.filesDir,"attachments")
    val sources=listOf("pages.json","pages.json.bak").map { File(context.filesDir,it) }.filter { it.exists() }
    for(source in sources) {
        runCatching {
            val arr=JSONArray(source.readText())
            return List(arr.length()) { i ->
                val page=arr.getJSONObject(i)
                val blocks=page.optJSONArray("blocks") ?: JSONArray()
                val attachments=mutableListOf<Pair<String,File>>()
                val text=buildString {
                    for(j in 0 until blocks.length()){
                        val b=blocks.getJSONObject(j)
                        when(b.optString("t")){
                            "Image","File" -> {
                                val f=File(files,b.optString("r"))
                                if(f.canonicalFile.parentFile==files.canonicalFile && f.isFile)
                                    attachments.add(b.optString("n").ifBlank { f.name } to f)
                            }
                            "Todo" -> append(if(b.optBoolean("c")) "☑ " else "☐ ")
                            "Bullet" -> append("• ")
                            "Divider" -> append("────────")
                        }
                        appendLine(b.optString("x"))
                    }
                }
                OldPage(page.optString("title").ifBlank { "Senza titolo" },text.trim(),attachments,page.optBoolean("trashed"))
            }.sortedBy { it.trashed }
        }
    }
    if(sources.isNotEmpty()) error("Archivio precedente non leggibile")
    return emptyList()
}
