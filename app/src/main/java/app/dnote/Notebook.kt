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
class Notebook(context: Context, name:String?="notebook.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(id TEXT PRIMARY KEY, body TEXT, modified INTEGER)")
        db.execSQL("CREATE TABLE sheets(note TEXT, pos INTEGER, part INTEGER, data BLOB, PRIMARY KEY(note,pos,part))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun load(): List<Note> = readableDatabase.rawQuery("SELECT id,body,modified FROM notes ORDER BY modified DESC",null).use { rows ->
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

    fun save(note: Note) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            db.delete("sheets","note=?",arrayOf(note.id))
            db.delete("notes","id=?",arrayOf(note.id))
            if(!note.blank){
                db.insertOrThrow("notes",null,ContentValues().apply {
                    put("id",note.id); put("modified",note.modified); put("body",note.text)
                })
                note.sheets.forEachIndexed { index, sheet ->
                    // Keep even very long sketches below the Android CursorWindow row limit.
                    val bytes=pack(listOf(sheet))
                    val chunk=256*1024
                    for(offset in bytes.indices step chunk){
                        db.insertOrThrow("sheets",null,ContentValues().apply {
                            put("note",note.id); put("pos",index); put("part",offset/chunk)
                            put("data",bytes.copyOfRange(offset,minOf(bytes.size,offset+chunk)))
                        })
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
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
