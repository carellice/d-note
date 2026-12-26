import { useEffect } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { ink } from '../../shared/notes.ts'
import { api, authEvents } from './lib/api.ts'
import { useBack } from './lib/back.ts'
import { prepare } from './lib/dictation.ts'
import { back, enter, finishGuide, getStore, leave, pause, read, set, sync, useStore } from './lib/store.ts'
import { registerServiceWorker } from './lib/update.ts'
import { Aurora } from './components/Aurora.tsx'
import { ease, tween } from './components/motion.ts'
import { Icon, Message } from './components/ui.tsx'
import { Editor } from './screens/Editor.tsx'
import { Guide } from './screens/Guide.tsx'
import { Home } from './screens/Home.tsx'
import { Login } from './screens/Login.tsx'
import { Settings } from './screens/Settings.tsx'

registerServiceWorker(() => getStore().version)

// The keyboard of the iPhone covers the page instead of making it shorter: the app takes the part left.
const viewport = window.visualViewport
viewport?.addEventListener('resize', () => {
  document.documentElement.style.setProperty('--app-height', `${viewport.height}px`)
  window.scrollTo(0, 0)
})

export function App() {
  useEffect(() => {
    // Without connection the last account opens with the notes this browser has.
    api<{ loggedIn: boolean; username: string | null; version: string; invite: boolean }>('/api/session')
      .then((s) => {
        set({ invite: s.invite, version: s.version })
        if (s.loggedIn && s.username) void enter(s.username)
        else leave()
      })
      .catch(() => {
        const user = read('user')
        if (user) void enter(user)
        else leave()
      })
    const id = setTimeout(prepare, 1500)
    const update = () => { if (!document.hidden && getStore().session) void sync() }
    const poll = setInterval(update, 30_000)
    const visibility = () => (document.hidden ? pause() : update())
    const logout = () => leave()
    document.addEventListener('visibilitychange', visibility)
    addEventListener('online', update)
    authEvents.addEventListener('logout', logout)
    return () => {
      clearTimeout(id)
      clearInterval(poll)
      document.removeEventListener('visibilitychange', visibility)
      removeEventListener('online', update)
      authEvents.removeEventListener('logout', logout)
    }
  }, [])
  const message = useStore((s) => s.message)
  useEffect(() => {
    if (message == null) return
    const id = setTimeout(() => set({ message: null }), 3500)
    return () => clearTimeout(id)
  }, [message])

  const session = useStore((s) => s.session)
  const draft = useStore((s) => s.draft)
  const settings = useStore((s) => s.settings)
  const ready = useStore((s) => s.ready)
  const guide = useStore((s) => s.guide)
  useBack(draft != null || settings, () => (getStore().draft ? back() : set({ settings: false })))
  const [screen, depth, page] =
    session === undefined ? ['loading', 0, <Loading />] as const
    : session === null ? ['login', 0, <Login />] as const
    : draft ? [draft.id, 3, <Editor note={draft} />] as const
    : settings ? ['settings', 1, <Settings />] as const
    : !ready ? ['loading', 0, <Loading />] as const
    : guide ? ['guide', 0, <Guide finish={finishGuide} />] as const
    : ['home', 0, <Home />] as const
  return (
    <div className="app">
      {/* While drawing the background stands still: no extra frames under the finger. */}
      {!(draft && ink(draft)) && <Aurora />}
      <div className="safe">
        <Turn screen={screen} depth={depth}>{page}</Turn>
        <Message text={message} />
      </div>
    </div>
  )
}

let last = { screen: '', depth: 0 }
let from = 0

/** A note rises from below, the other pages come from the side (MainActivity.kt turn). */
function Turn({ screen, depth, children }: { screen: string; depth: number; children: React.ReactNode }) {
  if (last.screen !== screen) {
    from = last.depth
    last = { screen, depth }
  }
  const forward = depth >= from
  const start = Math.max(depth, from) === 3 ? { y: forward ? '7%' : '-3%' } : { x: forward ? '8%' : '-8%' }
  const move = tween(Math.max(depth, from) === 3 ? 520 : 460, ease.reveal)
  return (
    <AnimatePresence initial={false}>
      <motion.div key={screen} className="fill" initial={{ opacity: 0, ...start }} animate={{ opacity: 1, x: 0, y: 0, transition: { opacity: tween(300), x: move, y: move } }}
        exit={{ opacity: 0, pointerEvents: 'none', transition: tween(140) }}>
        {children}
      </motion.div>
    </AnimatePresence>
  )
}

function Loading() {
  return (
    <div className="fill center" role="status" aria-label="Apro il quaderno">
      <motion.div animate={{ rotate: 360 }} transition={{ repeat: Infinity, duration: 1.1, ease: 'linear' }} initial={{ rotate: 0 }}>
        <Icon name="refresh" size={36} color="var(--primary)" />
      </motion.div>
    </div>
  )
}
