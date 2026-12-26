import { useSyncExternalStore } from 'react'
import { blank, ink, pack, unpack, type Note, type Row, type State } from '../../../shared/notes.ts'
import { api, ApiError } from './api.ts'
import { Dictation } from './dictation.ts'
import { forgetLocal, openLocal, writeLocal, type Entry } from './local.ts'
import { landscape, unlock } from './orientation.ts'

// MainActivity.kt for the browser: the notes, the one being written, the dictation. Every change is kept
// in this browser first (local.ts), then sent; the last one to reach the server wins.

type Store = {
  /** undefined while checking, null when nobody is logged in. */
  session: { username: string } | null | undefined
  invite: boolean
  version: string
  notes: Note[]
  ready: boolean
  /** Notes changed here that the server does not have yet. */
  pending: number
  offline: boolean
  problem: string
  draft: Note | null
  recording: boolean
  status: string
  level: number
  settings: boolean
  guide: boolean
  message: string | null
  /** Version of a new web app waiting in the service worker. */
  update: string | null
}

const KEY = 'dnote.'
export function read(key: string): string | null {
  try { return localStorage.getItem(KEY + key) } catch { return null }
}
export function write(key: string, value: string) {
  try { localStorage.setItem(KEY + key, value) } catch { /* private mode */ }
}

let store: Store = {
  session: undefined, invite: false, version: '', notes: [], ready: false, pending: 0, offline: false, problem: '',
  draft: null, recording: false, status: '', level: 0, settings: false, guide: read('guideSeen') == null, message: null, update: null,
}
const listeners = new Set<() => void>()

export function set(patch: Partial<Store>) {
  store = { ...store, ...patch }
  listeners.forEach((l) => l())
}
export const getStore = () => store
export function useStore<T>(selector: (s: Store) => T): T {
  return useSyncExternalStore((l) => { listeners.add(l); return () => listeners.delete(l) }, () => selector(store))
}
export const say = (text: string) => set({ message: text })

export function finishGuide() {
  write('guideSeen', '1')
  set({ guide: false })
}

// --- notes ---------------------------------------------------------------------------------------

let entries = new Map<string, Entry>()
let revision = ''

function publish(extra: Partial<Store> = {}) {
  const all = [...entries.values()]
  set({
    notes: all.filter((e) => !blank(e)).sort((a, b) => b.modified - a.modified),
    pending: all.filter((e) => e.dirty).length,
    ...extra,
  })
}

const toBase64 = (bytes: Uint8Array) => {
  let s = ''
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode(...bytes.subarray(i, i + 0x8000))
  return btoa(s)
}
const toRow = (n: Note): Row => ({ id: n.id, body: n.text, modified: n.modified, sheets: ink(n) ? toBase64(pack(n.sheets)) : '' })
const toEntry = (r: Row): Entry =>
  ({ id: r.id, text: r.body, modified: r.modified, sheets: r.sheets ? unpack(Uint8Array.from(atob(r.sheets), (c) => c.charCodeAt(0))) : [], dirty: false })

/** Who is logged in, with what this browser has of their notes. */
export async function enter(username: string) {
  write('user', username)
  entries = new Map()
  revision = ''
  set({ session: { username }, notes: [], ready: false, problem: '', draft: null, settings: false })
  try {
    const local = await openLocal(username)
    entries = new Map(local.entries.map((e) => [e.id, e]))
    revision = local.revision
  } catch {
    set({ problem: 'Questo browser non conserva gli appunti: restano solo sul server.' })
  }
  // Keeps the browser from clearing the notes not sent yet when the disk is full.
  void navigator.storage?.persist?.()
  // With a copy the app opens at once, otherwise it waits for the server.
  if (revision) publish({ ready: true })
  await sync()
  publish({ ready: true })
}

/** [everything]: the account is gone, or the user logged out: nothing stays in this browser. */
export function leave(everything = false) {
  dictation?.stop()
  flush()
  if (everything && store.session) forgetLocal(store.session.username)
  write('user', '') // without the server nobody opens the copy of an account that is out
  set({ session: null, notes: [], draft: null, settings: false, ready: false })
}

let syncing: Promise<void> | null = null
let again = false

/** Sends what changed here, then takes what changed elsewhere. A call while another runs makes it run once more. */
export function sync(): Promise<void> {
  if (syncing) {
    again = true
    return syncing
  }
  syncing = (async () => {
    do {
      again = false
      const owner = store.session
      // An answer that arrives after another account came in belongs to nobody.
      const ask: Ask = async (path, json) => {
        const answer = await api(path, json ? { method: 'POST', json } : {})
        if (store.session !== owner) throw new ApiError(401, '')
        return answer as never
      }
      try {
        await send(ask)
        await receive(ask)
        set({ offline: false })
      } catch (e) {
        if (!(e instanceof ApiError)) throw e
        if (e.status !== 401) set({ offline: true })
      }
    } while (again && store.session)
  })().finally(() => { syncing = null })
  return syncing
}

type Ask = <T>(path: string, json?: Row) => Promise<T>

async function send(ask: Ask) {
  for (const e of [...entries.values()].filter((x) => x.dirty)) {
    try {
      await ask('/api/notes', toRow(e))
    } catch (error) {
      // Refused, not unreachable: it stays here, and does not hold back the others.
      if (!(error instanceof ApiError) || ![400, 413].includes(error.status)) throw error
      set({ problem: `Il server non accetta un appunto: ${error.message}. Resta in questo browser.` })
      continue
    }
    if (entries.get(e.id) !== e) continue // changed again meanwhile: still to be sent
    if (blank(e)) entries.delete(e.id)
    else entries.set(e.id, { ...e, dirty: false })
    await writeLocal(blank(e) ? [] : [entries.get(e.id)!], blank(e) ? [e.id] : []).catch(() => { /* already said */ })
    publish()
  }
}

async function receive(ask: Ask) {
  const state = await ask<State>(`/api/state?since=${revision}`)
  const put: Entry[] = []
  const gone: string[] = []
  // All the server has, not what changed: it started again from another database. What it lacks goes back to it,
  // a server without data never empties this copy.
  const older = (row: Row | undefined, e: Entry) => state.reset && !(row && row.modified >= e.modified)
  if (state.reset) {
    const listed = new Map(state.notes.map((r) => [r.id, r]))
    for (const e of entries.values()) if (!e.dirty && older(listed.get(e.id), e)) put.push({ ...e, dirty: true })
    again = put.length > 0
  }
  for (const row of state.notes) {
    const here = entries.get(row.id)
    if (here && (here.dirty || older(row, here))) continue // what was written here is about to be sent, and wins
    const e = toEntry(row)
    if (blank(e)) gone.push(e.id)
    else put.push(e)
  }
  for (const e of put) entries.set(e.id, e)
  for (const id of gone) entries.delete(id)
  if (state.revision === revision) return
  revision = state.revision
  publish()
  await writeLocal(put, gone, revision).catch(() => { /* already said */ })
}

// --- the note being written ----------------------------------------------------------------------

let touched = false // the draft has changes not kept yet
let timer: ReturnType<typeof setTimeout> | undefined
let sending: ReturnType<typeof setTimeout> | undefined

/** crypto.randomUUID exists only over HTTPS. */
const newId = () => '10000000-1000-4000-8000-100000000000'.replace(/[018]/g, (c) =>
  (Number(c) ^ (crypto.getRandomValues(new Uint8Array(1))[0] & (15 >> (Number(c) / 4)))).toString(16))
const newNote = (sheets: Note['sheets'] = []): Note => ({ id: newId(), text: '', sheets, modified: Date.now() })

export function edit(note: Note) {
  leaving = false
  touched = false
  set({ draft: note, status: '', level: 0 })
  if (ink(note)) void landscape(back)
}
export const dictate = () => { edit(newNote()); speak() }
export const draw = () => edit(newNote([[]]))

export function change(note: Note) {
  // The page that is leaving still gets touches: it must not open again the note just closed.
  if (store.draft?.id !== note.id) return
  set({ draft: { ...note, modified: Date.now() } })
  touched = true
  clearTimeout(timer)
  if (ink(note)) flush()
  else timer = setTimeout(flush, 300)
}

export function flush() {
  clearTimeout(timer)
  const { draft } = store
  if (!draft || !touched) return
  touched = false
  const e: Entry = blank(draft) ? { ...draft, text: '', sheets: [], dirty: true } : { ...draft, dirty: true }
  if (blank(e) && !entries.has(e.id)) return // never written, nothing to delete
  entries.set(e.id, e)
  publish()
  writeLocal([e]).catch(() => {
    const problem = 'Salvataggio in questo browser non riuscito. Controlla lo spazio libero.'
    set({ problem, message: problem })
  })
  clearTimeout(sending)
  sending = setTimeout(sync, 1000)
}

export function back() {
  if (store.recording) {
    leaving = true
    finishSpeech()
    return
  }
  const { draft } = store
  if (!draft) return
  flush()
  set({ draft: null })
  if (ink(draft)) unlock()
  clearTimeout(sending)
  void sync()
}

export function remove() {
  if (!store.draft) return
  change({ ...store.draft, text: '', sheets: ink(store.draft) ? [[]] : [] })
  back()
}

// --- dictation -----------------------------------------------------------------------------------

let dictation: Dictation | null = null
let leaving = false

export function speak() {
  if (dictation) return finishSpeech()
  const start = store.draft
  if (!start || ink(start)) return
  const before = start.text.trimEnd()
  const recording = new Dictation()
  dictation = recording
  set({ recording: true, status: 'Preparo la dettatura…', level: 0 })
  const append = (words: string) => {
    if (!words.trim()) return
    const joined = before ? `${before}\n${words}` : words
    if (joined !== store.draft?.text) change({ ...start, text: joined })
  }
  void recording.start((status) => { if (!leaving) set({ status }) }, (words, level) => {
    set({ level, ...(leaving ? {} : { status: 'In ascolto' }) })
    append(words)
  }).then(({ words, error }) => {
    dictation = null
    append(words)
    set({ recording: false, level: 0, status: error ?? (words.trim() ? '' : 'Non ho sentito parole. Tocca il microfono per riprovare.') })
    flush()
    if (leaving) back()
  })
}

function finishSpeech() {
  set({ status: 'Completo la nota…' })
  dictation?.stop()
}

/** onPause: the page goes away, the microphone stops and what was written is safe. */
export function pause() {
  if (store.recording) finishSpeech()
  flush()
}
