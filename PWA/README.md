# D Note sul tuo server (PWA per CasaOS)

Il quaderno di D Note nel browser, con gli appunti sul tuo server di casa (CasaOS, Docker). Stessa
grafica e stesse funzioni dell'app Android: dettatura italiana e scrittura a mano. Si installa come app
dal browser e funziona anche senza rete.

## Installazione

Sul server CasaOS (via SSH o dal terminale di CasaOS):

```bash
curl -fsSL https://raw.githubusercontent.com/carellice/d-note/main/PWA/casaos/installa.sh | sudo bash
```

L'installazione guidata chiede:

- **cartella dei dati**, predefinita `/DATA/AppData/dnote`;
- **codice di invito**: serve per creare un account, dallo solo a chi vuoi far entrare;
- **porta**, predefinita 8099;
- **come aprirla dal telefono**: Tailscale, HTTPS in casa o solo HTTP;
- **aggiornamenti automatici** ogni notte.

D Note compare tra le app della dashboard di CasaOS. Rilanciando il comando si aggiorna: i dati restano.

### Perché serve HTTPS

I browser danno il microfono e installano le app solo in HTTPS. Tre strade:

1. **Tailscale** (consigliata): HTTPS vero, anche fuori casa. Installa Tailscale dall'App Store di CasaOS e
   attiva *HTTPS Certificates* nel suo pannello (sezione DNS) prima di lanciare lo script.
2. **HTTPS in casa**: su ogni telefono installi una volta il certificato, da `http://<server>:8099/certificato`.
3. **Solo HTTP**: se hai già un reverse proxy o un Cloudflare Tunnel con HTTPS. Senza, si può solo
   scrivere a mano o con la tastiera.

## Dettatura

Il riconoscimento gira **nel browser**, con lo stesso modello italiano Vosk dell'app Android: l'audio non
lascia il dispositivo e non viene salvato. La prima volta il browser scarica il modello dal tuo server
(50 MB), poi la dettatura funziona anche senza rete. Il testo può contenere errori, soprattutto con nomi
propri e rumore di fondo.

## Senza rete

Gli appunti stanno sul server e in una copia nel browser. Quando il server non risponde puoi leggere,
dettare, disegnare ed eliminare: le modifiche partono appena torna. Se lo stesso appunto cambia su due
dispositivi, vale l'ultima modifica che arriva al server. Se il server perde i dati, telefoni e browser ancora
collegati gli rimandano la loro copia.

## Account

Ogni persona ha il suo account e il suo quaderno, in un database separato. Dalle impostazioni si cambia la
password (gli altri dispositivi devono entrare di nuovo), si esce (gli appunti spariscono da quel browser,
non dal server) o si elimina l'account con tutti i suoi appunti.

## App Android

Da D Note 3.1.0 l'app può usare lo stesso account: **Impostazioni → Il tuo server**, con indirizzo, nome
utente e password. È spento finché non lo colleghi.

- Collegando il telefono gli appunti dei due lati si uniscono; se un appunto è in entrambi vale il più recente.
- Sul telefono resta sempre la copia completa: funziona anche senza rete.
- Scollegando il telefono gli appunti restano sul telefono e sul server.

## Aggiornamenti

Con gli aggiornamenti automatici, ogni notte verso le 4 il server controlla se su GitHub c'è una versione
nuova, salva una copia dei database (in `backup/`, le ultime 5) e la installa; se non parte, torna a quella
di prima. A mano:

```bash
sudo dnote-aggiorna             # aggiorna se c'è una versione nuova
sudo dnote-aggiorna --controlla # dice solo se c'è
sudo dnote-aggiorna --forza     # ricostruisce la stessa versione
```

## Differenze dall'app Android

- L'archivio delle pagine di D Note 1.x resta solo nell'app Android.
- Su iPhone il foglio non ruota da solo: gira il telefono (Safari non permette di farlo all'app).
- Con mouse e computer si disegna anche in verticale.

## Sviluppo

- `shared/`: il modello degli appunti, i byte dei fogli (gli stessi dell'app Android), date e frasi.
- `server/`: Node 24 che esegue TypeScript direttamente, `node:http` + `node:sqlite`, nessuna dipendenza.
  Un database per account in `data/users/<id>/dnote.db`.
- `web/`: React 18 + Vite + framer-motion + [vosk-browser](https://github.com/ccoreilly/vosk-browser); la
  build finisce in `server/public`.

```bash
cd PWA/web && npm ci
sh ../casaos/modello.sh ../../app/src/main/assets/vosk-model-small-it-0.22.zip public/model
npm run build
cd ../server && npm ci
DATA_DIR=./data INVITE_CODE=prova PORT=8099 npm start
```

Controlli: `npm run typecheck` e `npm test` in `server/`, `npm run build` in `web/`. L'immagine Docker si
costruisce dalla radice del repository: `docker build -f PWA/Dockerfile .`

**Rilasciare una versione**: aumenta `version` in `server/package.json` e fai push su `main`: i server si
aggiornano la notte successiva. Un push senza cambio di versione non viene installato.

L'inventario della conversione è in [PORTING.md](PORTING.md).
