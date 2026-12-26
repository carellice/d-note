import { useState, type ReactNode } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api } from '../lib/api.ts'
import { getStore, leave, say, set, sync, useStore } from '../lib/store.ts'
import { applyUpdate, checkUpdate } from '../lib/update.ts'
import { Confirm, Field, Gap, GoldButton, Icon, PageHeader, Press, Reveal, type IconName } from '../components/ui.tsx'
import { enterDefault } from '../components/motion.ts'

const RELEASES = 'https://github.com/carellice/d-note/releases/latest'

function Option({ icon, title, body, onClick, children }: { icon: IconName; title: string; body: string; onClick?: () => void; children?: ReactNode }) {
  const inside = (
    <>
      <div className="center" style={{ width: 44, height: 44, flexShrink: 0, borderRadius: 12, background: 'var(--surface-higher)', border: '1px solid var(--line)' }}><Icon name={icon} size={22} color="var(--primary)" /></div>
      <div className="grow" style={{ padding: '0 14px' }}>
        <div className="t-title-m">{title}</div>
        <div className="t-body-m muted" style={{ paddingTop: 2, overflowWrap: 'anywhere' }}>{body}</div>
      </div>
      {onClick && <Icon name="keyboard_arrow_right" color="var(--primary)" />}
    </>
  )
  return (
    <div className={children == null ? undefined : 'card small'}>
      {onClick ? <Press onClick={onClick} scale={0.97} className={`row ${children == null ? 'card small' : ''}`} style={{ width: '100%', padding: 16 }}>{inside}</Press>
        : <div className="card small row" style={{ padding: 16 }}>{inside}</div>}
      {children}
    </div>
  )
}

/** Preferences (Archive.kt), plus the account, which only exists on the server. */
export function Settings() {
  const username = useStore((s) => s.session?.username)
  const version = useStore((s) => s.version)
  const pending = useStore((s) => s.pending)
  const offline = useStore((s) => s.offline)
  const [form, setForm] = useState<'password' | 'delete' | null>(null)
  const [leaving, setLeaving] = useState(false)
  const logout = async () => {
    await api('/api/logout', { method: 'POST' }).catch(() => { /* the session ends here anyway */ })
    leave(true)
  }
  const wantsOut = async () => {
    await sync()
    // What the server does not have would be lost with the copy of this browser.
    if (getStore().pending) setLeaving(true)
    else void logout()
  }
  const toggle = (name: 'password' | 'delete') => setForm(form === name ? null : name)
  return (
    <div className="fill column" style={{ maxWidth: 680, margin: '0 auto' }}>
      <PageHeader name="Impostazioni" back={() => set({ settings: false })} />
      <div className="grow scroll column" style={{ padding: 20, gap: 12 }}>
        <Reveal index={0}><Updates /></Reveal>
        <Reveal index={1}><Option icon="auto_stories" title="Rivedi la guida" body="Dettare, scrivere e ritrovare gli appunti" onClick={() => set({ settings: false, guide: true })} /></Reveal>
        <Reveal index={2}><Option icon={offline ? 'cloud_off' : 'cloud_done'} title="Appunti sul tuo server"
          body={pending ? `${pending === 1 ? '1 modifica aspetta' : `${pending} modifiche aspettano`} in questo browser: parte appena il server risponde.` : 'Si salvano automaticamente. Senza rete restano qui e partono appena torna il server.'} /></Reveal>
        <Reveal index={3}><Option icon="mic_none" title="Dettatura senza rete" body="L’audio resta in memoria durante l’ascolto e non viene salvato. Il modello italiano si scarica dal tuo server la prima volta (50 MB)." /></Reveal>
        <Reveal index={4}><Option icon="phone_android" title="App Android" body={`Per usare questi appunti anche dall’app: Impostazioni → Il tuo server, con l’indirizzo ${location.origin}`} onClick={() => window.open(RELEASES, '_blank', 'noopener')} /></Reveal>
        <Reveal index={5}>
          <Option icon="lock" title="Cambia password" body={`Sei entrato come ${username}`} onClick={() => toggle('password')}>
            <Fold open={form === 'password'}><PasswordForm done={() => setForm(null)} /></Fold>
          </Option>
        </Reveal>
        <Reveal index={6}><Option icon="logout" title="Esci" body="Toglie gli appunti da questo browser. Restano sul server." onClick={() => void wantsOut()} /></Reveal>
        <Reveal index={7}>
          <Option icon="person_remove" title="Elimina account" body="Cancella dal server l’account e tutti i suoi appunti" onClick={() => toggle('delete')}>
            <Fold open={form === 'delete'}><DeleteForm /></Fold>
          </Option>
        </Reveal>
        <Reveal index={8} style={{ paddingTop: 6 }}>
          <div className="t-body-s muted">D Note {version}<br />Modello italiano Vosk · Alpha Cephei<br />Caratteri Bricolage Grotesque, Inter e Caveat · SIL Open Font License</div>
        </Reveal>
      </div>
      <AnimatePresence>
        {leaving && pending > 0 && <Confirm title="Uscire adesso?" body={`${pending === 1 ? 'Una modifica non è ancora arrivata' : `${pending} modifiche non sono ancora arrivate`} al server. Se esci, ${pending === 1 ? 'va persa' : 'vanno perse'}.`} action="Esci" confirm={() => void logout()} dismiss={() => setLeaving(false)} />}
      </AnimatePresence>
    </div>
  )
}

function Updates() {
  const version = useStore((s) => s.version)
  const update = useStore((s) => s.update)
  const [check, setCheck] = useState<'idle' | 'checking' | 'done'>('idle')
  const state = update ? 'ready' : check
  return (
    <div className="card" style={{ padding: 18 }}>
      <h2 className="t-headline-s">Versione {version}</h2>
      <div className="t-body-m muted" style={{ paddingTop: 4 }}>
        {{ idle: 'Il server si aggiorna da GitHub, questa pagina dal server.', checking: 'Controllo sul server…', done: 'Hai già l’ultima versione.', ready: `La versione ${update} è pronta.` }[state]}
      </div>
      <Gap h={16} />
      <GoldButton style={{ width: '100%' }} filled={state === 'ready'} disabled={state === 'checking'} icon={{ idle: 'refresh', checking: 'refresh', done: 'check', ready: 'download' }[state] as IconName}
        text={{ idle: 'Controlla aggiornamenti', checking: 'Controllo…', done: 'App aggiornata', ready: 'Installa aggiornamento' }[state]}
        onClick={() => {
          if (state === 'ready') return applyUpdate()
          setCheck('checking')
          void checkUpdate().then((found) => setCheck(found ? 'idle' : 'done'))
        }} />
    </div>
  )
}

function Fold({ open, children }: { open: boolean; children: ReactNode }) {
  return (
    <AnimatePresence initial={false}>
      {open && (
        <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} transition={enterDefault} style={{ overflow: 'hidden' }}>
          <div style={{ padding: '0 16px 16px' }}>{children}</div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}

/** [work] throws what to write under the fields. */
function Form({ children, button, danger, work }: { children: ReactNode; button: string; danger?: boolean; work: () => Promise<void> }) {
  const [error, setError] = useState('')
  const submit = () => {
    setError('')
    work().catch((e: Error) => setError(e.message))
  }
  return (
    <form className="column" style={{ gap: 10 }} onSubmit={(e) => { e.preventDefault(); submit() }}>
      {children}
      {error && <div className="t-body-m" role="alert" style={{ color: 'var(--error)' }}>{error}</div>}
      <GoldButton text={button} dense danger={danger} onClick={submit} />
      <button type="submit" hidden />
    </form>
  )
}

function PasswordForm({ done }: { done: () => void }) {
  const [current, setCurrent] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  return (
    <Form button="Salva la password" work={async () => {
      if (password !== repeat) throw new Error('Le due password non coincidono.')
      await api('/api/account/password', { method: 'POST', json: { current, password } })
      say('Password cambiata: gli altri dispositivi devono entrare di nuovo')
      done()
    }}>
      <Field value={current} onChange={setCurrent} placeholder="Password attuale" type="password" autoComplete="current-password" />
      <Field value={password} onChange={setPassword} placeholder="Nuova password" type="password" autoComplete="new-password" />
      <Field value={repeat} onChange={setRepeat} placeholder="Ripeti la nuova password" type="password" autoComplete="new-password" />
    </Form>
  )
}

function DeleteForm() {
  const [password, setPassword] = useState('')
  return (
    <Form button="Elimina account e appunti" danger work={async () => {
      await api('/api/account/delete', { method: 'POST', json: { password } })
      leave(true)
    }}>
      <div className="t-body-m muted">Gli appunti spariscono dal server per sempre. Quelli già sul telefono, nell’app Android, restano lì.</div>
      <Field value={password} onChange={setPassword} placeholder="Password" type="password" autoComplete="current-password" />
    </Form>
  )
}
