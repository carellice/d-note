package app.dnote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import java.io.File

/** Pagina con intestazione e colonna centrata sugli schermi larghi. */
@Composable fun Page(name:String,back:()->Unit,content:@Composable ColumnScope.()->Unit){
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=680.dp).fillMaxSize()){
            PageHeader(name,back)
            content()
        }
    }
}

@Composable fun Archive(pages:List<OldPage>,back:()->Unit,open:(OldPage)->Unit)=Page("Pagine precedenti",back){
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Text("Archivio in sola lettura di D Note 1.x",style=MaterialTheme.typography.bodyMedium,color=DF.Muted)}
        items(pages){ page ->
            Column(Modifier.fillMaxWidth().press(.97f){open(page)}.card(20.dp).padding(18.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(page.title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,color=DF.Text)
                    if(page.trashed)Pill("Cestino",color=DF.Error)
                }
                if(page.text.isNotBlank())Text(page.text,Modifier.padding(top=6.dp),maxLines=2,overflow=TextOverflow.Ellipsis,
                    style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
            }
        }
    }
}

@Composable fun LegacyPage(page:OldPage,back:()->Unit,open:(File)->Unit)=Page("Archivio",back){
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        SelectionContainer {
            Column(Modifier.fillMaxWidth().card().padding(20.dp)){
                Text(page.title,style=MaterialTheme.typography.displaySmall,color=DF.Text)
                if(page.text.isNotBlank())Text(page.text,Modifier.padding(top=14.dp),
                    style=MaterialTheme.typography.bodyLarge,color=DF.Text)
            }
        }
        page.files.forEach { (name,file) ->
            GoldButton("Apri · $name",Modifier.fillMaxWidth(),Icons.Rounded.AttachFile,filled=false){open(file)}
        }
    }
}

@Composable private fun Option(icon:ImageVector,title:String,body:String,action:(()->Unit)?=null){
    Row(Modifier.fillMaxWidth().then(if(action!=null)Modifier.press(.97f,action=action) else Modifier).card(20.dp).padding(16.dp),
        verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(DF.SurfaceHigher)
            .border(1.dp,DF.Line,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
            Icon(icon,null,Modifier.size(22.dp),tint=DF.Primary)
        }
        Column(Modifier.weight(1f).padding(horizontal=14.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium,color=DF.Text)
            Text(body,Modifier.padding(top=2.dp),style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
        }
        if(action!=null)Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,null,tint=DF.Primary)
    }
}

@Composable fun Preferences(oldCount:Int,old:()->Unit,server:Server,connect:()->Unit,guide:()->Unit,back:()->Unit)=Page("Impostazioni",back){
    val context=LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Updates(Modifier.reveal(0))
        Box(Modifier.reveal(1)){Option(Icons.Rounded.AutoStories,"Rivedi la guida","Dettare, scrivere e ritrovare gli appunti",guide)}
        if(oldCount>0)Box(Modifier.reveal(2)){
            Option(Icons.Rounded.Inventory2,"Pagine precedenti ($oldCount)","Archivio in sola lettura di D Note 1.x",old)
        }
        Box(Modifier.reveal(3)){Option(Icons.Rounded.MicNone,"Dettatura senza rete",
            "L’audio resta in memoria durante l’ascolto e non viene salvato.")}
        val account=server.config
        Box(Modifier.reveal(4)){Option(Icons.Rounded.PhoneAndroid,"Appunti sul dispositivo",
            if(account==null)"Si salvano automaticamente. Condividili prima di disinstallare l’app."
            else "Si salvano automaticamente, qui e sul tuo server.")}
        Box(Modifier.reveal(5)){Option(if(account==null||server.error.isNotBlank())Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
            "Il tuo server",when{
                account==null -> "Spento: gli appunti stanno solo sul telefono"
                server.error.isNotBlank() -> server.error
                else -> "${account.username} su ${account.url.substringAfter("://")}"
            },connect)}
        Text("D Note ${Updater.currentVersion(context)}\nModello italiano Vosk · Alpha Cephei\nCaratteri Bricolage Grotesque, Inter e Caveat · SIL Open Font License",
            Modifier.reveal(6).padding(top=6.dp),style=MaterialTheme.typography.bodySmall,color=DF.Muted)
    }
}

@Composable private fun Updates(modifier:Modifier){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var error by remember { mutableStateOf("") }
    val state=update
    Column(modifier.fillMaxWidth().card().padding(18.dp)){
        Text("Versione ${Updater.currentVersion(context)}",style=MaterialTheme.typography.headlineSmall,color=DF.Text)
        Text(when(state){
            UpdateState.Checking -> "Controllo su GitHub…"
            UpdateState.UpToDate -> "Hai già l’ultima versione."
            is UpdateState.Available -> "È disponibile la versione ${state.release.version}."
            is UpdateState.Downloading -> "Download "+(state.progress*100).toInt()+"%"
            is UpdateState.Ready -> "La versione ${state.release.version} è pronta."
            else -> "Le nuove versioni arrivano da GitHub."
        },Modifier.padding(top=4.dp),style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
        if(error.isNotBlank())Text(error,Modifier.padding(top=6.dp),style=MaterialTheme.typography.bodyMedium,color=DF.Error)
        if(state is UpdateState.Downloading)LinearProgressIndicator({state.progress},
            Modifier.padding(top=14.dp).fillMaxWidth().height(4.dp),DF.Primary,DF.SurfaceHigher,gapSize=0.dp,drawStopIndicator={})
        Spacer(Modifier.height(16.dp))
        GoldButton(when(state){
            UpdateState.Checking -> "Controllo…"
            UpdateState.UpToDate -> "App aggiornata"
            is UpdateState.Available -> "Scarica "+state.release.version
            is UpdateState.Downloading -> "Download in corso"
            is UpdateState.Ready -> "Installa aggiornamento"
            else -> "Controlla aggiornamenti"
        },Modifier.fillMaxWidth(),when(state){
            UpdateState.UpToDate -> Icons.Rounded.Check
            is UpdateState.Available,is UpdateState.Downloading -> Icons.Rounded.Download
            is UpdateState.Ready -> Icons.Rounded.InstallMobile
            else -> Icons.Rounded.Refresh
        },filled=state is UpdateState.Available || state is UpdateState.Ready,
            enabled=state !is UpdateState.Downloading && state!=UpdateState.Checking){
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
        }
    }
}
