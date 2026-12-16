# Brand wordmark font license

KestrelMobile (`scripts/branding/generate_brand_assets.py` at `da49a5a2`) ships
JetBrains Sans font files, but its repository has no font license file for them and
the font's embedded name table records only:

> Copyright (c) 2020 by Philipp Nurullin. All rights reserved.

Because the license could not be verified for vendoring, JetBrains Sans is not
vendored into KestrelTV. The TV asset generator uses the Inter variable font already
bundled with this repository at `app/src/main/res/font/inter_variable.ttf` (Bold
variation for the wordmark). The font's embedded metadata and
`scripts/branding/licenses/Inter-OFL.txt` identify it as licensed under the SIL
Open Font License 1.1, Copyright 2016 The Inter Project Authors
(https://github.com/rsms/inter).

The generator reads only that repository font and fails explicitly if it is missing;
it never falls back to system fonts.
