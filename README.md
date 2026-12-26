<img src="docs/icon.png" width="104" alt="Icona di D Note">

# D Note

Un quaderno Android per prendere un appunto al volo. Scegli **Detta** per parlare o **Scrivi** per usare il dito.

[Scarica l’APK dall’ultima versione](https://github.com/carellice/d-note/releases/latest) · Android 8 o successivo

<img src="docs/screenshots/home.png" width="245" alt="Le due modalità di D Note"> <img src="docs/screenshots/voce.png" width="245" alt="Una nota modificabile in grafia Caveat">

## Guida al primo avvio

Tre esempi animati mostrano come dettare, scrivere con il dito e ritrovare gli appunti. Scorri le pagine oppure usa **Avanti** e **Indietro**. Con **Salta** o **Inizia** apri il quaderno. La guida compare una volta anche dopo l’aggiornamento alla 2.1 e puoi riaprirla da **Impostazioni → Rivedi la guida**. Le animazioni usano esempi fittizi e non attivano il microfono.

<img src="docs/screenshots/guida.png" width="245" alt="Guida alla dettatura"> <img src="docs/screenshots/guida-dito.png" width="245" alt="Guida al disegno">

## Detta

Al primo utilizzo consenti l’accesso al microfono e attendi «In ascolto». Parla in italiano e tocca il quadrato rosso per fermarti. La trascrizione appare sul foglio a righe con il carattere Caveat. Tocca una parola per correggerla o il microfono per continuare.

Il modello italiano è incluso nell’APK e viene preparato al primo avvio. Il riconoscimento funziona offline. L’audio viene elaborato in memoria e non viene conservato. Il testo può contenere errori, in particolare con nomi propri e rumore di fondo.

## Scrivi

Il foglio si apre in orizzontale. Scrivi con un dito, scegli fra tre inchiostri (oro, avorio e corallo) e usa la gomma o annulla l’ultimo tratto. Con **+** aggiungi un foglio allo stesso appunto.

<img src="docs/screenshots/scrivi.png" width="500" alt="Foglio orizzontale e strumenti di scrittura">

## Ritrova gli appunti

Le note vengono salvate automaticamente sul dispositivo e, se lo colleghi, sul tuo server. Filtrale per tipo, cerca nel testo o condividi un appunto. Per controllare gli aggiornamenti su GitHub apri le impostazioni.

**Arrivi da D Note 1.x?** Installa l’APK sopra la versione precedente senza disinstallarla. In **Impostazioni → Pagine precedenti** trovi un archivio in sola lettura con testi e allegati locali. L’editor a blocchi non è più disponibile. Prima di disinstallare l’app conserva una copia degli appunti importanti.

## Sul tuo server di casa

D Note esiste anche per il browser, da installare sul tuo server CasaOS: stessa grafica, stessi appunti, dettatura sul dispositivo. Istruzioni in [PWA/README.md](PWA/README.md).

L’app Android può usare lo stesso account: apri **Impostazioni → Il tuo server** e scrivi indirizzo, nome utente e password. È spento finché non lo colleghi. Il telefono tiene sempre la copia completa: senza rete continui a scrivere e le modifiche partono quando riapri l’app con il server raggiungibile. Se lo stesso appunto cambia su due dispositivi vale l’ultima modifica che arriva al server.

## Compilazione e test

Servono JDK 17 e Android SDK 36. Esegui `./gradlew :app:assembleDebug :app:testDebugUnitTest` oppure usa `gradlew.bat` su Windows. Per i test su emulatore esegui `./gradlew :app:connectedDebugAndroidTest`. La prova facoltativa di trascrizione richiede nella cache privata dell’app un file `prova.pcm` mono a 16 kHz, S16LE, con le parole «pane» e «latte».

## Risorse

- [Vosk e modello italiano small 0.22](https://alphacephei.com/vosk/models) di Alpha Cephei, [Apache 2.0](app/src/main/assets/Apache-2.0.txt).
- [Caveat](https://github.com/google/fonts/tree/main/ofl/caveat), [SIL Open Font License](app/src/main/assets/Caveat-OFL.txt).
- [Bricolage Grotesque](https://github.com/ateliertriay/bricolage), [SIL Open Font License](app/src/main/assets/Bricolage-OFL.txt), e [Inter](https://github.com/rsms/inter), [SIL Open Font License](app/src/main/assets/Inter-OFL.txt).
- [JNA](https://github.com/java-native-access/jna), Apache 2.0.
