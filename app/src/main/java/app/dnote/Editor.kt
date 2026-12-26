package app.dnote

import android.content.*
import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File

@Composable fun Editor(note:Note, recording:Boolean,status:String,level:Float,place:String,change:(Note)->Unit,
                       back:()->Unit,speak:()->Unit,share:()->Unit,delete:()->Unit){
    var confirm by remember { mutableStateOf(false) }
    if(confirm)Confirm("Eliminare la nota?","L’appunto verrà eliminato $place.","Elimina",delete){confirm=false}
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
        if(note.ink)Sketch(note,change,back,share){confirm=true}
        else Column(Modifier.widthIn(max=760.dp).fillMaxSize()){
            PageHeader("Nota vocale",back){
                Tool(Icons.Rounded.Share,"Condividi",share,!note.blank&&!recording)
                Tool(Icons.Rounded.DeleteOutline,"Elimina",{confirm=true},!note.blank&&!recording)
                Spacer(Modifier.width(6.dp))
                GoldButton("Fine",dense=true,action=back)
            }
            VoicePage(note,recording,status,level,change,speak)
        }
    }
}

@Composable private fun ColumnScope.VoicePage(note:Note,recording:Boolean,status:String,level:Float,
                                               change:(Note)->Unit,speak:()->Unit){
    val scroll=rememberScrollState()
    LaunchedEffect(note.text,recording){if(recording)scroll.scrollTo(scroll.maxValue)}
    Column(Modifier.weight(1f).padding(horizontal=20.dp,vertical=8.dp).fillMaxWidth().card()
        .verticalScroll(scroll).padding(22.dp)){
        Pill(date(note.modified))
        Spacer(Modifier.height(14.dp))
        BasicTextField(note.text,{change(note.copy(text=it))},Modifier.fillMaxWidth().heightIn(min=180.dp)
            .ruled(with(LocalDensity.current){42.sp.toDp()}),
            textStyle=TextStyle(color=DF.Text,fontFamily=Hand,fontSize=34.sp,lineHeight=42.sp),
            cursorBrush=SolidColor(DF.Primary),readOnly=recording,decorationBox={ field ->
                if(note.text.isBlank())Text(if(recording)"Parla, ti ascolto…" else "Detta o correggi qui…",
                    color=DF.Muted,fontFamily=Hand,fontSize=30.sp,lineHeight=42.sp)
                field()
            })
    }
    val amplitude by animateFloatAsState(level,label="Intensità")
    val shape=RoundedCornerShape(28.dp)
    Row(Modifier.padding(start=20.dp,end=20.dp,top=4.dp,bottom=12.dp).fillMaxWidth().clip(shape)
        .background(Brush.verticalGradient(listOf(DF.SurfaceHigh,DF.BgElevated))).border(1.dp,DF.Line,shape)
        .padding(start=20.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text(status.ifBlank { if(note.blank)"Tocca per dettare" else "Tocca per aggiungere" },
                style=MaterialTheme.typography.titleMedium,color=DF.Text)
            Text("Italiano · Sul dispositivo",style=MaterialTheme.typography.bodySmall,color=DF.Muted)
        }
        if(recording)Canvas(Modifier.padding(start=8.dp).size(56.dp,40.dp)){
            for(i in 0..7){
                val k=(.07f+amplitude*(.3f+(i*7%5)*.15f)).coerceAtMost(1f)
                val x=size.width*(i+.5f)/8
                drawLine(DF.Primary,Offset(x,size.height*(1-k)/2),Offset(x,size.height*(1+k)/2),3.dp.toPx(),StrokeCap.Round)
            }
        }
        Box(Modifier.size(76.dp).press(.9f,action=speak),contentAlignment=Alignment.Center){
            // L'alone segue la voce: si vede subito se il microfono sente.
            if(recording)Box(Modifier.size(62.dp).graphicsLayer {
                scaleX=1.04f+amplitude*.2f;scaleY=scaleX
            }.background(DF.Error.copy(.28f),CircleShape))
            Box(Modifier.size(60.dp).clip(CircleShape).then(if(recording)Modifier.background(DF.Error) else Modifier.background(Gold)),
                contentAlignment=Alignment.Center){
                Icon(if(recording)Icons.Rounded.Stop else Icons.Rounded.Mic,
                    if(recording)"Ferma la dettatura" else "Detta",Modifier.size(30.dp),tint=DF.OnPrimary)
            }
        }
    }
}

@Composable private fun ColumnScope.Sketch(note:Note,change:(Note)->Unit,back:()->Unit,share:()->Unit,delete:()->Unit){
    var page by remember { mutableIntStateOf(note.sheets.lastIndex) }
    var color by remember { mutableIntStateOf(BLUE) }
    var erase by remember { mutableStateOf(false) }
    val undo=remember(page){mutableStateListOf<Sheet>()}
    val redo=remember(page){mutableStateListOf<Sheet>()}
    val strokes=note.sheets[page]
    fun replace(new:Sheet){
        change(note.copy(sheets=note.sheets.toMutableList().apply { set(page,new) }))
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically){
        Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Fine",back)
        Tool(Icons.AutoMirrored.Rounded.Undo,"Annulla",{redo.add(strokes);replace(undo.removeAt(undo.lastIndex))},undo.isNotEmpty())
        Tool(Icons.AutoMirrored.Rounded.Redo,"Ripeti",{undo.add(strokes);replace(redo.removeAt(redo.lastIndex))},redo.isNotEmpty())
        Spacer(Modifier.width(10.dp))
        listOf(BLUE to "Oro",BLACK to "Avorio",RED to "Corallo").forEach { (c,name) ->
            val active=color==c&&!erase
            val size by animateDpAsState(if(active)30.dp else 22.dp,spring(.42f,380f),label="Inchiostro")
            Box(Modifier.size(44.dp).semantics { selected=active;contentDescription=name }.press(.88f){color=c;erase=false}
                .border(2.dp,if(active)Color(shown(c)) else Color.Transparent,CircleShape),contentAlignment=Alignment.Center){
                Box(Modifier.size(size).background(Color(shown(c)),CircleShape),contentAlignment=Alignment.Center){
                    if(active)Icon(Icons.Rounded.Check,null,Modifier.size(18.dp),tint=DF.OnPrimary)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        DfChip("Gomma",erase){erase=!erase}
        Spacer(Modifier.width(10.dp))
        Tool(Icons.AutoMirrored.Rounded.KeyboardArrowLeft,"Precedente",{page--},page>0)
        Text("${page+1}/${note.sheets.size}",Modifier.padding(horizontal=4.dp),
            style=MaterialTheme.typography.labelLarge,color=DF.Muted)
        Tool(if(page<note.sheets.lastIndex)Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.Add,
            if(page<note.sheets.lastIndex)"Successivo" else "Nuovo foglio",{
                if(page==note.sheets.lastIndex)change(note.copy(sheets=note.sheets+listOf(emptyList<Stroke>())))
                page++
            },page<note.sheets.lastIndex||strokes.isNotEmpty())
        Spacer(Modifier.width(10.dp))
        Tool(Icons.Rounded.Share,"Condividi",share,!note.blank)
        Tool(Icons.Rounded.DeleteOutline,"Elimina",delete,!note.blank)
    }
    BoxWithConstraints(Modifier.padding(start=12.dp,end=12.dp,bottom=10.dp).fillMaxWidth().weight(1f).card()){
        if(maxWidth<=maxHeight || LocalConfiguration.current.orientation!=android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            Column(Modifier.align(Alignment.Center).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Icon(Icons.Rounded.ScreenRotation,null,Modifier.size(40.dp),tint=DF.Primary)
                Text("Ruota il dispositivo in orizzontale",Modifier.padding(top=14.dp),textAlign=TextAlign.Center,
                    style=MaterialTheme.typography.titleLarge,color=DF.Text)
            }
        }else{
            Box(Modifier.fillMaxSize().ruled(42.dp)){
                if(strokes.isEmpty())Text("Scrivi qui col dito",Modifier.align(Alignment.Center),
                    color=DF.Muted.copy(.6f),fontSize=34.sp,fontFamily=Hand)
                key(page){
                    AndroidView(factory={InkPad(it)},modifier=Modifier.fillMaxSize(),update={ view ->
                        view.sheet=strokes;view.color=color;view.erase=erase
                        view.onEdit={ new ->
                            if(undo.size>=50)undo.removeAt(0)
                            undo.add(strokes);redo.clear();replace(new)
                        }
                    })
                }
            }
        }
    }
}

fun shareDrawing(activity:MainActivity,note:Note){
    activity.lifecycleScope.launch {
        try {
            val uris=withContext(Dispatchers.IO){
                val dir=File(activity.cacheDir,"share").apply { mkdirs() }
                val bmp=Bitmap.createBitmap(1800,900,Bitmap.Config.ARGB_8888)
                val page=android.graphics.Canvas(bmp)
                try {
                    ArrayList(note.sheets.filter { it.isNotEmpty() }.mapIndexed { i,sheet ->
                        bmp.eraseColor(DF.Surface.toArgb())
                        drawInk(page,sheet,1800f,900f,5f)
                        val file=File(dir,"DNote-${note.id}-$i.png")
                        file.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) }
                        FileProvider.getUriForFile(activity,"${activity.packageName}.files",file)
                    })
                } finally {bmp.recycle()}
            }
            val send=if(uris.size==1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,uris.first())
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
            activity.startActivity(Intent.createChooser(send.setType("image/png")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Condividi fogli"))
        }catch(_:Exception){ activity.toast("Impossibile condividere") }
    }
}
