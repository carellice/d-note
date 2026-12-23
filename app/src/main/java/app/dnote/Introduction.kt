package app.dnote

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

private data class Lesson(val label:String,val title:String,val body:String)

private val lessons=listOf(
    Lesson("Detta", "Dalla voce al foglio",
        "Tocca Detta e consenti il microfono. Quando leggi «In ascolto», parla in italiano. Premi il quadrato rosso per fermarti e tocca il testo per correggerlo."),
    Lesson("Scrivi", "Segui il tuo dito",
        "Tocca Scrivi e tieni il telefono in orizzontale. Disegna con il dito, cambia colore o usa la gomma. Con + aggiungi un foglio alla stessa nota."),
    Lesson("Il quaderno", "Ritrova le tue idee",
        "Le note si salvano da sole sul dispositivo. Usa Voce e A mano per filtrarle, oppure tocca la lente per cercare una parola nelle note dettate.")
)

@Composable
fun Introduction(finish:()->Unit){
    val pager=rememberPagerState { lessons.size }
    val scope=rememberCoroutineScope()
    fun go(page:Int){
        scope.launch { pager.animateScrollToPage(page,animationSpec=tween(390)) }
    }
    BackHandler { if(pager.currentPage>0)go(pager.currentPage-1) else finish() }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
        val wide=maxWidth>=620.dp && maxWidth>maxHeight
        Column(Modifier.widthIn(max=930.dp).fillMaxSize().padding(horizontal=20.dp)){
            Row(Modifier.fillMaxWidth().height(if(wide)50.dp else 66.dp),
                verticalAlignment=Alignment.CenterVertically){
                Text("D Note",Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,color=DF.Text)
                if(pager.currentPage<lessons.lastIndex)GoldButton("Salta",filled=false,dense=true,action=finish)
            }
            HorizontalPager(pager,Modifier.weight(1f),pageSpacing=20.dp){ i ->
                val lesson=lessons[i]
                val progress=remember { Animatable(0f) }
                val visible=pager.settledPage==i
                LaunchedEffect(visible){
                    progress.snapTo(0f)
                    if(visible)progress.animateTo(1f,tween(2200,easing=LinearEasing))
                }
                val copy=@Composable {
                    Column(horizontalAlignment=Alignment.CenterHorizontally){
                        Pill(lesson.label)
                        Spacer(Modifier.height(12.dp))
                        Text(lesson.title,style=MaterialTheme.typography.displaySmall,color=DF.Text,textAlign=TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(lesson.body,style=MaterialTheme.typography.bodyLarge,color=DF.Muted,textAlign=TextAlign.Center)
                        if(i==0)Text("Funziona offline. L’audio non viene salvato.",Modifier.padding(top=12.dp),
                            style=MaterialTheme.typography.titleSmall,color=DF.Primary,textAlign=TextAlign.Center)
                    }
                }
                if(wide){
                    Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Example(i,progress)}
                        Box(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)){copy()}
                    }
                }else{
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=10.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        Example(i,progress)
                        Spacer(Modifier.height(18.dp))
                        Box(Modifier.widthIn(max=440.dp)){copy()}
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween){
                if(pager.currentPage>0){
                    GoldButton("Indietro",Modifier.width(116.dp),filled=false){go(pager.currentPage-1)}
                }else Spacer(Modifier.width(116.dp))
                Row(Modifier.semantics { contentDescription="Passaggio ${pager.currentPage+1} di ${lessons.size}" },horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    lessons.indices.forEach { index ->
                        val active=pager.currentPage==index
                        val length by animateDpAsState(if(active)22.dp else 7.dp,label="Posizione")
                        Box(Modifier.size(length,7.dp).background(if(active)DF.Primary else DF.SurfaceHigher,CircleShape))
                    }
                }
                GoldButton(if(pager.currentPage==lessons.lastIndex)"Inizia" else "Avanti",Modifier.width(116.dp)){
                    if(pager.currentPage==lessons.lastIndex)finish() else go(pager.currentPage+1)
                }
            }
        }
    }
}

@Composable
private fun Example(page:Int,time:Animatable<Float,AnimationVector1D>){
    Box(Modifier.widthIn(max=380.dp).fillMaxWidth().aspectRatio(1.43f),
        contentAlignment=Alignment.Center){
        if(page==2){
            for(i in 2 downTo 1){
                Box(Modifier.fillMaxSize(.75f).graphicsLayer {
                    rotationZ=(if(i==2)-10f else 10f)*min(1f,time.value*2)
                    translationY=-i*5.dp.toPx()
                }.then(if(i==2)Modifier.background(Gold,RoundedCornerShape(20.dp))
                    else Modifier.background(DF.SurfaceHigher,RoundedCornerShape(20.dp)).border(1.dp,DF.LineStrong,RoundedCornerShape(20.dp))))
            }
        }
        Box(Modifier.fillMaxWidth(.83f).fillMaxHeight(.73f)
            .graphicsLayer {
                val enter=FastOutSlowInEasing.transform(min(1f,time.value*4))
                rotationZ=if(page==1)2f else -2f
                translationY=(1-enter)*18.dp.toPx()
                scaleX=.94f+.06f*enter;scaleY=scaleX
            }
            .card(20.dp)
            .drawBehind {
                for(i in 1..6){
                    val y=size.height*i/7
                    drawLine(DF.Primary.copy(.12f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                }
                drawLine(DF.Error.copy(.28f),Offset(size.width*.1f,0f),Offset(size.width*.1f,size.height),1.dp.toPx())
            },contentAlignment=Alignment.Center){
            when(page){
                0 -> {
                    Column(horizontalAlignment=Alignment.CenterHorizontally){
                        Canvas(Modifier.fillMaxWidth(.68f).fillMaxHeight(.25f)){
                            val t=time.value
                            for(i in 0..22){
                                val x=size.width*i/22
                                val pulse=abs(sin(min(t,.85f)*22+i*1.6f))
                                val h=size.height*(.08f+.39f*pulse*sin(i*PI.toFloat()/22))
                                drawLine(DF.Primary,Offset(x,center.y-h),Offset(x,center.y+h),3.dp.toPx(),StrokeCap.Round)
                            }
                        }
                        Text("Pane e latte",fontFamily=Hand,fontSize=32.sp,color=DF.Text,
                            modifier=Modifier.drawWithContent {
                                clipRect(right=size.width*min(1f,time.value*1.3f)){this@drawWithContent.drawContent()}
                            })
                    }
                }
                1 -> Sketch(time)
                else -> Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Text("La spesa",fontFamily=Hand,fontSize=26.sp,color=DF.Muted)
                    Text("Pane e latte",fontFamily=Hand,fontSize=30.sp,color=DF.Text,
                        modifier=Modifier.drawBehind {
                            val f=((time.value-.3f)*2).coerceIn(0f,1f)
                            drawRect(DF.PrimaryStrong.copy(.4f),Offset(0f,size.height*.52f),Size(size.width*f,size.height*.32f))
                        })
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).size(56.dp)
            .then(if(page==0)Modifier.background(DF.Error,CircleShape) else Modifier.background(Gold,CircleShape)),
            contentAlignment=Alignment.Center){
            val symbol=when(page){
                0 -> if(time.value<.85f)Icons.Rounded.Mic else Icons.Rounded.Stop
                1 -> Icons.Rounded.Edit
                else -> Icons.Rounded.Search
            }
            Icon(symbol,null,tint=DF.OnPrimary,modifier=Modifier.size(28.dp))
        }
    }
}

@Composable
private fun Sketch(time:Animatable<Float,AnimationVector1D>){
    Canvas(Modifier.fillMaxSize(.78f)){
        val w=size.width;val h=size.height
        val path=Path().apply {
            moveTo(.04f*w,.84f*h)
            cubicTo(.19f*w,.69f*h,.32f*w,.12f*h,.39f*w,.26f*h)
            lineTo(.68f*w,.84f*h)
            lineTo(.45f*w,.84f*h)
            lineTo(.72f*w,.43f*h)
            lineTo(.95f*w,.84f*h)
            quadraticTo(.52f*w,.88f*h,.04f*w,.84f*h)
        }
        val measure=PathMeasure().apply { setPath(path,false) }
        val distance=measure.length*min(1f,time.value*1.25f)
        val ink=Path()
        measure.getSegment(0f,distance,ink)
        drawPath(ink,DF.Primary,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
        if(time.value<.8f)drawCircle(DF.Text,5.dp.toPx(),measure.getPosition(distance))
        drawCircle(DF.PrimaryStrong,h*.125f*((time.value-.78f)*5).coerceIn(0f,1f),Offset(.66f*w,.21f*h))
    }
}
