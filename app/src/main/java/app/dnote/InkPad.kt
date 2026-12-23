package app.dnote

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** I tre inchiostri come sono scritti nel database: non cambiarli, le note salvate li usano. */
internal const val BLUE=0xFF244592.toInt()
internal const val BLACK=0xFF202F38.toInt()
internal const val RED=0xFFAA4234.toInt()

/** Colore a schermo sul foglio scuro: gli inchiostri salvati sono scuri e non si leggerebbero. */
internal fun shown(color:Int)=when(color){
    BLUE -> 0xFFFFD84D.toInt()
    BLACK -> 0xFFFFFAF0.toInt()
    RED -> 0xFFFF9B85.toInt()
    else -> color
}

private fun trace(path: Path, points: FloatArray, w:Float, h:Float) {
    path.moveTo(points[0]*w,points[1]*h)
    var x=points[0]*w
    var y=points[1]*h
    for(i in 2 until points.size step 2){
        val nx=points[i]*w
        val ny=points[i+1]*h
        path.quadTo(x,y,(x+nx)/2,(y+ny)/2)
        x=nx; y=ny
    }
    path.lineTo(x+.01f,y)
}

internal fun drawInk(canvas:Canvas, sheet:Sheet, width:Float, height:Float, thickness:Float){
    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
        strokeWidth=thickness
    }
    val path=Path()
    for(stroke in sheet){
        path.rewind()
        trace(path,stroke.points,width,height)
        pen.color=shown(stroke.color)
        canvas.drawPath(path,pen)
    }
}

/** Draw directly on the native canvas. Compose only sees the completed stroke. */
class InkPad(context:Context):View(context){
    var onEdit:(Sheet)->Unit={}
    var color=Color.BLACK
    var erase=false
    var sheet:Sheet=emptyList()
        set(value){
            if(field===value)return
            field=value
            paths.keys.retainAll(value.toSet())
            invalidate()
        }
    private val paths=java.util.IdentityHashMap<Stroke,Path>()
    private var active=-1
    private var previous:Sheet=emptyList()
    private val samples=ArrayList<Float>()
    private val path=Path()
    private val density=resources.displayMetrics.density
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
        strokeWidth=2.6f*density
    }

    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        paths.clear()
    }

    override fun onDraw(canvas:Canvas){
        for(stroke in sheet){
            val cached=paths.getOrPut(stroke){
                Path().also { trace(it,stroke.points,width.toFloat(),height.toFloat()) }
            }
            pen.color=shown(stroke.color)
            canvas.drawPath(cached,pen)
        }
        if(active!=-1 && !erase){
            pen.color=shown(color)
            canvas.drawPath(path,pen)
        }
    }

    private fun sample(x:Float,y:Float){
        if(erase){
            val kept=sheet.filterNot { stroke ->
                val pts=stroke.points
                (0 until pts.size step 2).any { i ->
                    hypot(pts[i]*width-x,pts[i+1]*height-y)<density*14
                }
            }
            if(kept.size!=sheet.size)sheet=kept
            return
        }
        if(samples.isEmpty())path.moveTo(x,y)
        else {
            val px=samples[samples.size-2]*width
            val py=samples.last()*height
            if(hypot(x-px,y-py)<1f)return
            path.quadTo(px,py,(px+x)/2,(py+y)/2)
        }
        samples.add((x/width).coerceIn(0f,1f))
        samples.add((y/height).coerceIn(0f,1f))
    }

    override fun onTouchEvent(event:MotionEvent):Boolean {
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            parent.requestDisallowInterceptTouchEvent(true)
            active=event.getPointerId(0)
            previous=sheet
            samples.clear(); path.rewind()
        }
        if(event.actionMasked==MotionEvent.ACTION_CANCEL){
            if(active!=-1)sheet=previous
            active=-1; invalidate()
            return true
        }
        val index=event.findPointerIndex(active)
        if(index<0)return true
        for(i in 0 until event.historySize)sample(event.getHistoricalX(index,i),event.getHistoricalY(index,i))
        sample(event.getX(index),event.getY(index))
        if(event.actionMasked==MotionEvent.ACTION_UP ||
            (event.actionMasked==MotionEvent.ACTION_POINTER_UP && event.actionIndex==index)){
            active=-1
            if(!erase)sheet=sheet+Stroke(color,samples.toFloatArray())
            if(sheet!==previous)onEdit(sheet)
            previous=emptyList()
            parent.requestDisallowInterceptTouchEvent(false)
        }
        invalidate()
        return true
    }
}
