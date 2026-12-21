package app.dnote

import android.content.*
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File

@Composable fun Editor(note:Note, recording:Boolean,status:String,level:Float,change:(Note)->Unit,
                       back:()->Unit,speak:()->Unit,share:()->Unit,delete:()->Unit){
    var confirm by remember { mutableStateOf(false) }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Eliminare la nota?")},
        text={Text("L’appunto verrà eliminato dal dispositivo.")},
        confirmButton={TextButton(onClick=delete){ Text("Elimina",color=Brick) }},
        dismissButton={TextButton(onClick={confirm=false}){Text("Annulla")}})
    Column(Modifier.fillMaxSize()){
        if(note.ink)Sketch(note,change,back,share){confirm=true}
        else {
            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Torna alle note",back)
                Text("Nota vocale",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                Tool(Icons.Rounded.Share,"Condividi",share,!note.blank&&!recording)
                Tool(Icons.Rounded.DeleteOutline,"Elimina",{confirm=true},!note.blank&&!recording)
                TextButton(onClick=back){Text("Fine")}
            }
            VoicePage(note,recording,status,level,change,speak)
        }
    }
}

@Composable private fun ColumnScope.VoicePage(note:Note,recording:Boolean,status:String,level:Float,
                                               change:(Note)->Unit,speak:()->Unit){
    val scroll=rememberScrollState()
    LaunchedEffect(note.text,recording){if(recording)scroll.scrollTo(scroll.maxValue)}
    Column(Modifier.weight(1f).fillMaxWidth().background(CardPaper).verticalScroll(scroll).padding(24.dp)){
        Text(date(note.modified),color=Muted,fontSize=13.sp)
        Spacer(Modifier.height(18.dp))
        BasicTextField(note.text,{change(note.copy(text=it))},Modifier.fillMaxWidth().heightIn(min=180.dp)
            .ruled(with(androidx.compose.ui.platform.LocalDensity.current){42.sp.toDp()}),
            textStyle=TextStyle(color=Blue,fontFamily=Hand,fontSize=34.sp,lineHeight=42.sp),
            cursorBrush=SolidColor(Blue),readOnly=recording,decorationBox={ field ->
                if(note.text.isBlank())Text(if(recording)"Parla, ti ascolto…" else "Detta o correggi qui…",
                    color=Blue.copy(.55f),fontFamily=Hand,fontSize=30.sp,lineHeight=42.sp)
                field()
            })
    }
    val amplitude by animateFloatAsState(level,label="Intensità")
    Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text(status.ifBlank { if(note.blank)"Tocca per dettare" else "Tocca per aggiungere" },fontSize=15.sp,
                fontWeight=FontWeight.SemiBold)
            Text("Italiano · Sul dispositivo",fontSize=12.sp,color=Muted)
        }
        if(recording)Canvas(Modifier.size(62.dp,40.dp)){
            for(i in 0..7){
                val k=(.07f+amplitude*(.3f+(i*7%5)*.15f)).coerceAtMost(1f)
                drawLine(Brick,Offset(i*size.width/9,size.height*(1-k)/2),Offset(i*size.width/9,size.height*(1+k)/2),
                    3.dp.toPx(),StrokeCap.Round)
            }
        }
        FilledIconButton(onClick=speak,modifier=Modifier.size(62.dp),
            colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(recording)Brick else Honey)){
            Icon(if(recording)Icons.Rounded.Stop else Icons.Rounded.Mic,
                if(recording)"Ferma la dettatura" else "Detta",Modifier.size(30.dp),tint=if(recording)Paper else Ink)
        }
    }
}

@Composable private fun ColumnScope.Sketch(note:Note,change:(Note)->Unit,back:()->Unit,share:()->Unit,delete:()->Unit){
    var page by remember { mutableIntStateOf(note.sheets.lastIndex) }
    var color by remember { mutableStateOf(Blue) }
    var erase by remember { mutableStateOf(false) }
    val undo=remember(page){mutableStateListOf<Sheet>()}
    val redo=remember(page){mutableStateListOf<Sheet>()}
    val strokes=note.sheets[page]
    fun replace(new:Sheet){
        change(note.copy(sheets=note.sheets.toMutableList().apply { set(page,new) }))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
        Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Fine",back)
        Tool(Icons.AutoMirrored.Rounded.Undo,"Annulla",{redo.add(strokes);replace(undo.removeAt(undo.lastIndex))},undo.isNotEmpty())
        Tool(Icons.AutoMirrored.Rounded.Redo,"Ripeti",{undo.add(strokes);replace(redo.removeAt(redo.lastIndex))},redo.isNotEmpty())
        listOf(Blue to "Blu",Ink to "Nero",Brick to "Rosso").forEach { (c,name) ->
            IconButton(onClick={color=c;erase=false}){
                Box(Modifier.size(27.dp).background(c,CircleShape),contentAlignment=Alignment.Center){
                    Icon(if(color==c&&!erase)Icons.Rounded.Check else Icons.Rounded.Edit,name,
                        Modifier.size(if(color==c&&!erase)20.dp else 12.dp),tint=Paper)
                }
            }
        }
        FilterChip(selected=erase,onClick={erase=!erase},label={Text("Gomma")})
        Tool(Icons.AutoMirrored.Rounded.KeyboardArrowLeft,"Precedente",{page--},page>0)
        Text("${page+1}/${note.sheets.size}",fontSize=13.sp)
        Tool(if(page<note.sheets.lastIndex)Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.Add,
            if(page<note.sheets.lastIndex)"Successivo" else "Nuovo foglio",{
                if(page==note.sheets.lastIndex)change(note.copy(sheets=note.sheets+listOf(emptyList<Stroke>())))
                page++
            },page<note.sheets.lastIndex||strokes.isNotEmpty())
        Tool(Icons.Rounded.Share,"Condividi",share,!note.blank)
        Tool(Icons.Rounded.DeleteOutline,"Elimina",delete,!note.blank)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).background(CardPaper)){
        if(maxWidth<=maxHeight || LocalConfiguration.current.orientation!=android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            Text("Ruota il dispositivo in orizzontale",Modifier.align(Alignment.Center),fontFamily=Hand,fontSize=28.sp)
        }else{
            Box(Modifier.fillMaxSize().ruled(42.dp)){
                if(strokes.isEmpty())Text("Scrivi qui col dito",Modifier.align(Alignment.Center),
                    color=Blue.copy(.28f),fontSize=34.sp,fontFamily=Hand)
                key(page){
                    AndroidView(factory={InkPad(it)},modifier=Modifier.fillMaxSize(),update={ view ->
                        view.sheet=strokes;view.color=color.toArgb();view.erase=erase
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
                        bmp.eraseColor(CardPaper.toArgb())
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
        }catch(_:Exception){ android.widget.Toast.makeText(activity,"Impossibile condividere",android.widget.Toast.LENGTH_SHORT).show() }
    }
}
