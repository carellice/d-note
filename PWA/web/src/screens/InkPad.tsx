import { useEffect, useRef } from 'react'
import { shown, type Sheet, type Stroke } from '../../../shared/notes.ts'
import { pen, trace } from '../lib/ink.ts'

/** Draws straight on the canvas (InkPad.kt): React only sees the finished stroke. */
export function InkPad(props: { sheet: Sheet; color: number; erase: boolean; onEdit: (sheet: Sheet) => void }) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const latest = useRef(props)
  latest.current = props
  const redraw = useRef(() => {})

  useEffect(() => {
    const el = canvas.current!
    const ctx = el.getContext('2d')!
    let paths = new WeakMap<Stroke, Path2D>()
    let w = 0
    let h = 0
    let active = -1
    let sheet: Sheet = [] // while erasing, the one on screen
    let samples: number[] = []
    let frame = 0

    const draw = () => {
      frame = 0
      const dpr = window.devicePixelRatio || 1
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
      ctx.clearRect(0, 0, w, h)
      pen(ctx, 2.6)
      for (const s of active === -1 ? latest.current.sheet : sheet) {
        let path = paths.get(s)
        if (!path) paths.set(s, (path = new Path2D(trace(s.points, w, h))))
        ctx.strokeStyle = shown(s.color)
        ctx.stroke(path)
      }
      if (active !== -1 && samples.length) {
        ctx.strokeStyle = shown(latest.current.color)
        ctx.stroke(new Path2D(trace(samples, w, h)))
      }
    }
    const later = () => { if (!frame) frame = requestAnimationFrame(draw) }
    redraw.current = later

    const ro = new ResizeObserver(() => {
      const dpr = window.devicePixelRatio || 1
      w = el.clientWidth
      h = el.clientHeight
      el.width = Math.round(w * dpr)
      el.height = Math.round(h * dpr)
      paths = new WeakMap()
      draw()
    })
    ro.observe(el)

    const sample = (e: PointerEvent) => {
      const box = el.getBoundingClientRect()
      const x = e.clientX - box.left
      const y = e.clientY - box.top
      if (latest.current.erase) {
        const kept = sheet.filter((s) => {
          for (let i = 0; i < s.points.length; i += 2) if (Math.hypot(s.points[i] * w - x, s.points[i + 1] * h - y) < 14) return false
          return true
        })
        if (kept.length !== sheet.length) sheet = kept
        return
      }
      if (samples.length && Math.hypot(x - samples.at(-2)! * w, y - samples.at(-1)! * h) < 0.4) return
      samples.push(Math.min(1, Math.max(0, x / w)), Math.min(1, Math.max(0, y / h)))
    }
    const down = (e: PointerEvent) => {
      if (active !== -1 || e.button !== 0) return
      e.preventDefault()
      el.setPointerCapture(e.pointerId)
      active = e.pointerId
      sheet = latest.current.sheet
      samples = []
      sample(e)
      later()
    }
    const move = (e: PointerEvent) => {
      if (e.pointerId !== active) return
      const all = e.getCoalescedEvents?.() ?? []
      for (const p of all.length ? all : [e]) sample(p)
      later()
    }
    const up = (e: PointerEvent) => {
      if (e.pointerId !== active) return
      const { erase, color, onEdit } = latest.current
      const before = latest.current.sheet
      const after = erase ? sheet : [...before, { color, points: samples }]
      active = -1
      samples = []
      if (after !== before) onEdit(after)
      later()
    }
    // The system took the gesture: nothing happened.
    const cancel = (e: PointerEvent) => {
      if (e.pointerId !== active) return
      active = -1
      samples = []
      later()
    }
    el.addEventListener('pointerdown', down)
    el.addEventListener('pointermove', move)
    el.addEventListener('pointerup', up)
    el.addEventListener('pointercancel', cancel)
    return () => { // the listeners go away with the element
      ro.disconnect()
      cancelAnimationFrame(frame)
    }
  }, [])
  useEffect(() => redraw.current(), [props.sheet])
  return <canvas ref={canvas} aria-label="Foglio da disegno" />
}
