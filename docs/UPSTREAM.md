# Upstream e provenienza KestrelTV

- **Repository upstream**: `https://github.com/NuvioMedia/NuvioTV` (GPL-3.0).
- **Checkout di riferimento locale**: `NuvioTV` (branch `fork/vela-tv`), HEAD `4cb3e3492a1e17a911702e74926bedecd593edea` = tag `1.1.1`.
- **Clone KestrelTV**: `KestrelTV`, branch `kestrel/main` a `4cb3e3492a1e17a911702e74926bedecd593edea`; `origin` impostato a `https://github.com/NuvioMedia/NuvioTV.git`. Nessun `fetch`, nessun `push`, nessuna pubblicazione.

## 1. Operazioni eseguite sul clone

```bash
git clone --no-hardlinks --no-checkout <percorso>/NuvioTV <percorso>/KestrelTV
cd <percorso>/KestrelTV
git checkout -b kestrel/main 4cb3e3492a1e17a911702e74926bedecd593edea
git remote set-url origin https://github.com/NuvioMedia/NuvioTV.git
```

- Destinazione assente prima del clone (nessuna sovrascrittura); `KestrelTV-baseline` e `NuvioTV` non sono stati modificati.
- `origin/fork/vela-tv` presente nel clone deriva dai ref locali copiati dal sorgente; non è stato usato per fetch/push. Il branch `kestrel/main` non ha tracking upstream configurato.
- La base è il commit/tag stabile `1.1.1`, non `dev`.

## 2. Stato upstream osservato in Fase 0 (fotografia 2026-12-16)

| Ref/Release | SHA | Versione | Note |
|---|---|---|---|
| tag `1.1.1` / upstream `main` | `4cb3e3492a1e17a911702e74926bedecd593edea` | `1.1.1` / `versionCode 1081` | release `releases/latest` non prerelease; base scelta |
| `1.2.0-beta.6` | `2aec00a8e3de71f717c0d75a9d90050e09e92df3` | `1.2.0-beta.6` / `1085` | prerelease; non stabile |
| upstream `dev` | `8551120f2d4c5182c18c19fb7a3aba27b4ea913e` | `1.2.0-beta.7` / `1086` | non taggata/pubblicata; `dev` mobile |

- `default_branch` GitHub = `dev`; `1.1.1` è antenato di `main` e `dev`; `main` non ha commit propri rispetto a `dev` (conteggio `0 1432`).
- Divergenza misurata: `1.1.1..upstream/dev` = **1.432 commit, 1.214 file, +193.651/-22.378**; `1.1.1..1.2.0-beta.6` = 1.081 file, +155.566/-18.693; `beta.6..dev` = 329 file, +39.085/-4.685.
- `versionCode`: `1.1.0=1077`, `1.1.1=1081`, `1.2.0-beta.1=1078` … `beta.6=1085`, `dev=1086`. Il bug di downgrade `beta.3` è documentato in issue #4764 (chiusa); ogni versione fork futura deve avere `versionCode > 1086` per aggiornare sopra `dev`.
- Issue/PR upstream sono state osservate solo tramite API/CLI in Fase 0 (nessun fetch); nessuna copia locale dei commit `dev` successivi a `6ae08514` (riferimento storico del checkout `NuvioTV`).

## 3. Perché `1.1.1` e non `dev`/beta

- `1.1.1` è l'ultimo stabile pubblicato (`prerelease=false`); `1.2.0` stabile non esiste; `beta.6` è prerelease e `dev` è un bersaglio mobile non taggato.
- `dev` contiene fix utili (Trakt 5 min, focus, startup, immagini, low-RAM) ma anche: riflessione su campi privati Media3 in `BitrateAwareLoadControl`; rimozione di `TraktProgressService`; download in build di Usenet/sherpa; ampia superficie nativa; fix MediaTek mergiato e revertito (#5080/#5269); 1.214 file modificati rispetto a 1.1.1.
- Adottare `dev`/beta richiederebbe una decisione esplicita, un commit pinnato (mai il branch) e una matrice di regressione completa; per la foundation TV si congela `1.1.1`.

## 4. Candidati di backport futuro (non eseguiti)

| Candidato | Riferimento | Nota |
|---|---|---|
| Trakt refresh condizionale a 5 min | `dev`: `TraktRefreshPolicy.kt:5-6`, rimozione `TraktProgressService` | Da riprogettare/backportare con test; non adottare l'intero `dev`. |
| `.size()` su logo `GridContentCard` | issue #4817; anche `dev` | Fix piccolo, testabile; KI-08. |
| Fix focus/D-pad e `LightweightCard` riscritto | PR `dev` #5244/#5247/#5257/#5241; diff `LightweightCard` | Da valutare solo dopo test D-pad. |
| Startup deferred/lazy | `dev`: `startDeferredServices`, lifecycle callbacks | Da misurare prima/dopo. |
| Low-RAM/Usenet | `dev`: prefetched `.so` con SHA-256, `native/usenet/licenses/` | Aumenta superficie nativa e download in build; non in foundation. |

Nessun backport è stato applicato in questo task.

## 5. Policy di aggiornamento e sincronizzazione

- **Base stabile**: `kestrel/main` a `4cb3e34`; ogni sync upstream futuro richiede: (1) decisione esplicita su SHA/tag, (2) branch temporaneo, (3) diff/review, (4) test completi e benchmark se tocca performance/player, (5) commit separati. Mai `merge` automatico di `dev`.
- **Updater applicativo**: esclusivo `ErsiZyka/KestrelTV`, fail-closed; nessuna chiamata/download/install se il canale non è autorizzato; nessun riferimento operativo a `NuvioMedia/NuvioTV`. Dettaglio in `ARCHITECTURE.md` §5.4.
- **Fork e GPL**: conservare `LICENSE`, notice upstream e attribuzione Nuvio TV; ogni modifica distribuita deve restare GPL-3.0 con sorgente disponibile. Vedi `AUDIT.md` §7.
- **Nessun push/publish**: `origin` punta all'upstream ma non va usato per push; non eseguire `git push`, `gh release`, upload o fetch impliciti in questa fase. La pubblicazione richiede una decisione separata e un canale autorizzato.
- **Divergenza**: tracciare ogni scostamento rispetto a `4cb3e34` nei documenti/piano; non reintrodurre namespace mobile né servizi/chiavi upstream.
