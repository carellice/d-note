import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { BLACK, blank, BLUE, date, ink, RED, shown, type Note, type Sheet } from '../../../shared/notes.ts'
import { touch } from '../lib/orientation.ts'
import { share } from '../lib/share.ts'
import { back, change, remove, speak, useStore } from '../lib/store.ts'
import { spring } from '../components/motion.ts'
import { Chip, Confirm, Gap, GoldButton, Icon, PageHeader, Pill, Press, Tool, useMedia } from '../components/ui.tsx'
import { InkPad } from './InkPad.tsx'

export function Editor({ note }: { note: Note }) {
  const [confirm, setConfirm] = useState(false)
  const ask = () => setConfirm(true)
  return (
    <>
      {ink(note) ? <Sketch note={note} ask={ask} /> : <Voice note={note} ask={ask} />}
      <AnimatePresence>
        {confirm && <Confirm title="Eliminare la nota?" body="L’appunto verrà eliminato dal server e da tutti i tuoi dispositivi." action="Elimina" confirm={remove} dismiss={() => setConfirm(false)} />}
      </AnimatePresence>
    </>
  )
}

function Voice({ note, ask }: { note: Note; ask: () => void }) {
  const recording = useStore((s) => s.recording)
  const status = useStore((s) => s.status)
  const scroll = useRef<HTMLDivElement>(null)
  const area = useRef<HTMLTextAreaElement>(null)
  // The sheet grows with the text and scrolls with it; while dictating it follows the last words.
  useLayoutEffect(() => {
    const el = area.current!
    const fit = () => {
      const at = scroll.current!.scrollTop
      el.style.height = 'auto'
      el.style.height = `${el.scrollHeight}px`
      scroll.current!.scrollTop = recording ? scroll.current!.scrollHeight : at
    }
    fit()
    const o = new ResizeObserver(fit)
    o.observe(scroll.current!)
    return () => o.disconnect()
  }, [note.text, recording])
  const free = !blank(note) && !recording
  return (
    <div className="fill column" style={{ maxWidth: 760, margin: '0 auto' }}>
      <PageHeader name="Nota vocale" back={back}>
        <Tool icon="share" label="Condividi" disabled={!free} onClick={() => void share(note)} />
        <Tool icon="delete_outline" label="Elimina" disabled={!free} onClick={ask} />
        <GoldButton text="Fine" dense style={{ marginLeft: 6 }} onClick={back} />
      </PageHeader>
      <div className="grow card" style={{ margin: '8px 20px', overflow: 'hidden' }}>
        <div ref={scroll} className="scroll" style={{ height: '100%', padding: 22 }}>
          <Pill text={date(note.modified)} style={{ display: 'block', width: 'fit-content' }} />
          <Gap h={14} />
          <textarea ref={area} className="paper ruled" style={{ '--step': '42px' } as React.CSSProperties} rows={1} value={note.text} readOnly={recording}
            onChange={(e) => change({ ...note, text: e.target.value })} aria-label="Testo della nota" placeholder={recording ? 'Parla, ti ascolto…' : 'Detta o correggi qui…'} />
        </div>
      </div>
      <div className="dock row" style={{ margin: '4px 20px 12px', padding: '9px 11px 9px 19px', flexShrink: 0 }}>
        <div className="grow">
          <div className="t-title-m" role="status">{status || (blank(note) ? 'Tocca per dettare' : 'Tocca per aggiungere')}</div>
          <div className="t-body-s muted">Italiano · Sul dispositivo</div>
        </div>
        {recording && <Level />}
        <Press onClick={speak} scale={0.9} label={recording ? 'Ferma la dettatura' : 'Detta'} className="center" style={{ position: 'relative', width: 76, height: 76, flexShrink: 0 }}>
          {recording && <Halo />}
          <div className="center" style={{ position: 'relative', width: 60, height: 60, borderRadius: '50%', color: 'var(--on-primary)', background: recording ? 'var(--error)' : 'var(--gold)' }}>
            <Icon name={recording ? 'stop' : 'mic'} size={30} />
          </div>
        </Press>
      </div>
    </div>
  )
}

const smooth = spring()

/** Follows the voice: it shows at once whether the microphone hears. */
function Halo() {
  const level = useStore((s) => s.level)
  return (
    <motion.div initial={false} animate={{ scale: 1.04 + level * 0.2 }} transition={smooth}
      style={{ position: 'absolute', left: 7, top: 7, width: 62, height: 62, borderRadius: '50%', background: 'color-mix(in srgb, var(--error) 28%, transparent)' }} />
  )
}

function Level() {
  const level = useStore((s) => s.level)
  return (
    <svg width={56} height={40} aria-hidden style={{ marginLeft: 8, flexShrink: 0 }} stroke="var(--primary)" strokeWidth={3} strokeLinecap="round">
      {Array.from({ length: 8 }, (_, i) => {
        const k = Math.min(1, 0.07 + level * (0.3 + ((i * 7) % 5) * 0.15))
        const x = (56 * (i + 0.5)) / 8
        return <motion.line key={i} x1={x} x2={x} initial={false} animate={{ y1: 20 * (1 - k), y2: 20 * (1 + k) }} transition={smooth} />
      })}
    </svg>
  )
}

const inks = [[BLUE, 'Oro'], [BLACK, 'Avorio'], [RED, 'Corallo']] as const

function Sketch({ note, ask }: { note: Note; ask: () => void }) {
  const [page, setPage] = useState(note.sheets.length - 1)
  const [color, setColor] = useState<number>(BLUE)
  const [erase, setErase] = useState(false)
  // The steps of the page on screen: another page starts again.
  const [steps, setSteps] = useState<{ undo: Sheet[]; redo: Sheet[] }>({ undo: [], redo: [] })
  useEffect(() => setSteps({ undo: [], redo: [] }), [page])
  const portrait = useMedia('(orientation: portrait)')
  const strokes = note.sheets[page]
  const last = page === note.sheets.length - 1
  const replace = (sheet: Sheet) => change({ ...note, sheets: note.sheets.map((s, i) => (i === page ? sheet : s)) })
  const undo = () => {
    setSteps({ undo: steps.undo.slice(0, -1), redo: [...steps.redo, strokes] })
    replace(steps.undo.at(-1)!)
  }
  const redo = () => {
    setSteps({ undo: [...steps.undo, strokes], redo: steps.redo.slice(0, -1) })
    replace(steps.redo.at(-1)!)
  }
  return (
    <div className="fill column" style={{ alignItems: 'center' }}>
      <div className="row hscroll" style={{ maxWidth: '100%', padding: '4px 12px', flexShrink: 0 }}>
        <Tool icon="arrow_back" label="Fine" onClick={back} />
        <Tool icon="undo" label="Annulla" disabled={!steps.undo.length} onClick={undo} />
        <Tool icon="redo" label="Ripeti" disabled={!steps.redo.length} onClick={redo} />
        <Space w={10} />
        {inks.map(([c, name]) => {
          const active = color === c && !erase
          return (
            <Press key={c} label={name} selected={active} scale={0.88} className="center" onClick={() => { setColor(c); setErase(false) }}
              style={{ width: 44, height: 44, flexShrink: 0, borderRadius: '50%', border: `2px solid ${active ? shown(c) : 'transparent'}` }}>
              <motion.div className="center" initial={false} animate={{ width: active ? 30 : 22, height: active ? 30 : 22 }} transition={spring(0.42, 380)} style={{ borderRadius: '50%', background: shown(c), color: 'var(--on-primary)' }}>
                {active && <Icon name="check" size={18} />}
              </motion.div>
            </Press>
          )
        })}
        <Space w={8} />
        <Chip text="Gomma" selected={erase} onClick={() => setErase(!erase)} />
        <Space w={10} />
        <Tool icon="keyboard_arrow_left" label="Precedente" disabled={page === 0} onClick={() => setPage(page - 1)} />
        <span className="t-label-l muted" style={{ padding: '0 4px' }}>{page + 1}/{note.sheets.length}</span>
        <Tool icon={last ? 'add' : 'keyboard_arrow_right'} label={last ? 'Nuovo foglio' : 'Successivo'} disabled={last && !strokes.length}
          onClick={() => { if (last) change({ ...note, sheets: [...note.sheets, []] }); setPage(page + 1) }} />
        <Space w={10} />
        <Tool icon="share" label="Condividi" disabled={blank(note)} onClick={() => void share(note)} />
        <Tool icon="delete_outline" label="Elimina" disabled={blank(note)} onClick={ask} />
      </div>
      <div className="grow center" style={{ width: '100%', padding: '0 12px 10px', containerType: 'size' }}>
        {touch && portrait ? (
          <div className="card center column fill" style={{ position: 'relative', width: '100%', height: '100%', padding: 24, textAlign: 'center' }}>
            <Icon name="screen_rotation" size={40} color="var(--primary)" />
            <div className="t-title-l" style={{ paddingTop: 14 }}>Ruota il dispositivo in orizzontale</div>
          </div>
        ) : (
          // Never taller than half its width: the sheets are 2:1 in the notebook, a square one would come out squashed.
          <div className="card" style={{ width: '100%', height: 'min(100%, 50cqw)', overflow: 'hidden' }}>
            <div className="sheet ruled" style={{ '--step': '42px' } as React.CSSProperties}>
              {!strokes.length && <div className="fill center" style={{ font: '400 34px var(--hand)', color: 'color-mix(in srgb, var(--muted) 60%, transparent)' }}>{touch ? 'Scrivi qui col dito' : 'Scrivi qui'}</div>}
              <InkPad key={page} sheet={strokes} color={color} erase={erase} onEdit={(sheet) => {
                setSteps({ undo: [...steps.undo.slice(-49), strokes], redo: [] })
                replace(sheet)
              }} />
            </div>
          </div>
        )}
      </div>
    </div>
  )
}

const Space = ({ w }: { w: number }) => <div style={{ width: w, flexShrink: 0 }} />
