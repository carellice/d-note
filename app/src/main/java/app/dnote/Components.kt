package app.dnote

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlin.math.*

val Gold=Brush.linearGradient(listOf(DF.Primary,lerp(DF.Primary,DF.PrimaryStrong,.35f)))
private val CardFill=Brush.verticalGradient(listOf(DF.SurfaceHigh,DF.Surface))

/** Click a molla del design system: si comprime e rimbalza, senza ripple. */
@Composable fun Modifier.press(scale:Float=.94f,enabled:Boolean=true,action:()->Unit):Modifier {
    val source=remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val size by animateFloatAsState(if(down)scale else 1f,
        spring(if(down)1f else .42f,if(down)900f else 380f),label="Pressione")
    return graphicsLayer { scaleX=size;scaleY=size }
        .clickable(source,null,enabled,role=Role.Button,onClick=action)
}

/** Entrata a cascata. Con [play] falso l'elemento è subito al suo posto. */
@Composable fun Modifier.reveal(index:Int,play:Boolean=true):Modifier {
    val p=remember { Animatable(if(play)0f else 1f) }
    LaunchedEffect(Unit){
        // delay() ignora la scala animazioni di Android: con le animazioni spente non si aspetta.
        if(coroutineContext[MotionDurationScale]?.scaleFactor!=0f)delay(index.coerceAtMost(10)*55L)
        p.animateTo(1f,tween(620,easing=Motion.Letter))
    }
    return graphicsLayer {
        alpha=p.value
        translationY=(1-p.value)*42.dp.toPx()
        scaleX=.94f+.06f*p.value;scaleY=scaleX
    }
}

fun Modifier.card(radius:Dp=26.dp)=RoundedCornerShape(radius).let {
    clip(it).background(CardFill).border(1.dp,DF.Line,it)
}

/** Sottolineatura d'oro disegnata a mano sotto la parola chiave di un titolo. */
@Composable fun Modifier.underlined():Modifier {
    val p=remember { Animatable(0f) }
    LaunchedEffect(Unit){p.animateTo(1f,tween(900,easing=Motion.Reveal))}
    return drawBehind {
        val path=Path().apply {
            moveTo(0f,size.height)
            for(i in 1..(24*p.value).toInt()){
                val f=i/24f
                lineTo(size.width*f,size.height+sin(f*PI.toFloat()*2.2f)*3.dp.toPx()-f*4.dp.toPx())
            }
        }
        drawPath(path,DF.PrimaryStrong,style=Stroke(3.5.dp.toPx(),cap=StrokeCap.Round))
    }
}

@Composable fun FitText(text:String,style:TextStyle,color:Color,modifier:Modifier=Modifier)=
    Text(text,modifier,color=color,style=style,maxLines=1,softWrap=false,
        autoSize=TextAutoSize.StepBased(8.sp,style.fontSize,.5.sp))

@Composable fun GoldButton(text:String,modifier:Modifier=Modifier,icon:ImageVector?=null,filled:Boolean=true,
                           dense:Boolean=false,enabled:Boolean=true,danger:Boolean=false,action:()->Unit){
    val shape=RoundedCornerShape(if(dense)14.dp else 18.dp)
    val color=if(filled)DF.OnPrimary else DF.Text
    Row(modifier.alpha(if(enabled)1f else .5f).press(.95f,enabled,action)
        .heightIn(min=if(dense)44.dp else 50.dp).clip(shape)
        .then(when {
            danger -> Modifier.background(DF.Error)
            filled -> Modifier.background(Gold)
            else -> Modifier.background(DF.Surface).border(1.dp,DF.LineStrong,shape)
        }).padding(horizontal=if(dense)14.dp else 18.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        if(icon!=null){
            Icon(icon,null,Modifier.size(20.dp),tint=color)
            Spacer(Modifier.width(8.dp))
        }
        FitText(text,MaterialTheme.typography.labelLarge.copy(fontSize=if(dense)14.sp else 15.sp),color)
    }
}

@Composable fun DfChip(text:String,selected:Boolean,modifier:Modifier=Modifier,icon:ImageVector?=null,action:()->Unit){
    val bg by animateColorAsState(if(selected)DF.Primary else DF.Surface,tween(260),label="Fondo")
    val fg by animateColorAsState(if(selected)DF.OnPrimary else DF.Text,tween(260),label="Testo")
    Row(modifier.semantics { this.selected=selected }.press(.92f,action=action).heightIn(min=42.dp).clip(CircleShape)
        .background(bg).border(1.dp,if(selected)DF.Primary else DF.Line,CircleShape).padding(horizontal=16.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        if(icon!=null)Icon(icon,null,Modifier.size(16.dp),tint=fg)
        Text(text,style=MaterialTheme.typography.labelLarge,color=fg,maxLines=1)
    }
}

@Composable fun Pill(text:String,modifier:Modifier=Modifier,color:Color=DF.Primary)=
    Text(text,modifier.clip(CircleShape).background(color.copy(.14f)).border(1.dp,color.copy(.32f),CircleShape)
        .padding(horizontal=9.dp,vertical=3.dp),style=MaterialTheme.typography.labelSmall,color=color,maxLines=1)

/** Tasto tondo con sola icona. */
@Composable fun Tool(image:ImageVector,label:String,action:()->Unit,enabled:Boolean=true,tint:Color=DF.Text){
    Box(Modifier.size(48.dp).press(.88f,enabled,action),contentAlignment=Alignment.Center){
        Box(Modifier.size(42.dp).clip(CircleShape).background(DF.Surface).border(1.dp,DF.Line,CircleShape),
            contentAlignment=Alignment.Center){
            Icon(image,label,Modifier.size(21.dp),tint=if(enabled)tint else DF.Muted.copy(.35f))
        }
    }
}

@Composable fun PageHeader(name:String,back:()->Unit,actions:@Composable RowScope.()->Unit={}){
    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
        Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Indietro",back)
        Text(name,Modifier.weight(1f).padding(start=8.dp).semantics { heading() },
            style=MaterialTheme.typography.titleLarge,color=DF.Text,maxLines=1)
        actions()
    }
}

@Composable fun DfField(value:String,change:(String)->Unit,hint:String,modifier:Modifier=Modifier,
                        keys:KeyboardOptions=KeyboardOptions.Default,hidden:Boolean=false,end:@Composable ()->Unit={}){
    val source=remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if(focused)DF.Primary else DF.LineStrong,tween(260),label="Bordo")
    BasicTextField(value,change,modifier,singleLine=true,interactionSource=source,cursorBrush=SolidColor(DF.Primary),
        keyboardOptions=keys,visualTransformation=if(hidden)PasswordVisualTransformation() else VisualTransformation.None,
        textStyle=MaterialTheme.typography.bodyLarge.copy(color=DF.Text),decorationBox={ field ->
            Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clip(RoundedCornerShape(16.dp)).background(DF.Bg)
                .border(1.dp,edge,RoundedCornerShape(16.dp)).padding(start=16.dp,end=4.dp),
                verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){
                    if(value.isEmpty())Text(hint,style=MaterialTheme.typography.bodyLarge,color=DF.Muted)
                    field()
                }
                end()
            }
        })
}

@Composable fun Confirm(title:String,body:String,action:String,confirm:()->Unit,dismiss:()->Unit){
    Dialog(dismiss){
        Column(Modifier.widthIn(max=420.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(DF.BgElevated)
            .border(1.dp,DF.LineStrong,RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(22.dp)){
            Text(title,style=MaterialTheme.typography.headlineSmall,color=DF.Text)
            Spacer(Modifier.height(8.dp))
            Text(body,style=MaterialTheme.typography.bodyMedium,color=DF.Muted)
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                GoldButton("Annulla",Modifier.weight(1f),filled=false,action=dismiss)
                GoldButton(action,Modifier.weight(1f),danger=true,action=confirm)
            }
        }
    }
}

fun Modifier.ruled(step:Dp)=drawBehind {
    var y=step.toPx()
    while(y<size.height){
        drawLine(DF.Primary.copy(.12f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
        y+=step.toPx()
    }
}

private class Dust(val x:Float,val y:Float,val speed:Int,val radius:Float)
private val dust=kotlin.random.Random(7).let { r -> List(34){ Dust(r.nextFloat(),r.nextFloat(),1+r.nextInt(2),.6f+r.nextFloat()*1.8f) } }

/** Fondale: tre nebulose d'oro che derivano in 32 secondi e pulviscolo che sale. */
@Composable fun Aurora(){
    val time by rememberInfiniteTransition(label="Aurora").animateFloat(0f,1f,
        infiniteRepeatable(tween(32_000,easing=LinearEasing)),label="Deriva")
    Canvas(Modifier.fillMaxSize()){
        val a=time*2*PI.toFloat(); val w=size.width; val h=size.height
        fun cloud(x:Float,y:Float,radius:Float,color:Long){
            val at=Offset(w*x,h*y)
            drawCircle(Brush.radialGradient(listOf(Color(color),Color.Transparent),at,radius),radius,at)
        }
        cloud(.18f+.14f*cos(a),.06f+.02f*sin(a*2),w*.95f,0x38FFB800)
        cloud(.95f+.08f*sin(a),.38f+.05f*cos(a),w*.75f,0x24FFD84D)
        cloud(.35f+.2f*sin(a+1.3f),.92f+.04f*sin(a*3),w*1.05f,0x1F8A5A00)
        dust.forEach {
            // Velocità intera: a fine giro ogni granello torna dov'era e il ciclo non si vede.
            val y=(it.y-time*it.speed).mod(1f)
            val shine=.5f+.5f*sin(a*6*it.speed+it.x*20)
            drawCircle(DF.Secondary.copy((.08f+.28f*shine*(1-y*.6f))*min(1f,min(y,1-y)*12)),it.radius*density,
                Offset(w*it.x+14f*sin(a*2+it.y*9),h*y))
        }
    }
}
