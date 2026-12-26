#!/bin/sh
# The Java of the start menu that can be tested without Android. Needs a JDK.
set -e
cd "$(dirname "$0")/.."; O=$(mktemp -d)
javac -encoding UTF-8 -d "$O" android/app/src/main/java/ch/plum/mewgenics/RenderSize.java android/app/src/main/java/ch/plum/mewgenics/FrameRate.java tools/RenderSizeTest.java tools/FrameRateTest.java
java -cp "$O" ch.plum.mewgenics.RenderSizeTest
java -cp "$O" ch.plum.mewgenics.FrameRateTest
