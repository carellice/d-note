import { useEffect, useRef } from 'react'
import { KotlinRandom } from '../lib/kotlinRandom.ts'
import { onFrame, still } from './clock.ts'
import { PX } from './motion.ts'

// The same specks as on the phone: kotlin.random.Random(7), in the order the app draws them.
const random = new KotlinRandom(7)
const dust = Array.from({ length: 34 }, () => ({ x: random.nextFloat(), y: random.nextFloat(), speed: 1 + random.nextIntBetween(2), r: 0.6 + random.nextFloat() * 1.8 }))

/** Background: three golden nebulas that drift in 32 seconds, and dust that rises (Components.kt Aurora). */
export function Aurora() {
  const canvas = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    const el = canvas.current!
    const ctx = el.getContext('2d')!
    const draw = (now: number) => {
      const dpr = window.devicePixelRatio || 1
      const w = el.clientWidth
      const h = el.clientHeight
      if (!w || !h) return
      if (el.width !== Math.round(w * dpr) || el.height !== Math.round(h * dpr)) {
        el.width = Math.round(w * dpr)
        el.height = Math.round(h * dpr)
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
      const time = (now % 32000) / 32000
      const a = time * 2 * Math.PI
      ctx.globalAlpha = 1
      ctx.fillStyle = '#050505'
      ctx.fillRect(0, 0, w, h)
      const cloud = (x: number, y: number, r: number, rgb: string, alpha: number) => {
        const g = ctx.createRadialGradient(w * x, h * y, 0, w * x, h * y, r)
        g.addColorStop(0, `rgba(${rgb},${alpha / 255})`)
        g.addColorStop(1, `rgba(${rgb},0)`)
        ctx.fillStyle = g
        ctx.fillRect(w * x - r, h * y - r, r * 2, r * 2)
      }
      cloud(0.18 + 0.14 * Math.cos(a), 0.06 + 0.02 * Math.sin(a * 2), w * 0.95, '255,184,0', 0x38)
      cloud(0.95 + 0.08 * Math.sin(a), 0.38 + 0.05 * Math.cos(a), w * 0.75, '255,216,77', 0x24)
      cloud(0.35 + 0.2 * Math.sin(a + 1.3), 0.92 + 0.04 * Math.sin(a * 3), w * 1.05, '138,90,0', 0x1f)
      ctx.fillStyle = '#fff0ad'
      for (const d of dust) {
        // Whole speed: at the end of the loop every speck is back where it was.
        const y = (d.y - time * d.speed + 2) % 1
        const shine = 0.5 + 0.5 * Math.sin(a * 6 * d.speed + d.x * 20)
        ctx.globalAlpha = (0.08 + 0.28 * shine * (1 - y * 0.6)) * Math.min(1, Math.min(y, 1 - y) * 12)
        ctx.beginPath()
        ctx.arc(w * d.x + 14 * PX * Math.sin(a * 2 + d.y * 9), h * y, d.r, 0, Math.PI * 2)
        ctx.fill()
      }
    }
    if (!still) return onFrame(draw)
    const ro = new ResizeObserver(() => draw(0))
    ro.observe(el)
    return () => ro.disconnect()
  }, [])
  return <canvas ref={canvas} className="fill" style={{ display: 'block', width: '100%', height: '100%' }} aria-hidden />
}
