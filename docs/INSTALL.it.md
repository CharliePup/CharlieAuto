# Come installare CharlieAuto

**Altre lingue:** [English](INSTALL.md) · [Français](INSTALL.fr.md) · [Español](INSTALL.es.md) · [Deutsch](INSTALL.de.md) · [Polski](INSTALL.pl.md) · [Türkçe](INSTALL.tr.md) · [العربية](INSTALL.ar.md)

Questa guida ti accompagna passo per passo: dal preparare il telefono fino a vedere CharlieAuto sullo schermo dell'auto. Servono circa 10 minuti.

> **Solo ad auto ferma.** CharlieAuto nasconde video e pagine web appena l'auto si muove (l'audio continua). Non c'è un modo per disattivarlo: è voluto.

---

## Cosa ti serve

- Un telefono **Android 8.0 o più recente** con **Android Auto** (cablato o wireless).
- Una connessione internet per scaricare il file (circa 25 MB).
- Un'app "installer" che faccia accettare CharlieAuto ad Android Auto (vedi passo 2). Le più usate sono **AA Enabler**, **UnknownAuto** e **KingInstaller**.

### Perché serve un installer speciale?

Android Auto mostra solo le app che sembrano installate dal Play Store. CharlieAuto non è sul Play Store (al momento Google non accetta app di video e web per Android Auto sui telefoni). Se installi il file toccandolo e basta, CharlieAuto funziona sul telefono ma **in auto non compare**. Gli installer qui sopra la installano in modo che Android Auto la accetti.

---

## Passo 1 · Permetti al telefono di installare app scaricate

Android, per sicurezza, blocca le app che non arrivano dal Play Store. Va dato il permesso solo all'app con cui apri il file (di solito l'installer del passo 2, oppure Chrome o l'app File).

**Su quasi tutti i telefoni:**
1. Apri **Impostazioni**.
2. Vai su **App** › **Accesso speciale alle app** (su alcuni telefoni è nel menu **⋮** in alto a destra).
3. Tocca **Installa app sconosciute**.
4. Scegli l'app che userai per installare (per esempio *UnknownAuto*, *Chrome* o *File*) e attiva **Consenti da questa fonte**.

**Su Samsung:** Impostazioni › **Applicazioni** › **⋮** › **Accesso speciale** › **Installa app sconosciute**.

> Non preoccuparti se non lo trovi subito: quando provi a installare, Android stesso ti mostra un avviso con il pulsante **Impostazioni**, che porta dritto al punto giusto.

---

## Passo 2 · Installa l'app installer

Scegline **una**:

| Installer | Costo | Note |
|---|---|---|
| **AA Enabler** | a pagamento | molto usato, semplice |
| **UnknownAuto** | gratuito | funziona sulla maggior parte dei telefoni |
| **KingInstaller** | gratuito | prova questo se gli altri non vanno (la modalità Shizuku funziona su più telefoni) |

Cercalo sul Play Store o sul sito del suo sviluppatore e installalo come una normale app.

---

## Passo 3 · Scarica CharlieAuto

Dal telefono apri questo link: **[Scarica l'ultima versione di CharlieAuto](https://github.com/CharliePup/CharlieAuto/releases/latest/download/CharlieAuto.apk)**

Oppure vai sulla pagina [Releases](https://github.com/CharliePup/CharlieAuto/releases/latest) e tocca **CharlieAuto.apk**.

- Aspetta che il download sia **finito** (circa 25 MB) prima di aprirlo.
- Se Chrome avvisa che il file "potrebbe essere dannoso", tocca **Scarica comunque**: è l'avviso standard per tutti i file APK.

---

## Passo 4 · Installa CharlieAuto con l'installer

1. Apri l'installer scelto (AA Enabler, UnknownAuto o KingInstaller).
2. Scegli il file **CharlieAuto.apk** dalla cartella **Download**.
3. Conferma l'installazione.

Se **Google Play Protect** dice "App non sicura" o "App sconosciuta", tocca **Altri dettagli** › **Installa comunque**. Succede con tutte le app che non arrivano dal Play Store. CharlieAuto è open source: il codice è tutto qui su GitHub.

---

## Passo 5 · Attiva le "Origini sconosciute" in Android Auto

1. Apri le impostazioni di **Android Auto**:
   - su molti telefoni: Impostazioni › **Dispositivi connessi** › **Preferenze di connessione** › **Android Auto**;
   - su Samsung: Impostazioni › **Dispositivi connessi** › **Android Auto**;
   - oppure cerca "Android Auto" nelle Impostazioni.
2. Scorri fino in fondo e tocca **Versione** **10 volte** di fila. Conferma con **OK** quando chiede di attivare le impostazioni sviluppatore.
3. Tocca **⋮** in alto a destra › **Impostazioni sviluppatore**.
4. Attiva **Origini sconosciute**.

---

## Passo 6 · Fai comparire CharlieAuto nell'auto

1. Sempre nelle impostazioni di Android Auto, tocca **Personalizza Avvio app** (o **Personalizza il launcher**).
2. Spunta **CharlieAuto** e, se vuoi, spostala in alto.
3. Collega il telefono all'auto (o ricollegalo se era già collegato).

---

## Passo 7 · Prima configurazione sul telefono

Apri **CharlieAuto sul telefono**. È in italiano se il telefono è in italiano; puoi cambiare lingua in **Aiuto e impostazioni** › **Lingua**.

1. **Servizi di streaming:** la prima volta CharlieAuto mostra i servizi del tuo paese. Tocca **Aggiungi** accanto a quelli che usi (più avanti: **Modifica servizi di streaming**).
2. **Accedi una volta sola** a ciascun servizio dal telefono: l'auto usa gli stessi accessi.
3. Facoltativi:
   - **Testi di Spotify in auto:** in **Aiuto e impostazioni** attiva **Testi di Spotify in auto** e concedi l'"accesso alle notifiche".
   - **Video del telefono in auto:** tocca **Consenti** per vedere in auto i video salvati sul telefono.
   - **Le mie squadre:** scegli squadre o campionati (calcio, F1, NBA…) per vedere le prossime partite in auto.
   - **Audio e video sincronizzati:** se in auto l'audio arriva prima dell'immagine, imposta un piccolo ritardo in **Aiuto e impostazioni**.

Fatto! In auto, a veicolo fermo, apri **CharlieAuto** dal menu delle app di Android Auto.

---

## Aggiornamenti

- CharlieAuto ti avvisa da sola quando esce una nuova versione.
- Installa l'aggiornamento **con lo stesso installer** (AA Enabler, UnknownAuto o KingInstaller), sopra la versione che hai già.
- **Non disinstallare prima**, altrimenti perdi accessi e impostazioni. Tutte le versioni sono firmate con la stessa chiave, quindi si installano una sopra l'altra.
- Non usare app come Obtainium per aggiornare: Android Auto poi nasconderebbe CharlieAuto.
- Vuoi provare le novità in anteprima? Attiva **Aiuto e impostazioni** › **Versioni beta**.

---

## Problemi frequenti

**CharlieAuto non compare in Android Auto**
- Controlla di averla spuntata in *Personalizza Avvio app* (passo 6).
- In CharlieAuto › **Aiuto e impostazioni** guarda in cima: se c'è scritto **Android Auto potrebbe nascondere CharlieAuto**, non è stata installata nel modo giusto.
- In quel caso: disinstalla CharlieAuto, vai in Impostazioni › App › Android Auto › Spazio di archiviazione e tocca **Svuota cache**, poi reinstalla con l'installer (passo 4). Se ancora non compare, prova **KingInstaller**.

**"Impossibile analizzare il pacchetto" / "Android non riesce ad analizzare l'APK"**
Il file è incompleto. Scaricalo di nuovo, aspetta che finisca (circa 25 MB) e aprilo dalla cartella Download.

**Si sente l'audio ma lo schermo è nero**
Apri CharlieAuto una volta sul telefono, poi ricollega l'auto.

**L'immagine sparisce quando parto**
È voluto: l'immagine si vede solo da fermi. Audio e tasti al volante continuano a funzionare.

**Un servizio non parte o va in bassa qualità**
Alcuni servizi limitano la riproduzione dentro le app. Non dipende da CharlieAuto.

**La mia auto non ha il touchscreen (solo manopola o touchpad)**
Attiva **Aiuto e impostazioni** › **Comandi semplici** in CharlieAuto sul telefono, poi riapri CharlieAuto in auto: userà i menu di Android Auto e quattro pulsanti grandi raggiungibili con la manopola. È una novità della beta 3.1: prima attiva **Aiuto e impostazioni** › **Versioni beta** e aggiorna. Giochi e Modalità astronave richiedono ancora il touchscreen.

**CharlieAuto si è chiusa da sola**
Riaprila sul telefono: mostra l'errore con il pulsante **Copia l'errore**. Incollalo in una [segnalazione su GitHub](https://github.com/CharliePup/CharlieAuto/issues) (va bene anche in italiano), oppure usa **Aiuto e impostazioni** › **Segnala un problema**, che compila da solo i dati del telefono.

---

## Privacy

CharlieAuto è gratuita, senza pubblicità e senza account. Invia statistiche d'uso **anonime** (nessun nome, email o indirizzo IP), che puoi disattivare in **Aiuto e impostazioni**. I dettagli sono nella [pagina sulla privacy](PRIVACY.md) (in inglese).

Ti piace CharlieAuto? Puoi offrirmi un caffè su [Ko-fi](https://ko-fi.com/macchinina), ma resta gratis in ogni caso.
