# MusicHub

App Android (Kotlin, Jetpack Compose, Room) che **importa la cronologia di ascolto di Spotify**, mostra statistiche
dettagliate (generi, artisti, brani, album, minuti, orari, serie di giorni…) e permette di **ascoltare musica gratis**
tramite il player ufficiale di YouTube o i file presenti sul telefono.

## Cosa fa e cosa no

| Funzione | Come funziona |
|---|---|
| Importazione | Selezioni lo `.zip` dell'export Spotify (o i `Streaming_History_Audio_*.json`). Supporta sia "Extended streaming history" sia "Account data". I duplicati vengono ignorati, quindi puoi reimportare senza problemi. |
| Statistiche | Tempo totale, ascolti validi (≥ 30 s), artisti/brani/album unici, top 10 artisti/brani/album, ora del giorno, giorno della settimana, mese per mese, anno per anno, giorni attivi, serie più lunga, % di brani saltati. Filtri: sempre / ultimo anno / 30 giorni. |
| Generi | L'export di Spotify **non contiene i generi**. Si scaricano da MusicBrainz (gratis, senza account), 1 artista al secondo, partendo dai più ascoltati, con cache nel database. |
| Riproduzione | Player incorporato **ufficiale** di YouTube (con le sue pubblicità, schermo acceso e app aperta) + file audio locali con ExoPlayer. |
| Collegamento Spotify | Facoltativo: scheda **Spotify**, sincronizza brani salvati, tue playlist e ultimi 50 ascolti; i brani si riproducono col player ufficiale di YouTube. Richiede Premium sull'account che crea l'app nel Dashboard (max 5 utenti). La durata degli ascolti sincronizzati è stimata; importa lo `.zip` **prima** di sincronizzare per evitare doppioni. |
| Spotify | Usato **solo** per i dati. Non è possibile riprodurre gratis i brani di Spotify in un'app propria (SDK solo Premium, termini d'uso). |

## Come ottenere i dati Spotify

1. Vai su spotify.com/account/privacy → "Scarica i tuoi dati" e spunta **Extended streaming history**
   (la cronologia completa; l'opzione "Account data" copre solo l'ultimo anno).
2. Spotify invia un'email entro alcuni giorni (fino a 30): scarica lo `.zip` sul telefono.
3. In MusicHub, **Home → Importa cronologia** e scegli lo `.zip`.

## Chiave API di YouTube (per cercare e riprodurre)

1. Google Cloud Console → nuovo progetto → abilita **YouTube Data API v3** → Credenziali → crea una **chiave API**.
2. In MusicHub, **Impostazioni → Chiave API di YouTube** → incolla e salva.

Quota gratuita: 10.000 unità al giorno, 100 per ricerca (circa 100 ricerche al giorno). La chiave resta solo sul telefono.

## Compilare e provare

Requisiti: Android Studio (Ladybug o successivo) con Android SDK 35, JDK 17+.

```bash
./gradlew test                 # test unitari (JVM, senza dispositivo)
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/app-debug.apk
```

Oppure apri la cartella in Android Studio ed esegui l'app su un emulatore o telefono (minSdk 26).

Prima di pubblicare/usare intensivamente: in `MusicHubApplication.kt` sostituisci l'email nello `USER_AGENT`
di MusicBrainz con un tuo contatto, come richiesto dalla loro policy.

## Struttura

```
app/src/main/java/com/musichub/
├── MainActivity.kt, MusicHubApplication.kt     # entry point e dipendenze
├── data/
│   ├── database/    # Room: PlayEntity, ArtistGenreEntity, DAO, MusicDatabase
│   ├── importer/    # SpotifyHistoryParser (JSON), HistoryFileReader (zip/json)
│   └── repository/  # MusicRepository, GenreSource, SettingsStore, LocalAudioSource
├── domain/
│   ├── model/       # Play, ImportResult…
│   └── statistics/  # StatisticsCalculator (logica pura, senza Android)
├── integrations/
│   ├── youtube/     # ricerca (YouTube Data API v3)
│   └── musicbrainz/ # generi degli artisti
├── ui/              # home, search, player, statistics, settings
└── theme/
app/src/test/java/com/musichub/
├── StatisticsTest.kt, ImporterTest.kt, RepositoryTest.kt, IntegrationParsersTest.kt
```

## Stato della verifica (onestà prima di tutto)

Il progetto è stato scritto in un ambiente **senza Android SDK e senza accesso a Maven/Google**, quindi:

- ✅ **Eseguiti e superati (20/20):** i test di `StatisticsTest` (logica delle statistiche), compilati con `kotlinc 2.0.21`
  insieme al codice reale `StatisticsCalculator`.
- ⚠️ **Scritti ma non eseguiti qui:** `ImporterTest`, `RepositoryTest`, `IntegrationParsersTest` (richiedono
  kotlinx-serialization e coroutines, scaricabili solo da Maven). La loro logica è stata ricontrollata a mano.
- ⚠️ **Mai compilati:** parti Android (UI Compose, Room, player), il Gradle build e l'APK.
  Alla prima compilazione potrebbero emergere piccoli errori (versioni delle librerie, API cambiate): incolla
  l'output di `./gradlew assembleDebug` e si sistemano.
- Nessun test su dispositivo reale (riproduzione YouTube, permessi audio, import di un export Spotify vero).

## Limiti noti

- Riproduzione YouTube solo con app in primo piano (il player incorporato non può girare in background).
- Alcuni video non sono incorporabili: l'app passa al successivo e lo segnala.
- Le statistiche caricano tutta la cronologia in memoria: ok per centinaia di migliaia di ascolti, non per milioni.
- I "generi" sono i tag della community di MusicBrainz: possono essere imprecisi o mancare per artisti poco noti.

## APK senza Android Studio (GitHub Actions)

1. Crea un repository su GitHub e carica tutto il contenuto di questa cartella (incluso `.github/`).
2. Vai nella scheda **Actions** → workflow **Build APK** → attendi il completamento (alcuni minuti).
3. In fondo alla pagina dell'esecuzione scarica l'artefatto **MusicHub-debug-apk** (è uno zip con `app-debug.apk`).
4. Copialo sul telefono e installalo (serve consentire l'installazione da fonti sconosciute).

Se la build fallisce, il log mostra l'errore da correggere. I test unitari girano a parte e non bloccano l'APK.
