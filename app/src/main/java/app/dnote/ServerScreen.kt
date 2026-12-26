package app.dnote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Collega gli appunti al server di casa; quando è collegato, a che punto è. [scope] vive più di questa pagina:
 * collegare e scollegare la cambiano a metà del lavoro.
 */
@Composable fun ServerScreen(server:Server,scope:CoroutineScope,refresh:suspend ()->Unit,back:()->Unit)=Page("Il tuo server",back){
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        val account=server.config
        if(account==null)Connect(server,scope,refresh) else Connected(server,scope,account,refresh)
    }
}

private fun keys(type:KeyboardType,last:Boolean=false)=KeyboardOptions(KeyboardCapitalization.None,false,type,
    if(last)ImeAction.Done else ImeAction.Next)

private fun said(e:Exception):String {
    if(e is CancellationException)throw e
    return (e as? ServerException)?.message ?: "Collegamento non riuscito. Controlla lo spazio libero e riprova."
}

@Composable private fun Trouble(text:String){
    if(text.isNotBlank())Text(text,style=MaterialTheme.typography.bodyMedium,color=DF.Error)
}

@Composable private fun Connect(server:Server,scope:CoroutineScope,refresh:suspend ()->Unit){
    var create by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(server.lastUrl) }
    var username by remember { mutableStateOf(server.lastUsername) }
    var password by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    Text("Gli stessi appunti sul telefono e nel browser, sul tuo server di casa con D Note per CasaOS.",
        Modifier.reveal(0),style=MaterialTheme.typography.bodyLarge,color=DF.Muted)
    Column(Modifier.reveal(1).fillMaxWidth().card().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DfChip("Ho un account",!create){create=false}
            DfChip("Creane uno",create){create=true}
        }
        DfField(address,{address=it},"Indirizzo, come nel browser",keys=keys(KeyboardType.Uri))
        if(address.trim().startsWith("http://",true))
            Text("Senza HTTPS la password e gli appunti passano in chiaro: usalo solo nella rete di casa.",
                style=MaterialTheme.typography.bodySmall,color=DF.Primary)
        DfField(username,{username=it},"Nome utente",keys=keys(KeyboardType.Ascii))
        DfField(password,{password=it},"Password",keys=keys(KeyboardType.Password,!create),hidden=true)
        if(create)DfField(invite,{invite=it},"Codice di invito",keys=keys(KeyboardType.Ascii,true))
        Trouble(error)
        GoldButton(if(busy)"Collego…" else if(create)"Crea account e collega" else "Collega",Modifier.fillMaxWidth(),
            enabled=!busy&&address.isNotBlank()&&username.isNotBlank()&&password.isNotEmpty()&&(!create||invite.isNotBlank())){
            busy=true; error=""
            scope.launch {
                try {
                    server.connect(address,username,password,if(create)invite else null)
                    refresh()
                }catch(e:Exception){error=said(e)}
                finally{busy=false}
            }
        }
    }
    Text("Gli appunti di questo telefono vengono copiati nell’account, quelli dell’account arrivano qui. Se un appunto è in entrambi vale il più recente.",
        Modifier.reveal(2),style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
}

@Composable private fun Connected(server:Server,scope:CoroutineScope,account:ServerConfig,refresh:suspend ()->Unit){
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var leaving by remember { mutableStateOf(false) }
    fun run(work:suspend ()->Unit){
        busy=true; error=""
        scope.launch {
            try { work(); refresh() }
            catch(e:Exception){error=said(e)}
            finally{busy=false}
        }
    }
    if(leaving)Confirm("Scollegare il server?",
        "Gli appunti restano sul telefono e sul server, ma le modifiche non passano più dall’uno all’altro."+
            if(server.waiting>0)" Quelle non ancora inviate restano solo qui." else "",
        "Scollega",{leaving=false;scope.launch { server.disconnect() }}){leaving=false}
    Column(Modifier.reveal(0).fillMaxWidth().card().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text(account.username,style=MaterialTheme.typography.headlineSmall,color=DF.Text)
        Text(account.url,style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
        Text(when{
            server.waiting==1 -> "1 modifica aspetta di partire."
            server.waiting>1 -> "${server.waiting} modifiche aspettano di partire."
            server.updated>0 -> "Aggiornato alle "+SimpleDateFormat("HH:mm",Locale.ITALIAN).format(Date(server.updated))
            else -> "Non ancora aggiornato."
        },style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
        Trouble(error.ifBlank { server.error })
        if(server.expired){
            DfField(password,{password=it},"Password",keys=keys(KeyboardType.Password,true),hidden=true)
            GoldButton("Entra di nuovo",Modifier.fillMaxWidth(),enabled=!busy&&password.isNotEmpty()){
                run { server.connect(account.url,account.username,password,null); password="" }
            }
        }else GoldButton(if(busy)"Aggiorno…" else "Aggiorna ora",Modifier.fillMaxWidth(),Icons.Rounded.Refresh,filled=false,enabled=!busy){run {}}
    }
    Text("Le modifiche partono mentre D Note è aperta. Senza rete aspettano sul telefono fino alla prossima apertura con il server raggiungibile.",
        Modifier.reveal(1),style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
    GoldButton("Scollega il server",Modifier.reveal(2).fillMaxWidth(),Icons.Rounded.CloudOff,filled=false){leaving=true}
}
