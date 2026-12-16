<div align="center">

<img src="docs/icon.png" width="128" alt="Icona di D Note">

# D Note

**Appunti, liste e idee in pagine fatte di blocchi.**

Un'app per prendere note nativa per Android, ispirata a Notion: semplice da usare, completa, piena di animazioni. Open source.

<a href="https://github.com/carellice/d-note/releases/latest"><img src="https://img.shields.io/github/v/release/carellice/d-note?label=Scarica%20APK&style=for-the-badge&color=3FD8C2&labelColor=07051A" alt="Scarica l'APK"></a>

<img src="https://img.shields.io/badge/Android-8.0%2B-4D8BFF?style=flat-square&labelColor=07051A" alt="Android 8.0+">
<img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-A070FF?style=flat-square&labelColor=07051A" alt="Kotlin e Jetpack Compose">
<img src="https://img.shields.io/badge/Telefono%20e%20tablet-%E2%9C%93-3FD8C2?style=flat-square&labelColor=07051A" alt="Telefono e tablet">

</div>

<p align="center">
  <img src="docs/screenshots/home.jpg" width="31%" alt="Home">
  <img src="docs/screenshots/pagina.jpg" width="31%" alt="Una pagina">
  <img src="docs/screenshots/blocchi.jpg" width="31%" alt="Il menu dei blocchi">
</p>
<p align="center">
  <img src="docs/screenshots/tablet.jpg" width="95%" alt="D Note su tablet">
</p>

## Cosa fa

- **Pagine e sottopagine**, ognuna con icona emoji e copertina colorata. Albero delle pagine, preferiti, recenti.
- **15 tipi di blocco**: testo, titolo, sottotitolo, intestazione, elenco puntato, elenco numerato, da fare, elenco a scomparsa, citazione, riquadro, codice con i colori, separatore, immagine, file, sottopagina.
- **Menu `/`**: scrivi `/` in una riga e scegli il blocco, filtrando mentre scrivi (`/cod`, `/imm`…).
- **Scorciatoie Markdown**: `#`, `##`, `###`, `-`, `1.`, `[]`, `>`, `!`, ` ``` `, `---` all'inizio di una riga.
- **Formattazione in linea**: `**grassetto**`, `*corsivo*`, `~~barrato~~`, `` `codice` `` e link, resi dal vivo; i segni si vedono solo nella riga che stai scrivendo.
- **Barra sopra la tastiera**: blocchi, da fare, elenchi, titoli, grassetto, corsivo, barrato, codice, rientri, sposta su e giù, immagine, file.
- **Maniglia del blocco**: toccala per trasformare, duplicare, spostare o eliminare il blocco; trascinala per riordinare.
- **Immagini e file** copiati dentro l'app: le immagini si aprono a schermo intero con zoom, i file con l'app adatta del telefono. Si possono condividere.
- **Ricerca istantanea** in titoli e testo, con le parole trovate evidenziate.
- **Cestino** con ripristino; le sottopagine seguono la loro pagina.
- **Condividi** una pagina come testo Markdown, oppure **condividi verso D Note** testo e immagini da qualsiasi app: diventano una pagina nuova.
- **Telefono e tablet**: su schermi larghi c'è la colonna laterale con l'albero delle pagine e l'editor resta in una colonna comoda da leggere. Ruota liberamente.
- **Aggiornamenti dall'app**: Info → Controlla aggiornamenti scarica l'APK dell'ultima release e lo installa.

Tutto resta sul telefono, in un file salvato in modo atomico con una copia di sicurezza. Nessun account, nessun cloud.

## Animazioni

La D-foglio del logo che si disegna all'apertura, nebulose di sfondo che derivano, card che entrano a cascata, pagine che scorrono di lato, caselle che si riempiono e disegnano la spunta, stella che rimbalza, frecce dei toggle che ruotano, blocchi che si spostano in posizione con una molla, menu che salgono dal basso, pressioni a molla ovunque.

## Installazione

Scarica `DNote-x.y.z.apk` dall'[ultima release](https://github.com/carellice/d-note/releases/latest) e aprilo sul telefono o sul tablet (Android 8.0 o successivo).

## Compilare

Serve JDK 17 e Android SDK. `gradlew assembleRelease` firma con la chiave indicata in `keystore.properties` (escluso da git); senza quel file firma con la chiave di debug. Gli aggiornamenti dall'app funzionano solo se ogni release è firmata con la stessa chiave.

| Percorso | Contenuto |
|---|---|
| `app/src/main/java/app/dnote/Model.kt` | Pagine, blocchi, salvataggio, esportazione Markdown |
| `app/src/main/java/app/dnote/Editor.kt` | Editor a blocchi, menu `/`, barra della tastiera, stili del testo |
| `app/src/main/java/app/dnote/Home.kt` | Home, colonna laterale, ricerca, cestino, info |
| `app/src/main/java/app/dnote/Hub.kt` | Stato dell'app, allegati, condivisione |
| `branding/` | Icona originale, generata con ChatGPT |

## Licenza

MIT — Flavio Ceccarelli
