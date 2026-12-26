import { AsyncLocalStorage } from 'node:async_hooks'
import { DatabaseSync } from 'node:sqlite'
import { randomBytes } from 'node:crypto'
import { mkdirSync } from 'node:fs'
import { join } from 'node:path'
import { blank, unpack, type Row, type State } from '../../shared/notes.ts'

// Data of one account. Every account has its own SQLite file under data/users/<id>/, picked per
// request with withUser(): the functions below never take a user id, they just read and write
// "the current account".

export const dataDir = process.env.DATA_DIR ?? join(process.cwd(), 'data')
mkdirSync(dataDir, { recursive: true })

// The notes of the Android app, with the sheets of a note in one column (the phone splits them for a
// limit SQLite only has on Android). A deleted note stays as a blank row, so every device learns it is gone.
const schema = `
CREATE TABLE IF NOT EXISTS notes (
  id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL, modified INTEGER NOT NULL, sheets BLOB, rev INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS index_notes_rev ON notes (rev);
CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);
`

type UserData = { db: DatabaseSync; epoch: string }

const opened = new Map<number, UserData>()
const current = new AsyncLocalStorage<UserData>()

export const userDir = (userId: number) => join(dataDir, 'users', String(userId))

function open(userId: number): UserData {
  const known = opened.get(userId)
  if (known) return known
  mkdirSync(userDir(userId), { recursive: true })
  const db = new DatabaseSync(join(userDir(userId), 'dnote.db'))
  db.exec('PRAGMA journal_mode = WAL;')
  db.exec(schema)
  db.prepare("INSERT OR IGNORE INTO meta (key, value) VALUES ('epoch', ?)").run(randomBytes(6).toString('hex'))
  const { value: epoch } = db.prepare("SELECT value FROM meta WHERE key = 'epoch'").get() as { value: string }
  const data = { db, epoch }
  opened.set(userId, data)
  return data
}

/** Runs [work] on the data of [userId]: every function of this module then reads and writes there. */
export function withUser<T>(userId: number, work: () => T): T {
  return current.run(open(userId), work)
}

export function closeUser(userId: number) {
  opened.get(userId)?.db.close()
  opened.delete(userId)
}

function user(): UserData {
  const data = current.getStore()
  if (!data) throw new Error('Nessun account attivo')
  return data
}

// --- notes -------------------------------------------------------------------------------------

const lastRev = () => Number((user().db.prepare('SELECT COALESCE(MAX(rev), 0) AS rev FROM notes').get() as { rev: number }).rev)

/** What changed after [since], the revision a client got last time; everything when it is not one of this database. */
export function state(since: string | null): State {
  const { db, epoch } = user()
  const rev = lastRev()
  const [name, n] = (since ?? '').split('.')
  const known = name === epoch && /^\d+$/.test(n ?? '') && Number(n) <= rev
  const rows = db.prepare('SELECT id, body, modified, sheets FROM notes WHERE rev > ? ORDER BY rev').all(known ? Number(n) : 0) as
    { id: string; body: string; modified: number; sheets: Uint8Array | null }[]
  const notes = rows.map((r) => ({ ...r, sheets: r.sheets ? Buffer.from(r.sheets).toString('base64') : '' }))
  return { revision: `${epoch}.${rev}`, reset: !known, notes: known ? notes : notes.filter((r) => r.body || r.sheets) }
}

export class NoteError extends Error {}

/** The last one to arrive wins. A blank note is a deletion. */
export function save(row: Partial<Row> | null) {
  const { id, body, modified, sheets } = row ?? {}
  if (typeof id !== 'string' || !/^[\w-]{1,64}$/.test(id) || typeof body !== 'string' || typeof sheets !== 'string' || !Number.isSafeInteger(modified)) {
    throw new NoteError('Nota non valida')
  }
  const bytes = sheets ? new Uint8Array(Buffer.from(sheets, 'base64')) : null
  let empty: boolean
  try {
    empty = blank({ text: body, sheets: bytes ? unpack(bytes) : [] })
  } catch {
    throw new NoteError('Nota non valida')
  }
  user().db.prepare(`INSERT INTO notes (id, body, modified, sheets, rev) VALUES (?, ?, ?, ?, ?)
    ON CONFLICT(id) DO UPDATE SET body = excluded.body, modified = excluded.modified, sheets = excluded.sheets, rev = excluded.rev`)
    .run(id, empty ? '' : body, modified as number, empty ? null : bytes, lastRev() + 1)
}
