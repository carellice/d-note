import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { motion, useAnimationControls } from 'framer-motion'
import { useBack } from '../lib/back.ts'
import { easeFastOutSlowIn, tween } from '../components/motion.ts'
import { onFrame, still } from '../components/clock.ts'
import { Gap, GoldButton, Icon, Pill, useMedia } from '../components/ui.tsx'

const lessons = [
  ['Detta', 'Dalla voce al foglio', 'Tocca Detta e consenti il microfono. Quando leggi «In ascolto», parla in italiano. Premi il quadrato rosso per fermarti e tocca il testo per correggerlo.'],
  ['Scrivi', 'Segui il tuo dito', 'Tocca Scrivi e tieni il telefono in orizzontale. Disegna con il dito, cambia colore o usa la gomma. Con + aggiungi un foglio alla stessa nota.'],
  ['Il quaderno', 'Ritrova le tue idee', 'Le note si salvano da sole sul tuo server. Usa Voce e A mano per filtrarle, oppure tocca la lente per cercare una parola nelle note dettate.'],
]
const LAST = lessons.length - 1
const GAP = 20

/** First opening, and "Rivedi la guida" (Introduction.kt). */
export function Guide({ finish }: { finish: () => void }) {
  const [page, setPage] = useState(0)
  const [settled, setSettled] = useState(0)
  const wide = useMedia('(min-width: 620px) and (orientation: landscape)')
  const box = useRef<HTMLDivElement>(null)
  const track = useAnimationControls()
  const go = (to: number) => {
    setPage(to)
    void track.start({ x: -to * (box.current!.clientWidth + GAP), transition: tween(390) }).then(() => setSettled(to))
  }
  useBack(true, () => (page > 0 ? go(page - 1) : finish()))
  // The page stays in its place when the window changes size.
  useLayoutEffect(() => {
    const o = new ResizeObserver(() => track.set({ x: -page * (box.current!.clientWidth + GAP) }))
    o.observe(box.current!)
    return () => o.disconnect()
  }, [page, track])
  return (
    <div className="fill column" style={{ maxWidth: 930, margin: '0 auto', padding: '0 20px' }}>
      <div className="row" style={{ height: wide ? 50 : 66, flexShrink: 0 }}>
        <div className="grow t-headline-m">D Note</div>
        {page < LAST && <GoldButton text="Salta" filled={false} dense onClick={finish} />}
      </div>
      <div ref={box} className="grow" style={{ overflow: 'clip', overflowClipMargin: 20 }}>
        <motion.div className="row" animate={track} style={{ height: '100%', gap: GAP, touchAction: 'pan-y' }} drag="x" dragDirectionLock dragMomentum={false}
          onDragEnd={(_, i) => go(Math.min(LAST, Math.max(0, page + (i.offset.x < -60 || i.velocity.x < -400 ? 1 : i.offset.x > 60 || i.velocity.x > 400 ? -1 : 0))))}>
          {lessons.map(([label, title, body], i) => (
            <div key={i} {...(i === page ? {} : { inert: '' })} className={`scroll ${wide ? 'row' : 'column'}`} style={{ width: '100%', height: '100%', flexShrink: 0, alignItems: 'center', justifyContent: 'safe center', padding: wide ? 0 : '10px 0' }}>
              <div className="center" style={{ width: '100%', flexShrink: wide ? 1 : 0 }}><Example page={i} play={settled === i} /></div>
              {!wide && <Gap h={18} />}
              <div className="column" style={{ width: '100%', maxWidth: 440, alignItems: 'center', textAlign: 'center', padding: wide ? 12 : 0 }}>
                <Pill text={label} />
                <Gap h={12} />
                <h1 className="t-display-s">{title}</h1>
                <Gap h={10} />
                <div className="t-body-l muted">{body}</div>
                {i === 0 && <div className="t-title-s" style={{ paddingTop: 12, color: 'var(--primary)' }}>L’audio resta sul dispositivo e non viene salvato.</div>}
              </div>
            </div>
          ))}
        </motion.div>
      </div>
      <div className="row" style={{ padding: '10px 0', justifyContent: 'space-between', flexShrink: 0 }}>
        {page > 0 ? <GoldButton text="Indietro" filled={false} style={{ width: 116 }} onClick={() => go(page - 1)} /> : <div style={{ width: 116 }} />}
        <div className="row" style={{ gap: 5 }} role="img" aria-label={`Passaggio ${page + 1} di ${lessons.length}`}>
          {lessons.map((_, i) => <div key={i} style={{ width: i === page ? 22 : 7, height: 7, borderRadius: 4, background: i === page ? 'var(--primary)' : 'var(--surface-higher)', transition: 'width 250ms ease-out' }} />)}
        </div>
        <GoldButton text={page === LAST ? 'Inizia' : 'Avanti'} style={{ width: 116 }} onClick={() => (page === LAST ? finish() : go(page + 1))} />
      </div>
    </div>
  )
}

/** 0 → 1 in 2.2 seconds, from the start every time the page arrives. */
function useProgress(play: boolean): number {
  const [t, setT] = useState(0)
  useEffect(() => {
    setT(play && still ? 1 : 0)
    if (!play || still) return
    let start = -1
    const stop = onFrame((now) => {
      if (start < 0) start = now
      const p = Math.min(1, (now - start) / 2200)
      setT(p)
      if (p === 1) stop()
    })
    return stop
  }, [play])
  return t
}

const clamp = (v: number) => Math.min(1, Math.max(0, v))

function Example({ page, play }: { page: number; play: boolean }) {
  const t = useProgress(play)
  const enter = easeFastOutSlowIn(Math.min(1, t * 4))
  const all = 'M4 84C19 69 32 12 39 26L68 84L45 84L72 43L95 84Q52 88 4 84'
  return (
    <div className="center" style={{ position: 'relative', width: '100%', maxWidth: 380, aspectRatio: '1.43' }} aria-hidden>
      {page === 2 && [2, 1].map((i) => (
        <div key={i} style={{
          position: 'absolute', width: '75%', height: '75%', borderRadius: 20, transform: `translateY(${-i * 5}px) rotate(${(i === 2 ? -10 : 10) * Math.min(1, t * 2)}deg)`,
          ...(i === 2 ? { background: 'var(--gold)' } : { background: 'var(--surface-higher)', border: '1px solid var(--line-strong)' }),
        }} />
      ))}
      <div className="card small center" style={{ position: 'relative', width: '83%', height: '73%', overflow: 'hidden', transform: `translateY(${(1 - enter) * 18}px) rotate(${page === 1 ? 2 : -2}deg) scale(${0.94 + 0.06 * enter})` }}>
        <svg className="fill" width="100%" height="100%" strokeWidth={1}>
          {[1, 2, 3, 4, 5, 6].map((i) => <line key={i} x1="0" x2="100%" y1={`${(i * 100) / 7}%`} y2={`${(i * 100) / 7}%`} stroke="var(--ruled)" />)}
          <line x1="10%" x2="10%" y1="0" y2="100%" stroke="var(--error)" strokeOpacity={0.28} />
        </svg>
        {page === 0 && (
          <div className="fill center column">
            <svg viewBox="0 0 100 100" preserveAspectRatio="none" style={{ width: '68%', height: '25%', overflow: 'visible' }} stroke="var(--primary)" strokeWidth={3} strokeLinecap="round">
              {Array.from({ length: 23 }, (_, i) => {
                const h = 100 * (0.08 + 0.39 * Math.abs(Math.sin(Math.min(t, 0.85) * 22 + i * 1.6)) * Math.sin((i * Math.PI) / 22))
                return <line key={i} x1={(100 * i) / 22} x2={(100 * i) / 22} y1={50 - h} y2={50 + h} vectorEffect="non-scaling-stroke" />
              })}
            </svg>
            <div style={{ font: '400 32px var(--hand)', clipPath: `inset(-10px ${(1 - Math.min(1, t * 1.3)) * 100}% -10px 0)` }}>Pane e latte</div>
          </div>
        )}
        {page === 1 && (
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" style={{ position: 'relative', width: '78%', height: '78%', overflow: 'visible' }}>
            <Drawn d={all} part={Math.min(1, t * 1.25)} tip={t < 0.8} />
            <Sun size={0.125 * clamp((t - 0.78) * 5)} />
          </svg>
        )}
        {page === 2 && (
          <div className="fill center column">
            <div className="muted" style={{ font: '400 26px var(--hand)' }}>La spesa</div>
            <div style={{ font: '400 30px var(--hand)', background: `linear-gradient(#ffb80066, #ffb80066) 0 76% / ${clamp((t - 0.3) * 2) * 100}% 32% no-repeat` }}>Pane e latte</div>
          </div>
        )}
      </div>
      <div className="center" style={{ position: 'absolute', bottom: 0, width: 56, height: 56, borderRadius: '50%', color: 'var(--on-primary)', background: page === 0 ? 'var(--error)' : 'var(--gold)' }}>
        <Icon name={page === 0 ? (t < 0.85 ? 'mic' : 'stop') : page === 1 ? 'edit' : 'search'} size={28} />
      </div>
    </div>
  )
}

/** The first [part] of a path in a stretched box: measured in its own units, because the pen keeps its width. */
function Drawn({ d, part, tip }: { d: string; part: number; tip: boolean }) {
  const path = useRef<SVGPathElement>(null)
  const [points, setPoints] = useState<{ x: number; y: number }[]>([])
  useLayoutEffect(() => {
    const p = path.current!
    const length = p.getTotalLength()
    setPoints(Array.from({ length: 121 }, (_, i) => p.getPointAtLength((length * i) / 120)))
  }, [d])
  const seen = points.slice(0, Math.max(1, Math.round(part * 120) + 1))
  const end = seen.at(-1)
  return (
    <>
      <path ref={path} d={d} fill="none" stroke="none" />
      {end && <polyline points={seen.map((p) => `${p.x},${p.y}`).join(' ')} fill="none" stroke="var(--primary)" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />}
      {end && tip && <line x1={end.x} x2={end.x} y1={end.y} y2={end.y} stroke="var(--text)" strokeWidth={10} strokeLinecap="round" vectorEffect="non-scaling-stroke" />}
    </>
  )
}

/** A dot of [size] times the height of the box, round although the box is stretched. */
function Sun({ size }: { size: number }) {
  const dot = useRef<SVGLineElement>(null)
  const [h, setH] = useState(0)
  useLayoutEffect(() => setH(dot.current!.ownerSVGElement!.clientHeight), [size])
  return <line ref={dot} x1={66} x2={66} y1={21} y2={21} stroke="var(--primary-strong)" strokeWidth={size * h * 2} strokeLinecap="round" vectorEffect="non-scaling-stroke" />
}
