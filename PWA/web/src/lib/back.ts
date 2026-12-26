import { useEffect, useRef } from 'react'

// BackHandler of Compose on the browser: the last one enabled takes the back gesture. One extra entry in
// the history exists as long as someone wants the gesture, and leaves when nobody does any more.

type Handler = { run: () => void }
const handlers: Handler[] = []
let armed = false
let leaving = false

function sync() {
  if (handlers.length && !armed) {
    history.pushState({ dnote: 1 }, '')
    armed = true
  } else if (!handlers.length && armed && !leaving) {
    leaving = true
    history.back()
  }
}
/** After React has moved from one screen to the next, so the entry does not go away and come back. */
const later = () => setTimeout(sync)

addEventListener('popstate', () => {
  armed = false
  if (leaving) leaving = false
  else handlers.at(-1)?.run()
  later()
})
addEventListener('keydown', (e) => { if (e.key === 'Escape') handlers.at(-1)?.run() })

export function useBack(enabled: boolean, run: () => void) {
  const handler = useRef<Handler>({ run })
  handler.current.run = run
  useEffect(() => {
    if (!enabled) return
    const h = handler.current
    handlers.push(h)
    later()
    return () => {
      handlers.splice(handlers.indexOf(h), 1)
      later()
    }
  }, [enabled])
}
