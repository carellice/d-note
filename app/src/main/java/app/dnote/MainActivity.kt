package app.dnote

import android.Manifest
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.Executors

private val disk=Executors.newSingleThreadExecutor()

private sealed interface Screen {
    /** Resta uguale mentre si scrive: la nota cambia a ogni lettera ma la pagina è la stessa. */
    val key:Any get()=this
    data class Edit(val note:Note):Screen { override val key get()=note.id }
    data class Legacy(val page:OldPage):Screen
    data object Archive:Screen
    data object Settings:Screen
    data object Connection:Screen
    data object Loading:Screen
    data object Guide:Screen
    data object Home:Screen
}

/** Il dettaglio sale dal basso, le altre pagine scorrono di lato. */
private fun turn(from:Screen,to:Screen):ContentTransform {
    fun depth(s:Screen)=when(s){
        is Screen.Edit,is Screen.Legacy -> 3
        Screen.Archive,Screen.Connection -> 2
        Screen.Settings -> 1
        else -> 0
    }
    val forward=depth(to)>=depth(from)
    val enter=if(maxOf(depth(from),depth(to))==3)slideInVertically(tween(520,easing=Motion.Reveal)){if(forward)it*7/100 else -it*3/100}
        else slideInHorizontally(tween(460,easing=Motion.Reveal)){(if(forward)it else -it)*8/100}
    return ContentTransform(enter+fadeIn(tween(300)),fadeOut(tween(140)),sizeTransform=null)
}

/** Avviso breve in basso, al posto del Toast di sistema. */
@Composable private fun Message(text:String?,modifier:Modifier,done:()->Unit){
    var last by remember { mutableStateOf("") }
    LaunchedEffect(text){ if(text!=null){last=text;delay(3500);done()} }
    AnimatedVisibility(text!=null,modifier,enter=slideInVertically(spring(.6f,380f)){it}+fadeIn(),exit=fadeOut()+slideOutVertically{it}){
        val shape=RoundedCornerShape(18.dp)
        Text(text ?: last,Modifier.padding(20.dp).clip(shape).background(DF.SurfaceHigher).border(1.dp,DF.LineStrong,shape)
            .semantics { liveRegion=LiveRegionMode.Polite }.padding(horizontal=18.dp,vertical=14.dp),
            style=MaterialTheme.typography.bodyMedium,color=DF.Text)
    }
}

class MainActivity:ComponentActivity(){
    private lateinit var db:Notebook
    private lateinit var server:Server
    private var notes by mutableStateOf(listOf<Note>())
    private var archive by mutableStateOf(listOf<OldPage>())
    private var draft by mutableStateOf<Note?>(null)
    private var previous by mutableStateOf<OldPage?>(null)
    private var showArchive by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var showServer by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)
    private var ready by mutableStateOf(false)
    private var problem by mutableStateOf("")
    private var session by mutableStateOf<Dictation?>(null)
    private var status by mutableStateOf("")
    private var level by mutableFloatStateOf(0f)
    private var pending:Job?=null
    private var sending:Job?=null
    private var touched=false // the draft has changes not saved yet
    private var saves=0
    private var leaving=false
    private var micDenied=false
    private var returnToEditor:String?=null
    private val requestMic=registerForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
        micDenied=!granted
        if(granted && draft?.ink==false)listen()
        else if(!granted)status="Consenti il microfono per dettare. Puoi anche correggere il testo a mano."
    }

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT).let { enableEdgeToEdge(it,it) }
        db=Notebook(applicationContext)
        server=Server(applicationContext,db,disk.asCoroutineDispatcher())
        returnToEditor=savedInstanceState?.getString("open")
        disk.execute {
            runCatching { db.load() }.onSuccess { saved ->
                val old=runCatching { oldPages(applicationContext) }
                runOnUiThread {
                    notes=saved
                    archive=old.getOrDefault(emptyList())
                    if(old.isFailure)problem="Impossibile leggere l’archivio precedente. I file sono ancora sul dispositivo."
                    ready=true
                    saved.find { it.id==returnToEditor }?.let { edit(it) }
                }
            }.onFailure { runOnUiThread { problem="Impossibile aprire il quaderno. Verifica lo spazio libero e riapri D Note." } }
        }
        // While the app is visible the notes written elsewhere arrive by themselves.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED){ while(true){ refresh(); delay(30_000) } } }
        // Prepare the model without opening the microphone.
        val app=applicationContext
        Italian.worker.execute { runCatching { Italian.model(app) } }
        val prefs=getSharedPreferences("introduction",MODE_PRIVATE)
        setContent {
            var guide by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(!prefs.getBoolean("seen",false))
            }
            val note=draft; val page=previous
            val screen=when{
                note!=null -> Screen.Edit(note)
                page!=null -> Screen.Legacy(page)
                showArchive -> Screen.Archive
                showServer -> Screen.Connection
                showSettings -> Screen.Settings
                !ready -> Screen.Loading
                guide -> Screen.Guide
                else -> Screen.Home
            }
            DNoteTheme {
                Surface(color=DF.Bg, modifier=Modifier.fillMaxSize()){
                    // Durante il disegno il fondo resta fermo: niente fotogrammi in più sotto il dito.
                    if(note?.ink!=true)Aurora()
                    Box(Modifier.safeDrawingPadding().imePadding()){
                        BackHandler(note!=null || page!=null || showArchive || showServer || showSettings){ back() }
                        AnimatedContent(screen,transitionSpec={turn(initialState,targetState)},
                            contentKey={it.key},label="Pagina"){ shown ->
                            when(shown){
                                is Screen.Edit -> Editor(shown.note,session!=null,status,level,
                                    if(server.config==null)"dal dispositivo" else "dal dispositivo e dal tuo server",::change,::back,::speak,::share,::delete)
                                is Screen.Legacy -> LegacyPage(shown.page,::back,::openFile)
                                Screen.Archive -> Archive(archive,::back){ previous=it }
                                Screen.Settings -> Preferences(archive.size,{showArchive=true},server,{showServer=true},
                                    {showSettings=false;guide=true},::back)
                                Screen.Connection -> ServerScreen(server,lifecycleScope,::refresh,::back)
                                Screen.Loading -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                                    if(problem.isBlank()) CircularProgressIndicator()
                                    else Text(problem,Modifier.padding(24.dp),color=DF.Text,style=MaterialTheme.typography.bodyLarge)
                                }
                                Screen.Guide -> Introduction {
                                    prefs.edit().putBoolean("seen",true).apply()
                                    guide=false
                                }
                                Screen.Home -> Home(notes,archive.size,problem.ifBlank { if(server.expired)"Il tuo server chiede di nuovo la password: Impostazioni → Il tuo server." else "" },open={edit(it)},
                                    dictate={edit(Note());speak()}, draw={edit(Note(sheets=listOf(emptyList())))},
                                    old={showArchive=true},settings={showSettings=true})
                            }
                        }
                        Message(message,Modifier.align(Alignment.BottomCenter)){message=null}
                    }
                }
            }
        }
    }

    private fun edit(note:Note){
        leaving=false; touched=false; status=""; level=0f
        draft=note
        if(note.ink) requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun change(note:Note){
        // La pagina che sta uscendo riceve ancora tocchi: non deve riaprire la nota appena chiusa.
        if(draft?.id!=note.id)return
        draft=note.copy(modified=System.currentTimeMillis())
        touched=true
        pending?.cancel()
        if(note.ink)flush() else pending=lifecycleScope.launch { delay(300); flush() }
    }

    private fun flush(){
        val item=draft?.takeIf { touched } ?: return
        touched=false
        saves++
        notes=(notes.filterNot { it.id==item.id }+listOfNotNull(item.takeUnless { it.blank })).sortedByDescending { it.modified }
        val track=server.config!=null
        disk.execute {
            try { db.save(item,track) }
            catch(_:Exception){runOnUiThread {
                if(draft?.id==item.id)touched=true
                problem="Salvataggio non riuscito. Controlla lo spazio libero."
                toast(problem)
            }}
        }
        if(track){
            sending?.cancel()
            sending=lifecycleScope.launch { delay(1000); lifecycleScope.launch { refresh() } }
        }
    }

    private suspend fun refresh(){ if(server.sync())reload() }

    private fun reload(){
        val at=saves
        disk.execute {
            val saved=runCatching { db.load() }.getOrNull() ?: return@execute
            // Saved again meanwhile: this list is already old.
            runOnUiThread { if(at==saves)notes=saved else reload() }
        }
    }

    private fun back(){
        if(previous!=null){previous=null;return}
        if(showArchive){showArchive=false;return}
        if(showServer){showServer=false;return}
        if(showSettings){showSettings=false;return}
        if(session!=null){ leaving=true; finishSpeech(); return }
        val item=draft ?: return
        pending?.cancel()
        flush()
        draft=null
        if(item.ink)requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    private fun delete(){
        draft?.let { change(it.copy(text="",sheets=if(it.ink)listOf(emptyList()) else emptyList())) }
        back()
    }

    private fun speak(){
        if(session!=null){ finishSpeech();return }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)listen()
        else if(micDenied && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)){
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }else requestMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun finishSpeech(){
        status="Completo la nota…"
        session?.stop()
    }

    private fun listen(){
        val start=draft ?: return
        if(session!=null || start.ink)return
        val before=start.text.trimEnd()
        val recording=Dictation(this)
        session=recording; status="Preparo la dettatura…"
        fun append(words:String){
            if(words.isNotBlank()){
                val joined=if(before.isBlank())words else before+"\n"+words
                if(joined!=draft?.text)change(start.copy(text=joined))
            }
        }
        recording.start({ words, amplitude ->
            if(!isDestroyed && session===recording){
                level=amplitude
                if(!leaving)status="In ascolto"
                append(words)
            }
        },{ words,error ->
            if(!isDestroyed && session===recording){
                session=null; level=0f
                append(words)
                status=error ?: if(words.isBlank())"Non ho sentito parole. Tocca il microfono per riprovare." else ""
                flush()
                if(leaving)back()
            }
        })
    }

    private fun share(){
        val item=draft ?: return
        if(item.blank)return
        if(item.ink)shareDrawing(this,item)
        else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT,item.text),"Condividi nota"))
    }

    private fun openFile(file:File){
        val uri=FileProvider.getUriForFile(this,"$packageName.files",file)
        try {startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri)?:"*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}
        catch(_:ActivityNotFoundException){toast("Nessuna app per questo allegato")}
    }

    fun toast(text:String){message=text}
    override fun onSaveInstanceState(outState:Bundle){
        outState.putString("open",draft?.id); super.onSaveInstanceState(outState)
    }
    override fun onPause(){
        session?.let { finishSpeech() }
        flush()
        super.onPause()
    }
    override fun onDestroy(){
        session?.stop()
        disk.execute { db.close() }
        super.onDestroy()
    }
}
