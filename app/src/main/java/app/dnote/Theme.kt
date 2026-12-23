package app.dnote

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*

/** Token del design system Dueffe (DS.md di dueffe-home): fondo quasi nero, superfici calde, avorio e oro. */
object DF {
    val Bg=Color(0xFF050505)
    val BgElevated=Color(0xFF0B0A08)
    val Surface=Color(0xFF11100D)
    val SurfaceHigh=Color(0xFF1A1711)
    val SurfaceHigher=Color(0xFF242016)
    val Text=Color(0xFFFFFAF0)
    val Muted=Color(0xFFB8AA8D)
    val Line=Color(0x29FFDC80)
    val LineStrong=Color(0x57FFD84D)
    val Primary=Color(0xFFFFD84D)
    val PrimaryStrong=Color(0xFFFFB800)
    val Secondary=Color(0xFFFFF0AD)
    val OnPrimary=Color(0xFF161006)
    val Error=Color(0xFFFF9B85)
}

object Motion {
    val Reveal=CubicBezierEasing(.22f,.78f,.16f,1f)
    val Letter=CubicBezierEasing(.16f,.86f,.24f,1f)
    val Standard=CubicBezierEasing(.4f,0f,.2f,1f)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(file:Int,vararg weights:Int)=FontFamily(weights.map {
    Font(file,FontWeight(it),variationSettings=FontVariation.Settings(FontVariation.weight(it)))
})
private val Display=variable(R.font.bricolage,600,700,800)
private val Body=variable(R.font.inter,400,500,600)
/** La grafia degli appunti: solo per il contenuto delle note, mai per l'interfaccia. */
val Hand=FontFamily(Font(R.font.caveat))

private fun style(family:FontFamily,weight:Int,size:Int,line:Int,spacing:Double=0.0)=
    TextStyle(fontFamily=family,fontWeight=FontWeight(weight),fontSize=size.sp,lineHeight=line.sp,letterSpacing=spacing.em)

private val type=Typography(
    displayLarge=style(Display,800,48,48,-.035),
    displayMedium=style(Display,800,38,40,-.03),
    displaySmall=style(Display,700,30,34,-.02),
    headlineMedium=style(Display,700,26,30,-.02),
    headlineSmall=style(Display,700,22,26,-.01),
    titleLarge=style(Display,600,20,24),
    titleMedium=style(Display,600,16,20),
    titleSmall=style(Body,600,14,18),
    bodyLarge=style(Body,400,16,24),
    bodyMedium=style(Body,400,14,20),
    bodySmall=style(Body,400,12,16),
    labelLarge=style(Body,600,14,18),
    labelMedium=style(Body,600,12,16),
    labelSmall=style(Body,500,11,14,.04),
)

@Composable fun DNoteTheme(content:@Composable ()->Unit)=MaterialTheme(
    colorScheme=darkColorScheme(primary=DF.Primary,onPrimary=DF.OnPrimary,background=DF.Bg,onBackground=DF.Text,
        surface=DF.Bg,onSurface=DF.Text,onSurfaceVariant=DF.Muted,surfaceContainerHigh=DF.SurfaceHigh,
        outline=DF.LineStrong,outlineVariant=DF.Line,error=DF.Error),
    typography=type,content=content)
