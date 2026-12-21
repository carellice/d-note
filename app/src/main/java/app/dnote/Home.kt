package app.dnote

import androidx.compose.animation.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

val Paper=Color(0xFFF8F5EC)
val CardPaper=Color(0xFFFFFDF7)
val Ink=Color(0xFF202F38)
val Honey=Color(0xFFFFBF49)
val Muted=Color(0xFF646C6B)
val Hand=FontFamily(Font(R.font.caveat))
val Blue=Color(0xFF244592)
val Brick=Color(0xFFAA4234)
private val dateFormat=DateTimeFormatter.ofPattern("EEE d MMM  ·  HH:mm",Locale.ITALIAN)
fun date(ms:Long)=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFormat).replaceFirstChar { it.uppercase() }

@Composable fun Tool(image:ImageVector,label:String,action:()->Unit,enabled:Boolean=true,tint:Color=Ink){
    IconButton(onClick=action,enabled=enabled){
        Icon(image,label,tint=if(enabled)tint else Muted.copy(.32f))
    }
}

@Composable fun Home(notes:List<Note>,oldCount:Int,warning:String,open:(Note)->Unit,
                     dictate:()->Unit,draw:()->Unit,old:()->Unit,guide:()->Unit){
    var settings by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(0) }
    BackHandler(search){query=""; search=false}
    val shown=notes.filter { (filter==0 || it.ink==(filter==2)) && it.text.contains(query.trim(),true) }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
        val compact=maxHeight<430.dp
        Column(Modifier.widthIn(max=930.dp).fillMaxSize().padding(horizontal=20.dp)){
            Row(Modifier.fillMaxWidth().height(if(compact)56.dp else 82.dp),verticalAlignment=Alignment.CenterVertically){
                Text("D Note",fontSize=if(compact)38.sp else 49.sp,fontFamily=Hand,fontWeight=FontWeight.Bold,
                    modifier=Modifier.weight(1f).drawBehind {
                        drawLine(Honey,Offset(3f,size.height*.87f),Offset(92.dp.toPx(),size.height*.81f),5.dp.toPx(),StrokeCap.Round)
                    })
                if(oldCount>0)Tool(Icons.Rounded.Inventory2,"Pagine precedenti",old)
                Tool(Icons.Rounded.Search,"Cerca",{ search=!search;query="" })
                Tool(Icons.Rounded.Settings,"Impostazioni",{settings=true})
            }
            if(warning.isNotBlank())Text(warning,color=Brick)
            AnimatedVisibility(search){
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text("Cerca nelle note vocali")},
                    singleLine=true,trailingIcon={ Tool(Icons.Rounded.Close,"Chiudi ricerca",{query=""; search=false}) })
            }
            if(!search)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Capture(true,compact,dictate)
                Capture(false,compact,draw)
            }
            Spacer(Modifier.height(if(compact)10.dp else 22.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                listOf("Tutte","Voce","A mano").forEachIndexed { index,title ->
                    val active=filter==index
                    Text(title,Modifier.clip(CircleShape).background(if(active)Ink else Color.Transparent)
                        .clickable { filter=index }.padding(horizontal=16.dp,vertical=10.dp),
                        fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=if(active)Paper else Muted)
                }
            }
            if(shown.isEmpty()){
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=28.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    if(notes.isEmpty()&&!search){
                        Canvas(Modifier.size(128.dp,86.dp)){
                            val w=size.width; val h=size.height
                            val line=Path().apply {
                                moveTo(.06f*w,.82f*h)
                                cubicTo(.72f*w,.68f*h,.56f*w,-.2f*h,.31f*w,.29f*h)
                                cubicTo(.08f*w,.82f*h,.75f*w,1.02f*h,.83f*w,.15f*h)
                                lineTo(.71f*w,.3f*h);moveTo(.83f*w,.15f*h);lineTo(.92f*w,.4f*h)
                            }
                            drawPath(line,Blue,style=androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(),cap=StrokeCap.Round))
                        }
                        Text("Prima che ti sfugga…",fontFamily=Hand,fontSize=34.sp,color=Blue)
                        Text("Detta un pensiero o scrivilo col dito.",fontSize=15.sp,color=Muted)
                    }else Text("Nessuna nota qui",fontFamily=Hand,fontSize=32.sp)
                    if(oldCount>0)TextButton(onClick=old){Text("Apri le pagine precedenti ($oldCount)")}
                }
            }else LazyVerticalGrid(GridCells.Adaptive(154.dp),contentPadding=PaddingValues(vertical=18.dp),
                horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(15.dp)){
                items(shown,key={it.id}) { item ->
                    CardNote(item,Modifier.animateItem()){open(item)}
                }
            }
        }
    }
    if(settings)Preferences(oldCount,old,guide){settings=false}
}

@Composable private fun RowScope.Capture(voice:Boolean,compact:Boolean,action:()->Unit){
    val fg=if(voice)Ink else Paper
    Box(Modifier.weight(1f).height(if(compact)84.dp else 138.dp).clip(RoundedCornerShape(24.dp))
        .background(if(voice)Honey else Ink).clickable(onClick=action).padding(16.dp)){
        Icon(if(voice)Icons.Rounded.Mic else Icons.Rounded.Edit,null,Modifier.size(if(compact)24.dp else 32.dp),tint=fg)
        Canvas(Modifier.align(Alignment.TopEnd).size(64.dp,32.dp)){
            val w=size.width; val h=size.height
            if(voice) listOf(.2f,.5f,.92f,.38f,.76f,.45f,.24f).forEachIndexed { i,k ->
                drawLine(Ink.copy(.52f),Offset(w*i/7,h*(1-k)/2),Offset(w*i/7,h*(1+k)/2),3.dp.toPx(),StrokeCap.Round)
            } else {
                val path=Path().apply {
                    moveTo(0f,h*.8f)
                    cubicTo(w*.8f,-h*.6f,-w*.12f,h*1.6f,w*.51f,h*.6f)
                    cubicTo(w*.86f,0f,w*.33f,h*1.35f,w*.98f,h*.7f)
                }
                drawPath(path,Honey,style=androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(),cap=StrokeCap.Round))
            }
        }
        Column(Modifier.align(Alignment.BottomStart)){
            Text(if(voice)"Detta" else "Scrivi",color=fg,fontWeight=FontWeight.Bold,fontSize=if(compact)18.sp else 24.sp)
            if(!compact)Text(if(voice)"Voce in testo" else "Col dito",fontSize=14.sp,color=fg.copy(.8f))
        }
    }
}

@Composable private fun CardNote(note:Note,modifier:Modifier,open:()->Unit){
    Column(modifier.fillMaxWidth().shadow(2.dp,RoundedCornerShape(9.dp)).background(CardPaper)
        .clickable(onClick=open).padding(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(if(note.ink)Icons.Rounded.Edit else Icons.Rounded.Mic,null,Modifier.size(15.dp),tint=Muted)
            Spacer(Modifier.width(6.dp))
            Text(date(note.modified),fontSize=11.sp,color=Muted,maxLines=1)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(132.dp).ruled(31.dp)){
            if(note.ink) {
                val page=note.sheets.first { it.isNotEmpty() }
                Canvas(Modifier.fillMaxWidth().aspectRatio(2f).align(Alignment.Center)){
                    drawInk(drawContext.canvas.nativeCanvas,page,size.width,size.height,1.4.dp.toPx())
                }
                if(note.sheets.size>1)Text("${note.sheets.size} fogli",Modifier.align(Alignment.BottomEnd),color=Muted,fontSize=11.sp)
            }else Text(note.text,color=Blue,fontFamily=Hand,fontSize=25.sp,lineHeight=31.sp,
                maxLines=4,overflow=TextOverflow.Ellipsis)
        }
    }
}

fun Modifier.ruled(step:Dp)=drawBehind {
    var y=step.toPx()
    while(y<size.height){
        drawLine(Color(0x30244D72),Offset(0f,y),Offset(size.width,y),1f)
        y+=step.toPx()
    }
}
