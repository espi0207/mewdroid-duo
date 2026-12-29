#!/bin/bash
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
# steam_copy.sh [depot.json]: the player's copy of the game, brought from fake_steam.py on 127.0.0.1: first a made-up game and, if there is a depot.json, that one, whole
# It needs a JDK, gcc and Python's cryptography; RUN goes before what the first two do, if they are somewhere else
set -e; cd "$(dirname "$0")/../../.."; R=$PWD; T=${TMP_COPY:-$(mktemp -d)}; mkdir -p "$T/c"; trap 'kill $(jobs -p) 2>/dev/null; rm -rf "${T:?}"' EXIT; : > "$T/none"; J=android/app/src/main/java/ch/plum/mewgenics
python3 android/test/steam/make_depot.py "$T/game"
echo 'package ch.plum.mewgenics; final class SteamCopy { static native boolean unpack(byte[] in, int n, byte[] out, int len); }' > "$T/SteamCopy.java"
sed -n '/COPY_JNI(unpack)/,/^}/p' android/native/steam/steam_jni.c | sed '1i #include <jni.h>\n#include "steam_unpack.h"\n#define COPY_JNI(name) Java_ch_plum_mewgenics_SteamCopy_##name' > "$T/jni.c"
$RUN bash -c "cd '$R' && javac -nowarn -encoding UTF-8 --release 17 -d '$T/c' $J/DepotCopy.java '$T/SteamCopy.java' android/test/steam/DepotCopyTest.java 2>&1 | grep -v '^Note' ; j=\$(dirname \$(dirname \$(readlink -f \$(which javac)))); gcc -O2 -w -shared -fPIC -I\$j/include -I\$j/include/linux -Iandroid/native/steam '$T/jni.c' android/native/steam/steam_unpack.c third_party/zstd/zstddeclib.c -o '$T/libcopy.so'"
bad=0; p=28740
one() { p=$((p+1)); DEPOT=$2 python3 -I android/test/steam/fake_steam.py $p "$T/none" 686060 $1 > "$T/$p.s" 2>&1 & for i in $(seq 100); do grep -q ready "$T/$p.s" && break; sleep .1; done; echo "== $1"; $RUN bash -c "cd '$T' && java -Xmx${4:-300}m -cp c ch.plum.mewgenics.DepotCopyTest $p $3 '$T/game' '$T/w$p' $5" || { bad=1; grep -v '^sign\|^ready' "$T/$p.s" | tail -5; }; }
for h in ok badcdn dies nokey nocode; do one $h "$T/game/depot.json" $h 300 "$([ $h = ok ] && echo $SMALL)"; done
[ -z "$1" ] || { rm -rf "$T/game"; mkdir "$T/game"; python3 -c "
import json,sys,os
for n,b in json.load(open(sys.argv[1]))['branches'].items(): os.symlink(b['dir'],sys.argv[2]+'/'+n)" "$1" "$T/game"; one ok "$1" big; }
[ $bad = 0 ] && echo "all ok" || { echo BAD; exit 1; }
