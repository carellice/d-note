import { useEffect, useMemo, useRef, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { date, ink, shown, type Note } from '../../../shared/notes.ts'
import { useBack } from '../lib/back.ts'
import { trace } from '../lib/ink.ts'
import { dictate, draw, edit, set, useStore } from '../lib/store.ts'
import { onFrame } from '../components/clock.ts'
import { enterDefault, spring, Stiffness, tween } from '../components/motion.ts'
import { Chip, Field, Gap, Icon, Pill, Press, Reveal, Tool, Underlined, useMedia } from '../components/ui.tsx'

export function Home() {
  const notes = useStore((s) => s.notes)
  const problem = useStore((s) => s.problem)
  const pending = useStore((s) => s.pending)
  const offline = useStore((s) => s.offline)
  const [query, setQuery] = useState('')
  const [search, setSearch] = useState(false)
  const [filter, setFilter] = useState(0)
  // The cascade is only for the opening: the notes that arrive later are already in their place.
  const [arriving, setArriving] = useState(true)
  useEffect(() => { const id = setTimeout(() => setArriving(false), 700); return () => clearTimeout(id) }, [])
  const compact = useMedia('(max-height: 429px)')

  // The two actions stay within the reach of the thumb once the big cards leave the screen.
  const [dock, setDock] = useState(false)
  const capture = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (search) return
    const o = new IntersectionObserver(([e]) => setDock(!e.isIntersecting))
    o.observe(capture.current!)
    return () => o.disconnect()
  }, [search])

  const close = () => { setQuery(''); setSearch(false) }
  useBack(search, close)
  const q = query.trim().toLowerCase()
  const list = notes.filter((n) => (filter === 0 || ink(n) === (filter === 2)) && n.text.toLowerCase().includes(q))
  const warning = problem || (offline ? `Server non raggiungibile. ${pending ? 'Gli appunti nuovi restano qui e partono appena torna.' : 'Vedi la copia di questo browser.'}` : '')
  return (
    <div className={`fill column ${compact ? 'compact' : ''}`} style={{ maxWidth: 930, margin: '0 auto' }}>
      <div className="row" style={{ height: compact ? 60 : 82, padding: '0 14px 0 20px', flexShrink: 0 }}>
        <h1 className={`grow ${compact ? 't-display-s' : 't-display-m'}`} aria-label="D Note">D <Underlined>Note</Underlined></h1>
        <Tool icon="search" label="Cerca" color={search ? 'var(--primary)' : undefined} onClick={() => (search ? close() : setSearch(true))} />
        <Tool icon="settings" label="Impostazioni" onClick={() => set({ settings: true })} />
      </div>
      <AnimatePresence initial={false}>
        {search && (
          <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} transition={enterDefault} style={{ overflow: 'hidden', flexShrink: 0 }}>
            <div style={{ padding: '6px 20px' }}>
              <Field value={query} onChange={setQuery} placeholder="Cerca nelle note vocali" autoFocus enterKeyHint="search" end={<Tool icon="close" label="Chiudi ricerca" onClick={close} />} />
            </div>
          </motion.div>
        )}
      </AnimatePresence>
      <div className="grow scroll notes">
        {warning && (
          <div className="card small row" role="alert" style={{ padding: 16, marginBottom: 12 }}>
            <Icon name="error_outline" color="var(--error)" />
            <div className="t-body-m" style={{ paddingLeft: 12, color: 'var(--error)' }}>{warning}</div>
          </div>
        )}
        {!search && (
          <div ref={capture} className="row" style={{ gap: 12 }}>
            <Reveal index={0} play={arriving} style={{ flex: 1, minWidth: 0 }}><Capture voice compact={compact} /></Reveal>
            <Reveal index={1} play={arriving} style={{ flex: 1, minWidth: 0 }}><Capture compact={compact} /></Reveal>
          </div>
        )}
        {notes.length > 0 && (
          <Reveal index={2} play={arriving} style={{ paddingTop: (search ? 0 : 12) + (compact ? 4 : 14), paddingBottom: 16 }}>
            <h2 className="t-headline-s">I tuoi appunti</h2>
            <div className="t-body-m muted">{list.length === 1 ? '1 nota sul server' : `${list.length} note sul server`}{pending > 0 && ` · ${pending} da inviare`}</div>
            <div className="row hscroll" style={{ gap: 8, paddingTop: 12 }}>
              <Chip text="Tutte" selected={filter === 0} onClick={() => setFilter(0)} />
              <Chip text="Voce" icon="mic" selected={filter === 1} onClick={() => setFilter(1)} />
              <Chip text="A mano" icon="edit" selected={filter === 2} onClick={() => setFilter(2)} />
            </div>
          </Reveal>
        )}
        {list.length === 0 && <Reveal index={3} play={arriving}><Empty first={notes.length === 0} /></Reveal>}
        <div className="grid">
          <AnimatePresence initial={false} mode="popLayout">
            {list.map((n, i) => (
              <motion.div key={n.id} layout="position" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={spring(1, Stiffness.MediumLow)}>
                <Reveal index={3 + i} play={arriving}><Card note={n} /></Reveal>
              </motion.div>
            ))}
          </AnimatePresence>
        </div>
      </div>
      <AnimatePresence>
        {dock && !search && (
          <motion.div initial={{ y: '100%', opacity: 0 }} animate={{ y: 0, opacity: 1, transition: { y: spring(0.7, 380), opacity: enterDefault } }}
            exit={{ y: '100%', opacity: 0, transition: tween(220) }} style={{ position: 'absolute', left: 0, right: 0, bottom: 0, padding: '12px 22px', pointerEvents: 'none' }}>
            <div className="dock row" style={{ maxWidth: 460, height: 68, margin: '0 auto', padding: 5, gap: 6, pointerEvents: 'auto' }}>
              <DockItem text="Detta" icon="mic" gold onClick={dictate} />
              <DockItem text="Scrivi" icon="edit" onClick={draw} />
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

function DockItem({ text, icon, gold, onClick }: { text: string; icon: 'mic' | 'edit'; gold?: boolean; onClick: () => void }) {
  return (
    <Press onClick={onClick} scale={0.95} className="center t-label-l" style={{ flex: 1, height: '100%', gap: 8, fontSize: 15, borderRadius: 22, ...(gold ? { background: 'var(--gold)', color: 'var(--on-primary)' } : {}) }}>
      <Icon name={icon} size={22} />{text}
    </Press>
  )
}

function Capture({ voice, compact }: { voice?: boolean; compact: boolean }) {
  return (
    <Press onClick={voice ? dictate : draw} scale={0.96} className={`capture ${voice ? 'voice' : 'card'}`} style={{ width: '100%', display: 'block' }}>
      <div className="badge center" style={{ position: 'absolute', top: compact ? 14 : 18, left: compact ? 14 : 18 }}><Icon name={voice ? 'mic' : 'edit'} size={compact ? 18 : 24} /></div>
      <svg width={62} height={32} aria-hidden style={{ position: 'absolute', top: compact ? 14 : 25, right: compact ? 14 : 18, overflow: 'visible' }}>
        {voice ? <Wave /> : (
          <path d="M0 25.6C49.6 -19.2 -7.44 51.2 31.62 19.2C53.32 0 20.46 43.2 60.76 22.4" fill="none" stroke="var(--primary)" strokeWidth={3} strokeLinecap="round"
            className="drawn" pathLength={1} style={{ animationDuration: '1400ms', animationDelay: '500ms' }} />
        )}
      </svg>
      <div style={{ position: 'absolute', left: compact ? 14 : 18, bottom: compact ? 14 : 18 }}>
        <div className={compact ? 't-title-l' : 't-headline-m'}>{voice ? 'Detta' : 'Scrivi'}</div>
        {!compact && <div className={`t-body-m ${voice ? '' : 'muted'}`} style={voice ? { opacity: 0.8 } : undefined}>{voice ? 'Voce in testo' : 'Col dito'}</div>}
      </div>
    </Press>
  )
}

const bars = [0.2, 0.5, 0.92, 0.38, 0.76, 0.45, 0.24]

/** Seven bars that breathe in 3.2 seconds. */
function Wave() {
  const group = useRef<SVGGElement>(null)
  useEffect(() => {
    const place = (time: number) => bars.forEach((k, i) => {
      const tall = 32 * k * (0.72 + 0.28 * Math.sin(time + i * 1.1))
      const line = group.current!.children[i]
      line.setAttribute('y1', String((32 - tall) / 2))
      line.setAttribute('y2', String((32 + tall) / 2))
    })
    place(0)
    return onFrame((now) => place(((now % 3200) / 3200) * 2 * Math.PI))
  }, [])
  return (
    <g ref={group} stroke="var(--on-primary)" strokeOpacity={0.6} strokeWidth={3.5} strokeLinecap="round">
      {bars.map((_, i) => <line key={i} x1={(62 * (i + 0.5)) / 7} x2={(62 * (i + 0.5)) / 7} />)}
    </g>
  )
}

function Empty({ first }: { first: boolean }) {
  return (
    <div className="column" style={{ alignItems: 'center', textAlign: 'center', padding: '44px 0' }}>
      {first && (
        <>
          <svg width={128} height={86} aria-hidden fill="none" stroke="var(--primary)" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round">
            <path d="M7.68 70.52C92.16 58.48 71.68 -17.2 39.68 24.94C10.24 70.52 96 87.72 106.24 12.9" className="drawn" pathLength={1} style={{ animationDuration: '1600ms', animationDelay: '400ms' }} />
            <motion.path d="M90.88 25.8L106.24 12.9L117.76 34.4" initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={tween(300, 'linear', 1100)} />
          </svg>
          <Gap h={18} />
        </>
      )}
      <h2 className="t-headline-m">{first ? 'Prima che ti sfugga…' : 'Nessuna nota qui'}</h2>
      <Gap h={6} />
      <div className="t-body-l muted">{first ? 'Detta un pensiero o scrivilo col dito.' : 'Prova un altro filtro o un’altra parola.'}</div>
    </div>
  )
}

function Card({ note }: { note: Note }) {
  const hand = ink(note)
  const page = useMemo(() => note.sheets.find((s) => s.length > 0), [note])
  return (
    <Press onClick={() => edit(note)} scale={0.96} className="card small note">
      <div className="row" style={{ gap: 5 }}>
        {/* One space instead of two around the dot: on a 360 px phone the time has to fit. */}
        <Icon name={hand ? 'edit' : 'mic'} size={15} color="var(--primary)" />
        <span className="t-label-s muted pre ellipsis">{date(note.modified).replaceAll('  ', ' ')}</span>
      </div>
      <Gap h={10} />
      <div className="ruled" style={{ position: 'relative', height: 132, '--step': '31px' } as React.CSSProperties}>
        {page ? (
          <svg viewBox="0 0 200 100" role="img" aria-label="A mano" fill="none" strokeWidth={1.6} strokeLinecap="round" strokeLinejoin="round"
            style={{ position: 'absolute', left: 0, top: '50%', width: '100%', aspectRatio: '2', transform: 'translateY(-50%)', overflow: 'visible' }}>
            {page.map((s, i) => <path key={i} d={trace(s.points, 200, 100)} stroke={shown(s.color)} vectorEffect="non-scaling-stroke" />)}
          </svg>
        ) : <div className="text"><div>{note.text}</div></div>}
        {note.sheets.length > 1 && <Pill text={`${note.sheets.length} fogli`} style={{ position: 'absolute', right: 0, bottom: 0 }} />}
      </div>
    </Press>
  )
}
