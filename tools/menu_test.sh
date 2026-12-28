#!/bin/sh
# The Java of the start menu that can be tested without Android. Needs a JDK.
set -e
cd "$(dirname "$0")/.."; O=$(mktemp -d)
{ echo "package ch.plum.mewgenics; final class MewSave {"; sed -n '/static byte\[\] lz4(/,/^    }/p' android/app/src/main/java/ch/plum/mewgenics/MewSave.java; echo "}"; } > "$O/MewSave.java"      # only what opens a cat: the rest is Android
javac -encoding UTF-8 -d "$O" android/app/src/main/java/ch/plum/mewgenics/RenderSize.java android/app/src/main/java/ch/plum/mewgenics/FrameRate.java android/app/src/main/java/ch/plum/mewgenics/OwnMods.java android/app/src/main/java/ch/plum/mewgenics/ModFit.java tools/ModFitTest.java android/app/src/main/java/ch/plum/mewgenics/SaveWhole.java tools/SaveWholeTest.java android/app/src/main/java/ch/plum/mewgenics/ModZip.java tools/RenderSizeTest.java tools/FrameRateTest.java tools/OwnModsTest.java tools/SaveModsTest.java android/app/src/main/java/ch/plum/mewgenics/SaveMods.java "$O/MewSave.java"
java -cp "$O" ch.plum.mewgenics.RenderSizeTest
java -cp "$O" ch.plum.mewgenics.FrameRateTest
java -cp "$O" ch.plum.mewgenics.OwnModsTest android/app/src/main/assets/own
java -cp "$O" ch.plum.mewgenics.ModFitTest android/app/src/main/assets/own "$@"      # with folders of the game, each version it has to fit: folder version number
java -cp "$O" ch.plum.mewgenics.SaveModsTest
java -cp "$O" ch.plum.mewgenics.SaveWholeTest
