# Lettore

Lettore MP3 per un vecchio telefono Android. Un display grigio e bianco, un menu a livelli, nessuna connessione. L'app sostituisce la schermata Home: all'accensione il telefono è già il lettore.

## Cosa fa

- Legge la libreria dall'indice di sistema (memoria interna e scheda SD), raggruppata per artista, album e brano.
- Riproduce in background, con schermo spento e comandi dal cavo delle cuffie. Si mette in pausa quando si scollega il jack.
- Riprende dall'ultimo brano e dalla posizione a cui si era rimasti, anche dopo un riavvio.
- Casuale e ripetizione (no, tutti, uno).
- Playlist create sul telefono: tieni premuto un brano per aggiungerlo, tieni premuta una playlist per eliminarla.

## Uso

| Gesto | Effetto |
| --- | --- |
| Tocco su una voce | Apre il livello successivo o avvia il brano |
| Tasto "Menu" o Indietro | Risale di un livello |
| Tieni premuto un brano | Aggiungi a playlist (dentro una playlist: rimuovi) |
| Tieni premuto il titolo in riproduzione | Aggiungi il brano a una playlist |
| Tocco sulla barra di avanzamento | Salta al punto |

## Struttura

```
app/src/main/java/eu/alessandroylongo/lettore/
├── LettoreApp.kt            dipendenze condivise (AppGraph)
├── MainActivity.kt          launcher, permessi, barra di stato
├── data/                    libreria MediaStore, copertine, playlist, stato di ripresa
├── playback/                servizio Media3 e collegamento con l'interfaccia
└── ui/
    ├── theme/Theme.kt       palette, caratteri, misure: tutto il design è qui
    ├── components/          riga di menu, intestazione, barra comandi
    ├── screens/             elenchi, riproduzione, dialoghi
    ├── Route.kt             schermate e navigazione a pila
    ├── MainViewModel.kt     stato e azioni
    └── LettoreRoot.kt       composizione: display in alto, comandi in basso
```

Caratteri: PP NeueBit (menu e dati) e PP Mondwest (titoli) di Pangram Pangram, in `res/font`. Sono font con licenza: il repository deve restare privato.

Scelte tecniche: architettura a flusso unidirezionale (stato nel ViewModel, schermate senza stato proprio), Kotlin, Jetpack Compose (solo `foundation`, nessun Material), Media3 ExoPlayer con `MediaSessionService`. Playlist e stato di ripresa sono file JSON scritti in modo atomico. I brani sono identificati da una chiave basata sui tag (artista dell'album, album, disco, titolo), quindi le playlist sopravvivono a una ricopiatura della musica.

Comportamenti curati:
- lo stato del lettore viene letto solo con l'interfaccia visibile, quindi a schermo spento l'app non consuma batteria oltre alla riproduzione;
- la libreria si aggiorna da sola quando arrivano file nuovi, una volta finita la copia;
- la posizione nei menu sopravvive alla chiusura forzata dell'app da parte del sistema;
- la riproduzione è senza pause tra un brano e l'altro (gapless) per gli MP3 codificati con intestazione LAME, cioè la quasi totalità.

## Qualità

`./gradlew testDebugUnitTest lintDebug`: test su libreria, playlist e formattazione, più l'analisi statica Android. La CI li esegue a ogni push e blocca la build se falliscono.

## Build

Ogni push su `main` produce un APK, scaricabile da **Actions → ultima esecuzione → Artifacts**. Un tag `v0.1.0` pubblica l'APK nelle **Releases**.

In locale: `./gradlew assembleRelease` (JDK 17, Android SDK 35).

La chiave di firma è in `keystore/` di proposito: l'app è personale e installata a mano, e una chiave fissa permette di aggiornare senza disinstallare e quindi senza perdere playlist e stato.

## Installazione sul telefono

Su Mac, dalla cartella `platform-tools` scaricata da Google:

```
cd ~/Downloads/platform-tools
xattr -dr com.apple.quarantine .   # solo la prima volta, sblocca adb
./adb devices                      # il telefono deve comparire come "device"
./adb install -r ~/Downloads/lettore-main.apk
```

1. Sul telefono: Impostazioni → Info sul telefono → Informazioni software → tocca 7 volte "Numero build". Poi Opzioni sviluppatore → Debug USB.
2. Sul computer: il comando `adb install` qui sopra.
3. Premi il tasto Home e scegli **Lettore** → **Sempre**.
4. Copia la musica nella cartella `Music` del telefono o della scheda SD.

## Caricare la musica dal Mac

Con il telefono collegato, doppio clic su `tools/sync/Sincronizza Lettore.command`. Si apre una pagina nel browser con la libreria dell'app Musica:

- spunta artisti o album, poi **Sincronizza**;
- il telefono contiene esattamente ciò che è spuntato, nella cartella `Music/Lettore`; prima di togliere album chiede conferma, e i file sul Mac non vengono mai toccati;
- dalla seconda volta copia solo le differenze;
- i file Apple Lossless (ALAC) e quelli protetti (`.m4p`) vengono saltati e segnalati: Android non li riproduce;
- i file senza tag (per esempio i WAV) prendono artista e album dalle cartelle.

Funziona con Python e `afinfo` già presenti su macOS, e con `adb` in `~/Downloads/platform-tools`. La libreria predefinita è `~/Music/Music/Media.localized/Music`; un'altra si imposta con `LETTORE_LIBRARY`.

## Alleggerire il telefono (Galaxy A6 2018)

Con il telefono collegato e Debug USB attivo:

```
./tools/debloat.sh           # mostra cosa verrebbe rimosso
./tools/debloat.sh --apply   # rimuove
./tools/restore.sh           # rimette tutto
```

Le app vengono tolte solo per l'utente, non dal sistema: l'operazione è reversibile. Il launcher Samsung resta installato come riserva.

## Decisioni aperte

- [ ] Navigazione definitiva: ghiera disegnata oppure tasti del volume. La zona sotto il display è riservata a questo; i comandi attuali sono provvisori.
- [ ] Copertina nella schermata di riproduzione: `SHOW_ARTWORK` in `NowPlayingScreen.kt`.
- [ ] Import di playlist `.m3u` create sul computer.
