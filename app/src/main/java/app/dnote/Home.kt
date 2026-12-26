package app.dnote

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

private val dateFormat=DateTimeFormatter.ofPattern("EEE d MMM  ·  HH:mm",Locale.ITALIAN)
fun date(ms:Long)=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFormat).replaceFirstChar { it.uppercase() }

@Composable fun Home(notes:List<Note>,oldCount:Int,warning:String,open:(Note)->Unit,
                     dictate:()->Unit,draw:()->Unit,old:()->Unit,settings:()->Unit){
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(0) }
    // La cascata è solo per l'apertura: le note che entrano scorrendo sono già al loro posto.
    var arriving by remember { mutableStateOf(true) }
    LaunchedEffect(Unit){delay(700);arriving=false}
    val grid=rememberLazyGridState()
    // The grid stays on the card it was showing: a warning that arrives later would remain hidden above it.
    LaunchedEffect(warning){if(warning.isNotBlank())grid.animateScrollToItem(0)}
    val dock by remember { derivedStateOf {
        grid.layoutInfo.visibleItemsInfo.let { seen -> seen.isNotEmpty() && seen.none { it.key=="capture" } }
    } }
    fun close(){query="";search=false}
    BackHandler(search){close()}
    val shown=notes.filter { (filter==0 || it.ink==(filter==2)) && it.text.contains(query.trim(),true) }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
        val compact=maxHeight<430.dp
        Column(Modifier.widthIn(max=930.dp).fillMaxSize()){
            Row(Modifier.fillMaxWidth().height(if(compact)60.dp else 82.dp).padding(start=20.dp,end=14.dp),
                verticalAlignment=Alignment.CenterVertically){
                Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription="D Note";heading() }){
                    val title=if(compact)MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium
                    Text("D ",style=title,color=DF.Text)
                    Text("Note",Modifier.underlined(),style=title,color=DF.Primary)
                }
                if(oldCount>0)Tool(Icons.Rounded.Inventory2,"Pagine precedenti",old)
                Tool(Icons.Rounded.Search,"Cerca",{if(search)close() else search=true},tint=if(search)DF.Primary else DF.Text)
                Tool(Icons.Rounded.Settings,"Impostazioni",settings)
            }
            AnimatedVisibility(search){
                val focus=remember { FocusRequester() }
                LaunchedEffect(Unit){focus.requestFocus()}
                DfField(query,{query=it},"Cerca nelle note vocali",
                    Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=6.dp).focusRequester(focus)){
                    Tool(Icons.Rounded.Close,"Chiudi ricerca",::close)
                }
            }
            LazyVerticalGrid(GridCells.Adaptive(154.dp),Modifier.weight(1f).fadedTop(),grid,
                contentPadding=PaddingValues(start=20.dp,end=20.dp,top=8.dp,bottom=104.dp),
                horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                fun wide(key:String,content:@Composable ()->Unit)=item(key,{GridItemSpan(maxLineSpan)}){content()}
                if(warning.isNotBlank())wide("warning"){
                    Row(Modifier.fillMaxWidth().card(20.dp).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Rounded.ErrorOutline,null,tint=DF.Error)
                        Text(warning,Modifier.padding(start=12.dp),style=MaterialTheme.typography.bodyMedium,color=DF.Error)
                    }
                }
                if(!search)wide("capture"){
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Capture(true,compact,Modifier.weight(1f).reveal(0,arriving),dictate)
                        Capture(false,compact,Modifier.weight(1f).reveal(1,arriving),draw)
                    }
                }
                if(notes.isNotEmpty())wide("filters"){
                    Column(Modifier.reveal(2,arriving).padding(top=if(compact)4.dp else 14.dp,bottom=4.dp)){
                        Text("I tuoi appunti",Modifier.semantics { heading() },style=MaterialTheme.typography.headlineSmall,color=DF.Text)
                        Text(if(shown.size==1)"1 nota sul dispositivo" else "${shown.size} note sul dispositivo",
                            style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
                        Row(Modifier.padding(top=12.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            DfChip("Tutte",filter==0){filter=0}
                            DfChip("Voce",filter==1,icon=Icons.Rounded.Mic){filter=1}
                            DfChip("A mano",filter==2,icon=Icons.Rounded.Edit){filter=2}
                        }
                    }
                }
                if(shown.isEmpty())wide("empty"){Empty(notes.isEmpty(),oldCount,old,Modifier.reveal(3,arriving))}
                itemsIndexed(shown,key={_,it->it.id}){ i,item ->
                    CardNote(item,Modifier.animateItem().reveal(3+i,arriving)){open(item)}
                }
            }
        }
        // Le due azioni restano a portata di pollice quando le card grandi escono dallo schermo.
        AnimatedVisibility(dock&&!search,Modifier.align(Alignment.BottomCenter),
            enter=slideInVertically(spring(.7f,380f)){it}+fadeIn(),exit=slideOutVertically(tween(220)){it}+fadeOut()){
            val shape=RoundedCornerShape(28.dp)
            Row(Modifier.padding(horizontal=22.dp,vertical=12.dp).widthIn(max=460.dp).fillMaxWidth().height(68.dp)
                .clip(shape).background(Brush.verticalGradient(listOf(DF.SurfaceHigh,DF.BgElevated)))
                .border(1.dp,DF.Line,shape).padding(6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                DockItem("Detta",Icons.Rounded.Mic,true,dictate)
                DockItem("Scrivi",Icons.Rounded.Edit,false,draw)
            }
        }
    }
}

@Composable private fun RowScope.DockItem(text:String,icon:ImageVector,gold:Boolean,action:()->Unit){
    val fg=if(gold)DF.OnPrimary else DF.Text
    Row(Modifier.weight(1f).fillMaxHeight().press(.95f,action=action).clip(RoundedCornerShape(22.dp))
        .then(if(gold)Modifier.background(Gold) else Modifier),
        horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        Icon(icon,null,Modifier.size(22.dp),tint=fg)
        Spacer(Modifier.width(8.dp))
        FitText(text,MaterialTheme.typography.labelLarge.copy(fontSize=15.sp),fg)
    }
}

@Composable private fun Capture(voice:Boolean,compact:Boolean,modifier:Modifier,action:()->Unit){
    val fg=if(voice)DF.OnPrimary else DF.Text
    val time by rememberInfiniteTransition(label="Card").animateFloat(0f,2*PI.toFloat(),
        infiniteRepeatable(tween(3200,easing=LinearEasing)),label="Onda")
    val ink=remember { Animatable(0f) }
    LaunchedEffect(Unit){ink.animateTo(1f,tween(1400,500,Motion.Reveal))}
    Box(modifier.height(if(compact)92.dp else 164.dp).press(.96f,action=action)
        .then(if(voice)Modifier.clip(RoundedCornerShape(26.dp)).background(Gold) else Modifier.card())
        .padding(if(compact)14.dp else 18.dp)){
        Box(Modifier.size(if(compact)32.dp else 46.dp).clip(CircleShape)
            .background(if(voice)DF.OnPrimary else DF.Primary.copy(.14f)),contentAlignment=Alignment.Center){
            Icon(if(voice)Icons.Rounded.Mic else Icons.Rounded.Edit,null,
                Modifier.size(if(compact)18.dp else 24.dp),tint=DF.Primary)
        }
        Canvas(Modifier.align(Alignment.TopEnd).padding(top=if(compact)0.dp else 7.dp).size(62.dp,32.dp)){
            val w=size.width; val h=size.height
            if(voice) listOf(.2f,.5f,.92f,.38f,.76f,.45f,.24f).forEachIndexed { i,k ->
                val tall=h*k*(.72f+.28f*sin(time+i*1.1f))
                val x=w*(i+.5f)/7
                drawLine(DF.OnPrimary.copy(.6f),Offset(x,(h-tall)/2),Offset(x,(h+tall)/2),3.5.dp.toPx(),StrokeCap.Round)
            } else {
                val path=Path().apply {
                    moveTo(0f,h*.8f)
                    cubicTo(w*.8f,-h*.6f,-w*.12f,h*1.6f,w*.51f,h*.6f)
                    cubicTo(w*.86f,0f,w*.33f,h*1.35f,w*.98f,h*.7f)
                }
                drawPath(path.upTo(ink.value),DF.Primary,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round))
            }
        }
        Column(Modifier.align(Alignment.BottomStart)){
            Text(if(voice)"Detta" else "Scrivi",color=fg,
                style=if(compact)MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
            if(!compact)Text(if(voice)"Voce in testo" else "Col dito",style=MaterialTheme.typography.bodyMedium,
                color=if(voice)DF.OnPrimary.copy(.8f) else DF.Muted)
        }
    }
}

/** Le card sfumano sotto l'intestazione: il fondo è vivo e un taglio netto si vedrebbe. */
private fun Modifier.fadedTop()=graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black),0f,8.dp.toPx()),blendMode=BlendMode.DstIn)
}

/** Il tratto disegnato fino alla frazione [part]. */
fun Path.upTo(part:Float)=Path().also { out ->
    PathMeasure().apply { setPath(this@upTo,false) }.run { getSegment(0f,length*part,out) }
}

@Composable private fun Empty(first:Boolean,oldCount:Int,old:()->Unit,modifier:Modifier){
    Column(modifier.fillMaxWidth().padding(vertical=44.dp),horizontalAlignment=Alignment.CenterHorizontally){
        if(first){
            val flight=remember { Animatable(0f) }
            LaunchedEffect(Unit){flight.animateTo(1f,tween(1600,400,Motion.Reveal))}
            Canvas(Modifier.size(128.dp,86.dp)){
                val w=size.width; val h=size.height
                val line=Path().apply {
                    moveTo(.06f*w,.82f*h)
                    cubicTo(.72f*w,.68f*h,.56f*w,-.2f*h,.31f*w,.29f*h)
                    cubicTo(.08f*w,.82f*h,.75f*w,1.02f*h,.83f*w,.15f*h)
                }
                drawPath(line.upTo(flight.value),DF.Primary,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round))
                val tip=Path().apply { moveTo(.71f*w,.3f*h);lineTo(.83f*w,.15f*h);lineTo(.92f*w,.4f*h) }
                drawPath(tip,DF.Primary.copy(((flight.value-.9f)*10).coerceIn(0f,1f)),
                    style=Stroke(3.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
            Spacer(Modifier.height(18.dp))
        }
        Text(if(first)"Prima che ti sfugga…" else "Nessuna nota qui",style=MaterialTheme.typography.headlineMedium,
            color=DF.Text,textAlign=TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(if(first)"Detta un pensiero o scrivilo col dito." else "Prova un altro filtro o un’altra parola.",
            style=MaterialTheme.typography.bodyLarge,color=DF.Muted,textAlign=TextAlign.Center)
        if(oldCount>0){
            Spacer(Modifier.height(22.dp))
            GoldButton("Apri le pagine precedenti ($oldCount)",icon=Icons.Rounded.Inventory2,filled=false,action=old)
        }
    }
}

@Composable private fun CardNote(note:Note,modifier:Modifier,open:()->Unit){
    Column(modifier.fillMaxWidth().press(.96f,action=open).card(20.dp).padding(14.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Icon(if(note.ink)Icons.Rounded.Edit else Icons.Rounded.Mic,if(note.ink)"A mano" else "Voce",
                Modifier.size(15.dp),tint=DF.Primary)
            FitText(date(note.modified),MaterialTheme.typography.labelSmall,DF.Muted)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(132.dp).ruled(with(LocalDensity.current){31.sp.toDp()})){
            if(note.ink) {
                val page=note.sheets.first { it.isNotEmpty() }
                Canvas(Modifier.fillMaxWidth().aspectRatio(2f).align(Alignment.Center)){
                    drawInk(drawContext.canvas.nativeCanvas,page,size.width,size.height,1.6.dp.toPx())
                }
                if(note.sheets.size>1)Pill("${note.sheets.size} fogli",Modifier.align(Alignment.BottomEnd))
            }else Text(note.text,color=DF.Text,fontFamily=Hand,fontSize=25.sp,lineHeight=31.sp,
                maxLines=4,overflow=TextOverflow.Ellipsis)
        }
    }
}
