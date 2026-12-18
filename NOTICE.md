# KestrelTV — inventario dello snapshot sorgente privato

Derivato da [NuvioTV 1.1.1](https://github.com/NuvioMedia/NuvioTV/tree/4cb3e3492a1e17a911702e74926bedecd593edea).
Conservare GPLv3 (`LICENSE`), autori, intestazioni e attribuzioni in app. Modifiche
Kestrel al 2026-12-17 (base `939c4cdc331d08bf226bc78af30db5697d37845e`):
branding, configurazione build e firma, modifiche applicative e test. L'export
rimuove il valore fallback in `InAppYouTubeExtractor.kt` e aggiunge il kit privato.
Questo inventario non concede diritti su marchi o componenti di terzi.

## Codice e attribuzioni

Il [manifest](tools/upstream.sha256) identifica anche 22 sorgenti **assenti** dalla
copia pulita: i 14 Java di `dvmkv`, i cinque Java e `ffmpeg_jni.cc` del decoder,
`CustomDefaultTrackNameProvider.kt` e `BlurTransformation.kt`. Identici a Nuvio
per percorso, modo e blob, non sono nuove implementazioni Kestrel. Gli adattamenti
Media3/Kodi descritti sotto sono già a monte. Mancano revisioni certe della base
Media3 e, per alcuni helper dvmkv, intestazioni o provenienza precisa (es. DtsUtil
si dichiara vendorizzato). Si ripristinano insieme solo nella copia privata.
Restano nel kit le licenze, il NOTICE del modulo, i file di build e i test.
Verificare anche i relativi script e CMake Apache rimasti nello snapshot.


- [Apache License 2.0](licenses/Apache-2.0.txt), [testo ASF](https://www.apache.org/licenses/LICENSE-2.0.txt).
  The Android Open Source Project: intestazioni 2016, 2019, 2021 e 2022 nel
  modulo `ffmpeg-decoder-downmix` (base AndroidX Media3, downmix modificato).
  Conservare [NOTICE del modulo](ffmpeg-decoder-downmix/NOTICE.md) con fonti Kodi
  GPL-2.0-or-later e termini GPL-3.0-only del modulo modificato. Non è l'AAR FFmpeg.
  Anche in `app/src/main/java/com/nuvio/tv/core/player/dvmkv` conservare le
  intestazioni Apache AOSP (2016, 2019, 2025, 2026) dei Java, incluso il parser
  Matroska adattato. Non estendere queste attribuzioni ai file privi di avviso.
  Verificare revisioni esatte, indicazioni delle modifiche e ulteriori NOTICE prima del rilascio.
- Script Apache-2.0 `gradlew` (Copyright © 2015 the original authors.) e
  `gradlew.bat` (Copyright 2015 the original author or authors.). Né distribuzione
  Gradle né wrapper JAR fanno parte dello snapshot.
- Quattro header `DV7/libdovi/android-*/include/libdovi/rpu_parser.h`: SPDX MIT,
  macro 3.3.2, [licenza quietvoid 2025](licenses/libdovi-MIT.txt) dal
  [tag libdovi-3.3.2](https://github.com/quietvoid/dovi_tool/blob/libdovi-3.3.2/LICENSE).
  Nessun archivio statico incluso.
- `CustomDefaultTrackNameProvider.kt` dichiara il port da Just (Video) Player:
  [classe](https://github.com/moneytoo/Player/blob/master/app/src/main/java/com/brouken/player/CustomDefaultTrackNameProvider.java),
  [testo upstream](https://github.com/moneytoo/Player/blob/master/LICENSE)
  [conservato](licenses/Just-Player.txt). Revisione originaria del port da confermare.
  `BlurTransformation.kt` attribuisce l'algoritmo a Mario Klingemann: verificare
  provenienza dell'implementazione, senza dedurre una licenza dall'algoritmo.

## Asset e font

Confronto dei blob con il tag pubblico, non una verifica di titolarità:

- 90 PNG aggiunti o modificati (branding Kestrel, `assets/brand`, `assets/nuviotv.png`,
  loghi, launcher e banner sotto `res`) e sei XML adaptive launcher modificati:
  conservati byte per byte dalla base Kestrel, anche dove il nome è storico.
  Vedere `scripts/branding` e `FONT_LICENSE.md`. Confermare origine e diritti
  del lavoro grafico prima del rilascio, inclusi eventuali elementi derivati.
- Solo bootstrap privato (non nello snapshot):
  9 PNG invariati: `ic_chevron_compact_left`, `introdb_favicon`, `mdblist_audience*`
  (3), `mdblist_metacritic`, `nuvio_text`, `rating_tmdb`, `jellyfin_logo`.
  29 SVG invariati in `res/raw`: `ic_player_*`, `sidebar_*`, `library_add_plus`,
  `trailer_play_button`, `emby_*`, `imdb_*`, `mdblist_*`, `simkl_*`, `trakt_*`.
  Anche `drawable/trakt_logo_wordmark.xml` è invariato e solo nel bootstrap.
  Verificare separatamente i vettori in codice rimasti nella copia pulita.
- Solo bootstrap: certificati CA pubblici `res/raw/isrgrootx1.pem` e `isrg_root_x2.pem`: impronte SHA-256 DER confrontate
  con Let's Encrypt [X1](https://letsencrypt.org/certs/isrgrootx1.pem) e
  [X2](https://letsencrypt.org/certs/isrg-root-x2.pem). Identità, non prova dei termini.
- I TTF non sono esportati. I tre file di `tools/upstream.sha256` ripristinati
  privatamente dichiarano SIL OFL 1.1 nei record `name` 13/14; copyright da record 0:
  - Copyright 2014 The DM Sans Project Authors — [testo](licenses/DM-Sans-OFL.txt),
    [Google Fonts](https://github.com/google/fonts/blob/main/ofl/dmsans/OFL.txt).
  - Copyright 2020 The Open Sans Project Authors — [testo](licenses/Open-Sans-OFL.txt),
    [Google Fonts](https://github.com/google/fonts/blob/main/ofl/opensans/OFL.txt).
  - Copyright 2016 The Inter Project Authors — [testo originale conservato](scripts/branding/licenses/Inter-OFL.txt),
    [progetto](https://github.com/rsms/inter). Usato anche per il wordmark; non
    sostituire l'avviso con quello di una versione diversa.

## APK: distribuzione bloccata separatamente

Verificare anche la redistribuzione di artwork, marchi, certificati e codice ripristinati.
I testi nel repository non entrano automaticamente nell'APK. Occorrono licenze e
avvisi leggibili (anche OFL), inventario Maven e transitivo e, per ABI, hash delle
librerie realmente confezionate dopo `pickFirsts`. Servono sorgenti corrispondenti,
patch, configurazioni e ricette, accessibili con la release. In particolare:

- fork Media3 e JNI, AV1, MPEG-H (termini Fraunhofer e brevetti da verificare), IAMF;
- decoder FFmpeg e copia distinta in Nextlib, libmpv e codec del pacchetto Maven;
- Nuvio Engine e dipendenze native, autorizzazioni e dipendenze di Nuvio libass,
  fork QuickJS per `full`; libdovi e dipendenze Rust se DV7 venisse abilitato.

I digest di bootstrap non provano licenza o corrispondenza sorgente/binario.
