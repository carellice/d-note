import type { Note } from '../../../shared/notes.ts'

// The copy of the notes in this browser: one IndexedDB per account. The app opens and saves without the
// server; what is still to be sent has [dirty], and a blank dirty note is a deletion still to be sent.

export type Entry = Note & { dirty: boolean }

let db: IDBDatabase | null = null
const nameOf = (user: string) => `dnote-${user.toLowerCase()}`
const done = <T>(r: IDBRequest<T>) => new Promise<T>((resolve, reject) => {
  r.onsuccess = () => resolve(r.result)
  r.onerror = () => reject(r.error)
})

export async function openLocal(user: string): Promise<{ entries: Entry[]; revision: string }> {
  const request = indexedDB.open(nameOf(user), 1)
  request.onupgradeneeded = () => {
    request.result.createObjectStore('notes', { keyPath: 'id' })
    request.result.createObjectStore('meta')
  }
  db?.close()
  db = await done(request)
  db.onversionchange = () => db?.close() // another tab logged out: let it delete the copy
  const tx = db.transaction(['notes', 'meta'])
  const [entries, revision] = await Promise.all([done(tx.objectStore('notes').getAll()), done(tx.objectStore('meta').get('revision'))])
  return { entries: entries as Entry[], revision: (revision as string | undefined) ?? '' }
}

/** Notes and revision together: the revision says up to where this copy matches the server. */
export function writeLocal(put: Entry[], remove: string[] = [], revision?: string): Promise<void> {
  return new Promise((resolve, reject) => {
    if (!db) return reject(new Error('Archivio non disponibile'))
    const tx = db.transaction(['notes', 'meta'], 'readwrite')
    for (const e of put) tx.objectStore('notes').put(e)
    for (const id of remove) tx.objectStore('notes').delete(id)
    if (revision != null) tx.objectStore('meta').put(revision, 'revision')
    tx.oncomplete = () => resolve()
    tx.onerror = tx.onabort = () => reject(tx.error)
  })
}

export function forgetLocal(user: string) {
  db?.close()
  db = null
  indexedDB.deleteDatabase(nameOf(user))
}
