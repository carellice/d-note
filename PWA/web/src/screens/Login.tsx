import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api } from '../lib/api.ts'
import { enter, useStore } from '../lib/store.ts'
import { Field, Gap, GoldButton, Underlined } from '../components/ui.tsx'
import { enterDefault } from '../components/motion.ts'

/** The way in: login, or a new account with the invite code when the server asks for one. */
export function Login() {
  const invite = useStore((s) => s.invite)
  const [register, setRegister] = useState(false)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const submit = async () => {
    if (busy) return
    if (register && password !== repeat) return setError('Le due password non coincidono.')
    setBusy(true)
    setError('')
    try {
      const r = await api<{ username: string }>(register ? '/api/register' : '/api/login', { method: 'POST', json: { username, password, invite: code } })
      void enter(r.username)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }
  return (
    <form className="fill scroll column" onSubmit={(e) => { e.preventDefault(); void submit() }} style={{ alignItems: 'center', justifyContent: 'safe center', padding: '32px 20px 24px' }}>
      <div className="column" style={{ width: '100%', maxWidth: 420 }}>
        <img src="/icon-192.png" alt="" width={84} height={84} style={{ borderRadius: 23 }} />
        <Gap h={24} />
        <h1 className="t-display-m">{register ? <>Il tuo <Underlined key="new">quaderno</Underlined></> : <>Bentornato in <span style={{ whiteSpace: 'nowrap' }}>D <Underlined key="old">Note</Underlined></span></>}</h1>
        <Gap h={18} />
        <div className="t-body-l muted">
          {register ? 'Crea il tuo account: avrai un quaderno tutto tuo sul server, che gli altri non vedono.' : 'I tuoi appunti sono sul server di casa. Entra per ritrovarli.'}
        </div>
        <Gap h={28} />
        <div className="column" style={{ gap: 10 }}>
          <Field value={username} onChange={setUsername} placeholder="Nome utente" autoComplete="username" />
          <Field value={password} onChange={setPassword} placeholder="Password" type="password" autoComplete={register ? 'new-password' : 'current-password'} />
          <AnimatePresence initial={false}>
            {register && (
              <motion.div className="column" style={{ gap: 10, overflow: 'hidden' }} transition={enterDefault}
                initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }}>
                <Field value={repeat} onChange={setRepeat} placeholder="Ripeti la password" type="password" autoComplete="new-password" />
                {invite && <Field value={code} onChange={setCode} placeholder="Codice di invito" />}
              </motion.div>
            )}
          </AnimatePresence>
          {error && <div className="t-body-m" role="alert" style={{ color: 'var(--error)' }}>{error}</div>}
        </div>
        <Gap h={24} />
        <GoldButton text={register ? 'Crea l’account' : 'Entra'} disabled={busy} onClick={() => void submit()} />
        <button type="submit" hidden />
        <Gap h={10} />
        <GoldButton filled={false} text={register ? 'Hai già un account? Entra' : 'Non hai un account? Creane uno'} onClick={() => { setRegister(!register); setError('') }} />
      </div>
    </form>
  )
}
