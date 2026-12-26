import { ink, type Note } from '../../../shared/notes.ts'
import { paint } from './ink.ts'
import { say } from './store.ts'

/** The text, or every written sheet as a 1800×900 PNG (Editor.kt shareDrawing). */
export async function share(note: Note) {
  try {
    if (!ink(note)) {
      if (navigator.share) return await navigator.share({ text: note.text })
      await navigator.clipboard.writeText(note.text)
      return say('Testo copiato negli appunti')
    }
    const files = await Promise.all(note.sheets.filter((s) => s.length).map(async (sheet, i) => {
      const canvas = document.createElement('canvas')
      canvas.width = 1800
      canvas.height = 900
      const ctx = canvas.getContext('2d')!
      ctx.fillStyle = '#11100d'
      ctx.fillRect(0, 0, 1800, 900)
      paint(ctx, sheet, 1800, 900, 5)
      const blob = await new Promise<Blob>((resolve, reject) => canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('PNG'))), 'image/png'))
      return new File([blob], `DNote-${note.id}-${i}.png`, { type: 'image/png' })
    }))
    if (navigator.canShare?.({ files })) return await navigator.share({ files })
    for (const file of files) {
      const a = document.createElement('a')
      a.href = URL.createObjectURL(file)
      a.download = file.name
      a.click()
      setTimeout(() => URL.revokeObjectURL(a.href), 60_000)
    }
  } catch (e) {
    if ((e as DOMException).name !== 'AbortError') say('Impossibile condividere')
  }
}
