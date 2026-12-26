// What a note is, for the server and the web app: the same data and the same bytes as the Android app (Notebook.kt).

export type Stroke = { color: number; points: number[] }
export type Sheet = Stroke[]
/** [sheets] empty: a dictated note. With at least one sheet: handwritten. */
export type Note = { id: string; text: string; sheets: Sheet[]; modified: number }

/** A note as it travels and as it is stored: [sheets] is base64 of pack(), empty for a dictated note. */
export type Row = { id: string; body: string; modified: number; sheets: string }

/** GET /api/state. A blank row is a deleted note. With [reset] the list is all there is, not what changed. */
export type State = { revision: string; reset: boolean; notes: Row[] }

export const ink = (n: Note) => n.sheets.length > 0
/** A blank note does not exist: saving it deletes it, as on the phone. */
export const blank = (n: Pick<Note, 'text' | 'sheets'>) => !n.text.trim() && n.sheets.every((s) => s.length === 0)

// The three inks as they are written in the database: saved notes use them, do not change them.
export const BLUE = 0xff244592 | 0
export const BLACK = 0xff202f38 | 0
export const RED = 0xffaa4234 | 0

/** Color on the dark sheet: the saved inks are dark and could not be read. */
export function shown(color: number): string {
  if (color === BLUE) return '#ffd84d'
  if (color === BLACK) return '#fffaf0'
  if (color === RED) return '#ff9b85'
  return `#${(color & 0xffffff).toString(16).padStart(6, '0')}`
}

/** Big endian, like DataOutputStream: sheets, then strokes, then color, how many numbers, numbers as 16 bits. */
export function pack(sheets: Sheet[]): Uint8Array {
  let size = 4
  for (const sheet of sheets) size += sheet.reduce((sum, s) => sum + 8 + s.points.length * 2, 4)
  const out = new DataView(new ArrayBuffer(size))
  let at = 0
  const int = (v: number) => { out.setInt32(at, v); at += 4 }
  int(sheets.length)
  for (const sheet of sheets) {
    int(sheet.length)
    for (const stroke of sheet) {
      int(stroke.color)
      int(stroke.points.length)
      for (const p of stroke.points) {
        // Rounded, so a note saved many times does not move.
        out.setUint16(at, Math.round(Math.min(1, Math.max(0, p)) * 65535))
        at += 2
      }
    }
  }
  return new Uint8Array(out.buffer)
}

/** Throws on anything that is not exactly what pack() writes. */
export function unpack(bytes: Uint8Array): Sheet[] {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  let at = 0
  const int = () => { at += 4; return view.getInt32(at - 4) }
  const list = <T>(item: () => T): T[] => {
    const n = int()
    if (n < 0 || n > view.byteLength) throw new Error('Foglio non valido')
    return Array.from({ length: n }, item)
  }
  const sheets = list(() => list(() => {
    const color = int()
    const n = int()
    if (n < 2 || n % 2 || n * 2 > view.byteLength - at) throw new Error('Tratto non valido')
    return { color, points: Array.from({ length: n }, () => { at += 2; return view.getUint16(at - 2) / 65535 }) }
  }))
  if (at !== view.byteLength) throw new Error('Foglio non valido')
  return sheets
}

/** What the recognizer heard, as a sentence (Dictation.kt). */
export function sentence(raw: string): string {
  const cleaned = raw.trim().replace(/\s+/g, ' ')
  if (!cleaned) return ''
  return cleaned[0].toUpperCase() + cleaned.slice(1) + ('.?!'.includes(cleaned.at(-1)!) ? '' : '.')
}

const part = (ms: number, options: Intl.DateTimeFormatOptions) => new Intl.DateTimeFormat('it-IT', options).format(ms)

/** "Mer 23 dic  ·  13:24", like the Android pattern "EEE d MMM  ·  HH:mm". */
export function date(ms: number): string {
  const day = `${part(ms, { weekday: 'short' })} ${part(ms, { day: 'numeric' })} ${part(ms, { month: 'short' })}`
  return `${day[0].toUpperCase()}${day.slice(1)}  ·  ${part(ms, { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })}`
}
