import { useRef, useSyncExternalStore, type CSSProperties, type ReactNode } from 'react'
import { AnimatePresence, motion, type MotionStyle } from 'framer-motion'
import { uiIcons } from '../lib/icons.gen.ts'
import { useBack } from '../lib/back.ts'
import { ease, enterDefault, spring, tween } from './motion.ts'

export type IconName = keyof typeof uiIcons

export function Icon({ name, size = 24, color, style }: { name: IconName; size?: number; color?: string; style?: CSSProperties }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={color ?? 'currentColor'} style={{ display: 'block', flexShrink: 0, ...style }}
      aria-hidden dangerouslySetInnerHTML={{ __html: uiIcons[name] }} />
  )
}

/** Modifier.press (Components.kt): shrinks to [scale] under the finger and comes back with a bounce. */
export function Press({ onClick, children, className, style, label, disabled, selected, scale = 0.94 }: {
  onClick: () => void; children?: ReactNode; className?: string; style?: MotionStyle; label?: string; disabled?: boolean; selected?: boolean; scale?: number
}) {
  return (
    <motion.button type="button" aria-label={label} aria-pressed={selected} className={className} style={style} disabled={disabled}
      whileTap={disabled ? undefined : { scale, transition: spring(1, 900) }} transition={spring(0.42, 380)} onClick={onClick}>
      {children}
    </motion.button>
  )
}

/** Round button with only an icon. */
export function Tool({ icon, label, color, disabled, onClick }: { icon: IconName; label: string; color?: string; disabled?: boolean; onClick: () => void }) {
  return (
    <Press onClick={onClick} label={label} disabled={disabled} scale={0.88} className="tool">
      <div className="center"><Icon name={icon} size={21} color={disabled ? undefined : color} /></div>
    </Press>
  )
}

export function Chip({ text, selected, icon, onClick }: { text: string; selected: boolean; icon?: IconName; onClick: () => void }) {
  return (
    <Press onClick={onClick} scale={0.92} selected={selected} className={`chip t-label-l ${selected ? 'on' : ''}`}>
      {icon && <Icon name={icon} size={16} />}{text}
    </Press>
  )
}

export function GoldButton({ text, icon, filled = true, dense, danger, disabled, style, onClick }: {
  text: string; icon?: IconName; filled?: boolean; dense?: boolean; danger?: boolean; disabled?: boolean; style?: MotionStyle; onClick: () => void
}) {
  return (
    <Press onClick={onClick} scale={0.95} disabled={disabled} style={style}
      className={`btn ${filled ? '' : 'ghost'} ${dense ? 'dense' : ''} ${danger ? 'danger' : ''}`}>
      {icon && <Icon name={icon} size={20} />}
      <span className="ellipsis">{text}</span>
    </Press>
  )
}

export const Pill = ({ text, style }: { text: string; style?: CSSProperties }) => <div className="pill t-label-s" style={style}>{text}</div>
export const Gap = ({ h }: { h: number }) => <div style={{ height: h, flexShrink: 0 }} />

/** Modifier.reveal: comes in from below, a little after the one before. */
export function Reveal({ index, play = true, children, style }: { index: number; play?: boolean; children: ReactNode; style?: CSSProperties }) {
  const first = useRef(play) // only when it appears: an animation never starts later
  return <div className={first.current ? 'appear' : undefined} style={{ animationDelay: `${Math.min(index, 10) * 55}ms`, ...style }}>{children}</div>
}

export function PageHeader({ name, back, children }: { name: string; back: () => void; children?: ReactNode }) {
  return (
    <div className="row" style={{ padding: '6px 14px', flexShrink: 0 }}>
      <Tool icon="arrow_back" label="Indietro" onClick={back} />
      <h1 className="t-title-l grow ellipsis" style={{ paddingLeft: 8 }}>{name}</h1>
      {children}
    </div>
  )
}

export function Field({ value, onChange, placeholder, type = 'text', autoComplete = 'off', autoFocus, end, ...rest }: {
  value: string; onChange: (v: string) => void; placeholder: string; type?: string; autoComplete?: string; autoFocus?: boolean; end?: ReactNode; enterKeyHint?: 'search' | 'done'
}) {
  return (
    <div className="field t-body-l">
      <input value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder} aria-label={placeholder} type={type}
        autoFocus={autoFocus} autoComplete={autoComplete} autoCapitalize="none" spellCheck={false} {...rest} />
      {end}
    </div>
  )
}

/** The golden line drawn by hand under the key word of a title. */
export function Underlined({ children }: { children: string }) {
  return (
    <span style={{ position: 'relative', display: 'inline-block', color: 'var(--primary)' }}>
      {children}
      <motion.svg viewBox="0 0 100 10" preserveAspectRatio="none" aria-hidden
        initial={{ clipPath: 'inset(-6px 104% -6px -4%)' }} animate={{ clipPath: 'inset(-6px -4% -6px -4%)' }} transition={tween(900, ease.reveal)}
        style={{ position: 'absolute', left: 0, top: '100%', marginTop: -5, width: '100%', height: 10, overflow: 'visible' }}>
        <path d={wave} fill="none" stroke="var(--primary-strong)" strokeWidth={3.5} strokeLinecap="round" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
      </motion.svg>
    </span>
  )
}
// y = height + sin(f·π·2.2)·3 − f·4, with the bottom of the word at 5.
const wave = 'M0 5' + Array.from({ length: 24 }, (_, i) => (i + 1) / 24).map((f) => `L${f * 100} ${5 + Math.sin(f * Math.PI * 2.2) * 3 - f * 4}`).join('')

/** Question in the middle of the screen. */
export function Confirm({ title, body, action, confirm, dismiss }: { title: string; body: string; action: string; confirm: () => void; dismiss: () => void }) {
  useBack(true, dismiss)
  return (
    <motion.div className="fill center" style={{ zIndex: 40, padding: 24 }} role="alertdialog" aria-modal aria-label={title}
      initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={tween(200)}>
      <div className="scrim" onClick={dismiss} />
      <motion.div initial={{ scale: 0.92 }} animate={{ scale: 1 }} exit={{ scale: 0.96 }} transition={enterDefault} className="scroll"
        style={{ position: 'relative', width: '100%', maxWidth: 420, maxHeight: '100%', padding: 22, borderRadius: 26, background: 'var(--bg-elevated)', border: '1px solid var(--line-strong)' }}>
        <h2 className="t-headline-s">{title}</h2>
        <Gap h={8} />
        <div className="t-body-m muted">{body}</div>
        <Gap h={22} />
        <div className="row" style={{ gap: 10 }}>
          <GoldButton text="Annulla" filled={false} style={{ flex: 1 }} onClick={dismiss} />
          <GoldButton text={action} danger style={{ flex: 1 }} onClick={confirm} />
        </div>
      </motion.div>
    </motion.div>
  )
}

/** Short notice at the bottom, instead of the system toast. */
export function Message({ text }: { text: string | null }) {
  return (
    <div className="center" role="status" style={{ position: 'absolute', left: 0, right: 0, bottom: 0, zIndex: 50, padding: 20, pointerEvents: 'none' }}>
      <AnimatePresence>
        {text != null && (
          <motion.div key="message" className="t-body-m" initial={{ y: '150%', opacity: 0 }} animate={{ y: 0, opacity: 1, transition: { y: spring(0.6, 380), opacity: enterDefault } }}
            exit={{ y: '150%', opacity: 0, transition: enterDefault }}
            style={{ background: 'var(--surface-higher)', border: '1px solid var(--line-strong)', borderRadius: 18, padding: '14px 18px' }}>
            {text}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

export function useMedia(query: string): boolean {
  return useSyncExternalStore((l) => {
    const m = matchMedia(query)
    m.addEventListener('change', l)
    return () => m.removeEventListener('change', l)
  }, () => matchMedia(query).matches)
}
