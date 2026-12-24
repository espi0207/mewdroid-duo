#!/bin/sh
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
# mod_library.sh <out.jar>: builds ModLibraryTest for a device (Android's own JSON). Then:
#   adb push out.jar /data/local/tmp/t.jar && adb shell CLASSPATH=/data/local/tmp/t.jar app_process / ch.plum.mewgenics.ModLibraryTest [seconds]
set -e; cd "$(dirname "$0")/.."; sdk=${ANDROID_HOME:-/sdk}; o=$(mktemp -d); s=app/src/main/java/ch/plum/mewgenics
bt=$(ls -d "$sdk"/build-tools/* | tail -1); jar=$(ls "$sdk"/platforms/*/android.jar | tail -1)
# the one thing ModLibrary wants from Mods, which needs the app
printf 'package ch.plum.mewgenics; final class Mods { static final String NAME = ".mewdroid-name"; static java.io.File withMark(java.io.File d, String m) { return null; } }' > "$o/Mods.java"
javac -nowarn -encoding UTF-8 -source 11 -target 11 -cp "$jar" -d "$o/c" "$s/ModZip.java" "$s/ModLibrary.java" "$o/Mods.java" test/ModLibraryTest.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$1" $(find "$o/c" -name '*.class'); rm -rf "$o"
