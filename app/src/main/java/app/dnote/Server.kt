package app.dnote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import org.json.JSONObject
import java.io.IOException
import java.net.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

/** L'account aperto sul server di casa (la PWA su CasaOS, cartella PWA). */
data class ServerConfig(val url:String,val username:String,val token:String)

/** [status] 0: il server non risponde, si riprova più tardi. */
class ServerException(message:String,val status:Int=0):Exception(message)

class Changes(val revision:String,val reset:Boolean,val notes:List<Note>)

/** Cifra la sessione con una chiave che non esce dall'Android Keystore. */
private object Secret {
    private const val ALIAS="dnote_server"

    private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    fun close(plain:String):String {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key()) }
        val data=cipher.doFinal(plain.toByteArray())
        return listOf(cipher.iv,data).joinToString(":"){Base64.encodeToString(it,Base64.NO_WRAP)}
    }

    /** Null se non si legge più, per esempio dopo il ripristino di un backup su un altro telefono. */
    fun open(value:String):String?=runCatching {
        val (iv,data)=value.split(":").map { Base64.decode(it,Base64.NO_WRAP) }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv)) }
        String(cipher.doFinal(data))
    }.getOrNull()
}

/**
 * Gli appunti anche sul server di casa, con lo stesso account della PWA. Il telefono tiene sempre la copia
 * completa: qui si manda quello che è cambiato (Notebook.pending) e si prende quello che è cambiato altrove.
 * Vale l'ultima modifica che arriva al server. Si usa dal thread principale; [queue] è la coda del quaderno.
 */
class Server(context:Context,private val db:Notebook,private val queue:CoroutineDispatcher){
    private val prefs=context.getSharedPreferences("server",Context.MODE_PRIVATE)
    private val lock=Mutex()

    /** Null: gli appunti stanno solo sul telefono. */
    var config by mutableStateOf(saved())
        private set
    var waiting by mutableIntStateOf(0)
        private set
    var updated by mutableLongStateOf(0L)
        private set
    var error by mutableStateOf("")
        private set
    /** Il server chiede di nuovo la password. */
    var expired by mutableStateOf(false)
        private set
    val lastUrl get()=prefs.getString("url","").orEmpty()
    val lastUsername get()=prefs.getString("username","").orEmpty()

    private fun saved():ServerConfig? {
        val token=prefs.getString("token",null)?.let(Secret::open) ?: return null
        return ServerConfig(lastUrl,lastUsername,token)
    }

    /** Apre la sessione. Poi sync() unisce gli appunti dei due lati o, se era solo scaduta, riprende da dov'era. */
    suspend fun connect(address:String,username:String,password:String,invite:String?)=lock.withLock {
        val url=normalize(address)
        val body=JSONObject().put("username",username.trim()).put("password",password).put("invite",invite.orEmpty().trim())
        var token=""
        val answer=request(url,if(invite==null)"/api/login" else "/api/register","",body){ connection ->
            token=connection.headerFields.filterKeys { it.equals("Set-Cookie",true) }.values.flatten()
                .firstNotNullOfOrNull { Regex("$SESSION=([^;]+)").find(it)?.groupValues?.get(1) }.orEmpty()
        }
        val name=runCatching { JSONObject(answer).getString("username") }.getOrDefault("")
        if(token.isEmpty()||name.isEmpty())throw ServerException("A questo indirizzo non risponde D Note.")
        prefs.edit().putString("url",url).putString("username",name).putString("token",Secret.close(token)).apply()
        config=ServerConfig(url,name,token); error=""; expired=false
    }

    /** Gli appunti restano qui e sul server; da adesso vanno ognuno per conto suo. */
    suspend fun disconnect(){
        val account=config ?: return
        config=null; error=""; expired=false; waiting=0; updated=0
        prefs.edit().remove("token").remove("revision").apply()
        lock.withLock { withContext(queue){db.forgetPending()} }
        runCatching { request(account.url,"/api/logout",account.token,JSONObject()) }
    }

    /** True se gli appunti sul telefono possono essere cambiati. */
    suspend fun sync():Boolean=lock.withLock {
        val account=config ?: return false
        try {
            var refused=send(account)
            val news=fetch(account,prefs.getString("revision","").orEmpty())
            if(config!=account)return false
            val changed=withContext(queue){db.receive(news.notes,news.reset)}
            prefs.edit().putString("revision",news.revision).apply()
            if(news.reset)refused=send(account)
            error=refused; expired=false; updated=System.currentTimeMillis()
            changed
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if(config==account){
                expired=(e as? ServerException)?.status==401
                error=if(expired)"Sessione scaduta: entra di nuovo." else (e as? ServerException)?.message ?: "Sincronizzazione non riuscita."
            }
            false
        }finally{
            if(config==account)waiting=withContext(NonCancellable+queue){runCatching { db.pending().size }.getOrDefault(0)}
        }
    }

    /** Manda gli appunti in attesa. Quello che il server rifiuta resta qui e non ferma gli altri: torna cosa dire. */
    private suspend fun send(account:ServerConfig):String {
        var refused=""
        for(id in withContext(queue){db.pending()}){
            // Se non c'è più è stato eliminato: per il server è una nota vuota.
            val note=withContext(queue){db.load(id).firstOrNull()} ?: Note(id)
            try {
                request(account.url,"/api/notes",account.token,row(note))
                withContext(queue){db.sent(note)}
            }catch(e:ServerException){
                if(e.status!=400&&e.status!=413)throw e
                refused="Il server non accetta un appunto: ${e.message}. Resta sul telefono."
            }
        }
        return refused
    }

    private fun row(note:Note)=JSONObject().put("id",note.id).put("body",note.text).put("modified",note.modified)
        .put("sheets",if(note.ink)Base64.encodeToString(pack(note.sheets),Base64.NO_WRAP) else "")

    private suspend fun fetch(account:ServerConfig,since:String):Changes {
        val answer=request(account.url,"/api/state?since=$since",account.token)
        return withContext(Dispatchers.Default){ try {
            val state=JSONObject(answer)
            val rows=state.getJSONArray("notes")
            Changes(state.getString("revision"),state.getBoolean("reset"),List(rows.length()){ i ->
                val r=rows.getJSONObject(i)
                val sheets=r.getString("sheets")
                Note(r.getString("id"),r.getString("body"),
                    if(sheets.isEmpty())emptyList() else unpack(Base64.decode(sheets,Base64.DEFAULT)),r.getLong("modified"))
            })
        }catch(_:Exception){throw ServerException("Risposta del server non valida.")} }
    }

    private suspend fun request(base:String,path:String,token:String,body:JSONObject?=null,
                                read:(HttpURLConnection)->Unit={}):String=withContext(Dispatchers.IO){
        val connection=try { URL(base+path).openConnection() as HttpURLConnection }
            catch(_:Exception){throw ServerException("Indirizzo non valido.")}
        try {
            connection.connectTimeout=10_000
            connection.readTimeout=60_000
            connection.instanceFollowRedirects=false
            if(token.isNotEmpty())connection.setRequestProperty("Cookie","$SESSION=$token")
            if(body!=null){
                connection.doOutput=true
                connection.setRequestProperty("Content-Type","application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code=connection.responseCode
            if(code !in 200..299)throw refusal(connection,code)
            read(connection)
            connection.inputStream.bufferedReader().use { it.readText() }
        }catch(_:javax.net.ssl.SSLException){
            throw ServerException("Certificato HTTPS non valido. Con l’HTTPS in casa installa prima il certificato sul telefono.")
        }catch(_:IOException){
            throw ServerException("Server non raggiungibile. Controlla la connessione, e Tailscale se lo usi.")
        }finally{connection.disconnect()}
    }

    private fun refusal(connection:HttpURLConnection,code:Int):ServerException {
        val said=runCatching { JSONObject(connection.errorStream.bufferedReader().use { it.readText() }).getString("error") }.getOrNull()
        return when(code){
            in 300..399 -> ServerException("L’indirizzo porta altrove: controlla http o https, e la porta.",code)
            in 502..504 -> ServerException("Server non raggiungibile: il proxy risponde, D Note no.")
            else -> ServerException(said ?: "Errore del server ($code).",code)
        }
    }

    companion object {
        private const val SESSION="dnote_session"

        /** "casaos.local:8099/" diventa "https://casaos.local:8099". */
        fun normalize(input:String):String {
            val address=input.trim().trimEnd('/')
            return if(Regex("^https?://",RegexOption.IGNORE_CASE).containsMatchIn(address))address else "https://$address"
        }
    }
}
