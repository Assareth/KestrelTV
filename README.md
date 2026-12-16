<div align="center">

  <img src="assets/brand/app_logo_wordmark.png" alt="KestrelTV" width="300" />

  <p>
    KestrelTV is a community fork of Nuvio TV focused on the Android TV experience.
    <br />
    It retains the upstream GPL-3.0 codebase and local-first setup.
  </p>

</div>

## Project status

KestrelTV adapts its identity and TV branding from the KestrelMobile visual language: charcoal `#0B0C0E`, coral `#FF5A5F`, light coral `#FFB4B8`, and text `#F4F4F5`. The internal `com.nuvio.tv` namespace, playback stack, and local-first workflow are left unchanged.

Installation on TV hardware or emulators, playback, DRM, D-pad behaviour, and performance are **NOT TESTED** for this fork in this repository.

## Build from source

```bash
git clone https://github.com/ErsiZyka/KestrelTV.git
cd KestrelTV
./gradlew :app:assembleFullDebug
```

KestrelTV uses Kotlin, Jetpack Compose, TV Material 3, and Media3. Development requires Android Studio, a JDK, and the Android SDK.

Brand assets are generated deterministically from the Kestrel glyph with `python scripts/branding/generate_tv_brand_assets.py` (Pillow required; no system fonts are used). See `scripts/branding/FONT_LICENSE.md` for the font licensing decision and `scripts/branding/licenses/Inter-OFL.txt` for the OFL text.

## License and upstream attribution

KestrelTV is licensed under the [GNU General Public License v3.0](./LICENSE). It is an independent fork of [Nuvio TV](https://github.com/NuvioMedia/NuvioTV), which is also licensed under GPL-3.0; upstream copyright, attribution, and service credits are preserved.
