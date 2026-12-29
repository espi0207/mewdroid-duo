# License and attribution

MewDroid Duo, Copyright (C) 2026 espi0207 and contributors.

**From version 0.5.2 on, the program MewDroid Duo is free software under the GNU General Public License, version 3 or (at your
option) any later version** (see [`LICENSE`](LICENSE)). It comes without any warranty.

## What is not under the GPL: the mods by espi0207

From version 0.8.0 on, the five classes in `android/app/src/main/assets/own/` (Hacker, Grandmaster, Chef, Handyman and Pyromaniac) are
a separate work that comes next to the app. **Copyright (C) 2026 espi0207. All rights reserved.**

- Playing with them and showing them in videos and screenshots needs no permission.
- Sharing them, changing them or using any part of them needs written permission first, asked for in an issue, and always with the
  credit that the license says.
- If you publish your own version of the app, delete what is in that folder. The app builds and works without it.

The whole text: [`LICENSE-MODS.md`](android/app/src/main/assets/own/LICENSE-MODS.md). The code of the app that puts them in the game
(`OwnMods.java`, `w64_own.c`, `tools/`) is under the GPL like the rest.

## What stays under the MIT license

- The original port, `mewgenics-android` by **zwaetschge**, © 2026 zwaetschge. That repository is no longer online.
- Everything in MewDroid Duo up to and including 0.5.1, contributions by **TeeFynster** included.
- The changes contributed by **ysosrsss** (#7, #8).
- The game's switch for hiding the interface of a fight (`interfaz` in `android/native/android_main.c`): where it is was found by **Maximiliano
  Cortés**, for MewDroid DS.

You can still take those parts under the MIT license, from the versions that had it: [`LICENSE-MIT.txt`](LICENSE-MIT.txt).

## What comes from MewDroid DS

[MewDroid DS](https://github.com/MaximilianoCortes/mewdroid-DS), Copyright (C) 2026 **Maximiliano Cortés** and contributors, is a version of
MewDroid Duo under the same license, GPL 3 or later. From it come, rewritten for this app: moving cats between rooms from the second screen
(calling the game's own function, in `android/native/android_main.c`), filtering by several mutations and by room and what each mutation does
(`panel-web/panel.js`), and the D-pad shortcuts (`DPad.java`).

## The Steam client is under version 3 only

`android/native/steam/cm/` and the files that go with it come from **erofey88**'s isaac-repentance-plus-native-aarch64 v1.2, under the GNU GPL 3.0,
with changes: see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). A program that has them is under version 3 of the GPL.

## If you share your own version

Please do, that is what the license is for. The GPL asks you to:

- leave out the mods by espi0207 (see above);
- publish the complete source code of what you share, under the GPL too, an APK included;
- keep the copyright and license notices;
- say that you changed it, and when.

## Additional terms (GPL section 7), for the parts by espi0207

- **7(b):** keep the attribution "Based on MewDroid Duo by espi0207, https://github.com/espi0207/mewdroid-duo" in the README and, if
  the app has an "About" text or similar, there too.
- **7(c):** do not misrepresent where it comes from. A modified version has to be marked as different from the original.
- **7(e):** the license gives no right to use the name "MewDroid Duo" or its logo as the name or logo of another app.

And a request, so that both apps can be installed and nobody mixes them up: use your own name, icon and application id
(`MEW_APP_ID`), not `io.github.espi0207.mewdroidduo`.

## Running the game

As an additional permission under section 7, the parts by espi0207 may be combined with the program of your own copy of
Mewgenics, on your own device, without the GPL applying to the game.

Mewgenics © Glaiel Games / Edmund McMillen and Tyler Glaiel. Neither the game, its code nor its data are part of this
repository or covered by its license. Third-party components: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
