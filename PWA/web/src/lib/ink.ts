import { shown, type Sheet } from '../../../shared/notes.ts'

/** A stroke as SVG path commands: a curve through the middle of every two points (InkPad.kt trace). */
export function trace(points: number[], w: number, h: number): string {
  let x = points[0] * w
  let y = points[1] * h
  let d = `M${x} ${y}`
  for (let i = 2; i < points.length; i += 2) {
    const nx = points[i] * w
    const ny = points[i + 1] * h
    d += `Q${x} ${y} ${(x + nx) / 2} ${(y + ny) / 2}`
    x = nx
    y = ny
  }
  return `${d}L${x + 0.01} ${y}`
}

export function pen(ctx: CanvasRenderingContext2D, width: number) {
  ctx.lineWidth = width
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
}

export function paint(ctx: CanvasRenderingContext2D, sheet: Sheet, w: number, h: number, width: number) {
  pen(ctx, width)
  for (const s of sheet) {
    ctx.strokeStyle = shown(s.color)
    ctx.stroke(new Path2D(trace(s.points, w, h)))
  }
}
