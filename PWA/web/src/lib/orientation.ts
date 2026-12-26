// The ink sheet is used in landscape (SCREEN_ORIENTATION_SENSOR_LANDSCAPE). An installed app can turn the screen
// by itself; a browser tab only in full screen; the iPhone never: there the page asks to turn it.

type Lockable = ScreenOrientation & { lock?: (o: 'landscape') => Promise<void> }
export const touch = matchMedia('(pointer: coarse)').matches
let onExit: (() => void) | null = null

/** [closed]: the user left the full screen, on Android with the back gesture. */
export async function landscape(closed: () => void) {
  const orientation = screen.orientation as Lockable | undefined
  if (!touch || !orientation?.lock) return
  try {
    await orientation.lock('landscape')
  } catch {
    try {
      await document.documentElement.requestFullscreen({ navigationUI: 'hide' })
      onExit = closed
      await orientation.lock('landscape')
    } catch { /* the page asks to turn the phone */ }
  }
}

export function unlock() {
  try { screen.orientation?.unlock() } catch { /* never locked */ }
  if (onExit && document.fullscreenElement) void document.exitFullscreen()
  onExit = null
}

document.addEventListener('fullscreenchange', () => {
  if (document.fullscreenElement || !onExit) return
  const closed = onExit
  onExit = null
  closed()
})
