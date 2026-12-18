# Snapshot sorgente KestrelTV (prova privata)

Questi strumenti non pubblicano, non firmano, non inizializzano Git e non avviano build.
La prova parte da `939c4cdc331d08bf226bc78af30db5697d37845e`, non da un candidato finale.
Base NuvioMedia/NuvioTV 1.1.1, commit `4cb3e3492a1e17a911702e74926bedecd593edea`.
Conservare LICENSE, notice FFmpeg, attribuzioni Nuvio e font, incluse quelle nell'app.

## Esportazione dal checkout degli strumenti revisionati

Python 3.12 e Git recente; usare repository locali completi e fidati, un genitore esistente
privato, senza collegamenti, junction, mount non fidati o altri scrittori. Dalla root:

```sh
python -I -B -m unittest discover -s tools -p test_export.py
python -I -B tools/export.py 939c4cdc331d08bf226bc78af30db5697d37845e staging-sorgente
```

Il secondo argomento deve essere una directory inesistente. Usare percorsi assoluti o
relativi senza `..`. I blob provengono dal commit indicato, non da indice, checkout o HEAD.
La selezione sorgenti deve coincidere con quella di BASE in tools/export.py. Gli unici extra
sono le copie locali verificate di questo documento, NOTICE.md, licenses/, bootstrap.py,
upstream.sha256 e le regole di esclusione generate.
Per cambiare BASE esaminare prima il diff completo e l'inventario
del nuovo commit, ripetere audit dati personali/segreti, asset e licenze, verificare nuove
estensioni e dipendenze; aggiornare BASE in un commit strumenti separato. Per modifiche al kit
revisionare tutti questi file e aggiornare i digest KIT (SHA-256 con LF) nello strumento, che non è
parte del kit. Il bootstrap viene eseguito ed esportato dagli stessi byte LF verificati.
Non generare automaticamente nuovi pin dal candidato. Il digest del manifest
è anche fissato in bootstrap.py. Verificare sempre gli strumenti da una fonte indipendente.

Solo nella copia viene svuotata la costante fallback YouTube: senza chiave ricavata dalla
pagina alcune anteprime potrebbero non funzionare. Niente workflow, storia, metadati IDE,
handover, log, script release, submodule, archivi DV7 (lasciare disattivato), AAR, JAR,
TTF, classi o fixture PKCS#12. SubtitleCredentialScopeTest richiede una nuova fixture privata.
Restano i PNG e gli XML launcher Kestrel; il generatore non è automatico, richiede
Pillow e Inter ripristinato e sovrascrive le risorse. Fissare anche Pillow prima
di confrontare rigenerazioni. `docs/BUILD.md` documenta il contratto di firma,
non autorizza build o distribuzione. I test statici non richiedono Gradle.
I profili testuali sono conservati. Alcuni link della documentazione originale non sono validi.

## Bootstrap separato, solo per una copia di build privata

Tenere intatto lo snapshot pulito. Prerequisito: clone Git locale completo di
https://github.com/NuvioMedia/NuvioTV.git contenente esattamente il commit indicato sopra;
verificarlo con `git -C /path/NuvioTV cat-file -t 4cb3e3492a1e17a911702e74926bedecd593edea`
(`commit`). Non serve fare checkout. Dalla root della copia di build:

```sh
python -I -B tools/bootstrap.py --apply --repo /path/NuvioTV
python -I -B tools/bootstrap.py --check
```

Nessun download o fallback. Il manifest indipendente elenca SHA-256, byte e percorso di
14 AAR (incluse varianti full, escluso lib-ui), wrapper JAR, tre font, 9 PNG,
29 SVG, vettore Trakt XML, due PEM (hash dei byte PEM, non DER) e 22 sorgenti
elencati in NOTICE.md. La copia pulita non è compilabile da sola. I percorsi di
bootstrap sono esclusi anche nel .gitignore generato. Tutti i blob sono
verificati prima della scrittura esclusiva. `--check` è in sola lettura e fallisce anche
per voci impreviste in app/libs. Non ripetere apply: se un'operazione fallisce scartare
la copia parziale e ripartire in una nuova directory. Non distribuire la copia di build.
I controlli filesystem non proteggono da scrittori concorrenti. Non eseguire gli input
senza review separata: gli hash non attestano sicurezza, ricostruibilità o diritti.

## Prova di integrazione dal checkout strumenti

Usare una cartella temporanea privata nuova, senza oggetti condivisi. Esempio Bash:

```sh
tmp=$(mktemp -d) || exit 1
GIT_TERMINAL_PROMPT=0 git -c credential.helper= clone --no-checkout --depth 1 --branch 1.1.1 https://github.com/NuvioMedia/NuvioTV.git "$tmp/public" || exit 1
NUVIO_PUBLIC_CLONE="$tmp/public" python -I -B -m unittest discover -s tools -p test_export.py -v
```

Su Git Bash convertire il percorso con `cygpath -w`. Il test controlla origin, HEAD
e tag e avvia il bootstrap esportato con Python isolato, prima apply poi check.
Senza variabile il test con clone pubblico viene saltato; gli altri sono offline.

## Aggiornamento sul branch consolidato

1. Fissare lo SHA completo del commit sorgente consolidato, non il nome del branch.
   Confrontare `git ls-tree -r` dei due commit (candidato e upstream) per ogni
   percorso del manifest: solo blob 100644 identici. Se modificato, fermarsi:
   riesaminare e classificare il nuovo sorgente/asset, non ripristinare Nuvio sopra
   file Kestrel. Verificare anche LICENSE, NOTICE, licenze font e attribuzioni in app.
2. Per variazioni approvate verificare da clone indipendente dimensione e SHA-256
   di `git cat-file blob <oid>` senza conversioni. Aggiornare le righe del manifest,
   poi PIN in bootstrap.py, inventario e documentazione (base, modifiche e date).
3. Dopo review aggiornare BASE e i soli digest KIT interessati in export.py
   (inclusi manifest e bootstrap; SHA-256 dei byte con CRLF convertito in LF).
   Ripetere suite isolata, prova con clone e confronto dello snapshot prima/dopo
   bootstrap. Non sostituire i pin per far passare un test fallito.

## Prima di un eventuale rilascio

Riesaminare lo snapshot completo con scansione indipendente di segreti e dati personali;
il pin limita le variazioni, non certifica l'assenza di dati sensibili. Documentare modifiche
e date Kestrel. Vedere [inventario e blocchi APK](../NOTICE.md). Verificare diritti grafici,
notice residue, sorgenti corrispondenti e build native (in particolare MPEG-H, Media3, FFmpeg e Nextlib).
Verificare separatamente
Gradle (wrapper upstream diverso dalla distribuzione configurata 8.13), checksum distribuzione,
Maven/JitPack, SDK/NDK e test. Nessuna validazione APK o approvazione alla distribuzione.
