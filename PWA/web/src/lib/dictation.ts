import type { KaldiRecognizer, Model } from 'vosk-browser'
import { sentence } from '../../../shared/notes.ts'

// Dictation.kt in the browser: the same Vosk model, in WebAssembly, inside a worker of vosk-browser. The audio
// stays in memory and never leaves the device. The model comes from the server the first time, then the
// worker keeps it in IndexedDB.

const MODEL = '/model/vosk-model-small-it-0.22.tar.gz'
const HERE = 'dnote.voice' // set once the model is in this browser

let loading: Promise<Model> | null = null

function italian(): Promise<Model> {
  loading ??= (async () => {
    const vosk = await import('vosk-browser')
    const model = new vosk.Model(MODEL, -1)
    await new Promise<void>((resolve, reject) => {
      model.on('load', () => resolve())
      model.on('error', (e) => reject(new Error('error' in e ? e.error : 'Modello non caricato')))
    })
    try { localStorage.setItem(HERE, '1') } catch { /* private mode */ }
    return model
  })().catch((e) => {
    loading = null
    throw e
  })
  return loading
}

const here = () => { try { return localStorage.getItem(HERE) != null } catch { return false } }

/** Prepares the model without opening the microphone, only where it has already been downloaded. */
export function prepare() {
  if (here()) italian().catch(() => { /* speaking will tell */ })
}

class Trouble extends Error {}

export class Dictation {
  private stopped = false
  private wake = () => {}
  private readonly stopping = new Promise<void>((resolve) => { this.wake = resolve })

  stop() {
    this.stopped = true
    this.wake()
  }

  /** Ends after stop() or a failure, with everything heard. */
  async start(onStatus: (status: string) => void, onWords: (words: string, level: number) => void): Promise<{ words: string; error: string | null }> {
    const words: string[] = []
    let partial = ''
    let error: string | null = null
    let stream: MediaStream | undefined
    let audio: AudioContext | undefined
    let recognizer: KaldiRecognizer | undefined
    try {
      if (!navigator.mediaDevices) throw new Trouble('Per dettare apri D Note dal suo indirizzo https. Puoi anche scrivere il testo a mano.')
      const model = await this.model(onStatus)
      if (!model) return { words: '', error: null }
      stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true } })
        .catch((e: DOMException) => {
          throw new Trouble(e.name === 'NotAllowedError' ? 'Consenti il microfono per dettare. Puoi anche correggere il testo a mano.' : 'Microfono non disponibile. Puoi scrivere il testo a mano.')
        })
      if (this.stopped) return { words: '', error: null }

      // The rate of the device: Vosk brings it down to the 16 kHz of the model.
      audio = new AudioContext()
      await audio.resume()
      recognizer = new model.KaldiRecognizer(audio.sampleRate)
      let waiting = 0 // pieces of audio the worker has not answered yet
      let level = 0
      let answered = () => {}
      let failed: (e: Error) => void = () => {}
      const broken = new Promise<never>((_, reject) => { failed = reject })
      broken.catch(() => { /* handled below, or too late to matter */ })
      recognizer.on('result', (m) => {
        const text = sentence('result' in m && 'text' in m.result ? m.result.text : '')
        if (text) words.push(text)
        partial = ''
        answer()
      })
      recognizer.on('partialresult', (m) => {
        partial = 'result' in m && 'partial' in m.result ? m.result.partial : ''
        answer()
      })
      recognizer.on('error', () => failed(new Error('Riconoscimento interrotto')))
      const answer = () => {
        waiting--
        onWords([...words, partial && partial[0].toUpperCase() + partial.slice(1)].filter(Boolean).join(' '), level)
        answered()
      }

      const source = audio.createMediaStreamSource(stream)
      const tap = audio.createScriptProcessor(4096, 1, 1)
      tap.onaudioprocess = (e) => {
        if (this.stopped) return
        const samples = e.inputBuffer.getChannelData(0)
        let peak = 0
        for (const s of samples) peak = Math.max(peak, Math.abs(s))
        level = Math.min(1, Math.sqrt((peak * 32768) / 16000))
        waiting++
        recognizer!.acceptWaveformFloat(samples, audio!.sampleRate)
      }
      source.connect(tap)
      tap.connect(audio.destination)
      stream.getAudioTracks()[0].onended = () => failed(new Error('Microfono scollegato'))
      onWords('', 0)
      await Promise.race([this.stopping, broken])

      // Every piece already recorded is heard, then the recognizer closes the last sentence.
      source.disconnect()
      stream.getTracks().forEach((t) => t.stop())
      const settled = () => new Promise<void>((resolve) => { answered = () => { if (waiting <= 0) resolve() }; answered() })
      await Promise.race([settled(), broken])
      waiting++
      const last = partial
      const heard = words.length
      recognizer.retrieveFinalResult()
      await Promise.race([settled(), broken])
      if (words.length === heard && last) words.push(sentence(last))
    } catch (e) {
      console.error(e)
      error = e instanceof Trouble ? e.message : 'Dettatura interrotta. Controlla il microfono e lo spazio libero.'
      if (partial.trim()) words.push(sentence(partial))
    } finally {
      stream?.getTracks().forEach((t) => t.stop())
      void audio?.close()
      recognizer?.remove()
    }
    return { words: words.join(' '), error }
  }

  /** Null when the user stops before the model is ready. */
  private async model(onStatus: (status: string) => void): Promise<Model | null> {
    const first = !here()
    const progress = (e: MessageEvent) => {
      if (e.data?.type === 'model') onStatus(e.data.part < 1 ? `Scarico la voce italiana: ${Math.floor(e.data.part * 100)}%` : 'Preparo la dettatura…')
    }
    if (first) {
      onStatus('Scarico la voce italiana, solo la prima volta…')
      navigator.serviceWorker?.addEventListener('message', progress)
    }
    try {
      return await Promise.race([italian(), this.stopping.then(() => null)])
    } catch (e) {
      console.error(e)
      throw new Trouble(first ? 'Non riesco a scaricare la voce italiana. Controlla la connessione e riprova.' : 'Modello vocale non disponibile su questo dispositivo.')
    } finally {
      navigator.serviceWorker?.removeEventListener('message', progress)
    }
  }
}
