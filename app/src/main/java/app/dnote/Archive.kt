package app.dnote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import java.io.File

@Composable private fun Title(name:String,back:()->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Indietro",back)
        Text(name,fontSize=20.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable fun Archive(pages:List<OldPage>,back:()->Unit,open:(OldPage)->Unit){
    Column(Modifier.fillMaxSize()){
        Title("Pagine precedenti",back)
        LazyColumn(contentPadding=PaddingValues(20.dp)){
            item{Text("Archivio in sola lettura di D Note 1.x",color=Muted)}
            items(pages){ page ->
                Column(Modifier.fillMaxWidth().clickable {open(page)}.padding(vertical=16.dp)){
                    Text((if(page.trashed)"Cestino · " else "")+page.title,fontWeight=FontWeight.Bold)
                    Text(page.text,maxLines=2,color=Muted)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable fun LegacyPage(page:OldPage,back:()->Unit,open:(File)->Unit){
    Column(Modifier.fillMaxSize()){
        Title("Archivio",back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)){
            SelectionContainer { Text(page.title+"\n\n"+page.text,fontSize=18.sp,lineHeight=26.sp) }
            page.files.forEach { (name,file) -> TextButton(onClick={open(file)}){Text("Apri · $name")} }
        }
    }
}

@Composable fun Preferences(oldCount:Int,old:()->Unit,guide:()->Unit,close:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text("D Note "+Updater.currentVersion(context))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("La dettatura in italiano funziona senza rete. L’audio resta in memoria durante l’ascolto e non viene salvato.")
            Text("Gli appunti si salvano automaticamente sul dispositivo. Condividili prima di disinstallare l’app.")
            Text("Modello italiano Vosk · Alpha Cephei\nCarattere Caveat · SIL Open Font License",color=Muted,fontSize=13.sp)
            TextButton(onClick={close();guide()}){Text("Rivedi la guida")}
            if(oldCount>0)TextButton(onClick={close();old()}){Text("Pagine precedenti ($oldCount)")}
            if(error.isNotBlank())Text(error,color=Brick)
            val state=update
            OutlinedButton(onClick={
                error=""
                scope.launch {
                    try {
                        when(state){
                            is UpdateState.Available -> {
                                update=UpdateState.Downloading(state.release,0f)
                                val file=Updater.download(context,state.release){ p -> update=UpdateState.Downloading(state.release,p) }
                                update=UpdateState.Ready(state.release,file)
                            }
                            is UpdateState.Ready -> if(Updater.canInstall(context))Updater.install(context,state.file)
                                else Updater.openInstallPermission(context)
                            else -> {
                                update=UpdateState.Checking
                                update=Updater.check(context)?.let {UpdateState.Available(it)} ?: UpdateState.UpToDate
                            }
                        }
                    }catch(_:Exception){error="Aggiornamento non disponibile. Riprova.";update=UpdateState.Idle}
                }
            },enabled=state !is UpdateState.Downloading && state!=UpdateState.Checking){
                Text(when(state){
                    UpdateState.Checking -> "Controllo…"
                    UpdateState.UpToDate -> "App aggiornata"
                    is UpdateState.Available -> "Scarica "+state.release.version
                    is UpdateState.Downloading -> "Download "+(state.progress*100).toInt()+"%"
                    is UpdateState.Ready -> "Installa aggiornamento"
                    else -> "Controlla aggiornamenti"
                })
            }
        }
    },confirmButton={TextButton(onClick=close){Text("Chiudi")}})
}
