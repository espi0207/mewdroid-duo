#!/bin/bash
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
# steam_link.sh <folder with UserGameStatsSchema_*.bin> [seconds of noise]: the achievements' way to Steam, against fake_steam.py on 127.0.0.1
cd "$(dirname "$0")/../../native"; S=$1; N=${2:-25}; T=$(mktemp -d); trap 'kill $(jobs -p) 2>/dev/null; rm -rf "$T"' EXIT
gcc -std=gnu11 -g -O1 -fsanitize=address,undefined -fno-sanitize-recover=all -D_GNU_SOURCE -DSTEAM_OWN -w -Isteam -Isteam/cm $(ls steam/*.c | grep -v "jni\|steam_port\|unpack") steam/cm/native_steam{cm,proto,auth}.c steam/cm/native_{sha1,zip}.c ../test/steam/steam_link_test.c -lz -lpthread -o "$T/link" || exit 1
one() { # how port app "state waiting" "what Steam must have heard" achievements...
  local k=$1 p=$2 a=$3 want=$4 heard=$5; shift 5; python3 -I ../test/steam/fake_steam.py $p "$S/UserGameStatsSchema_$a.bin" $a $k > $T/$p.s 2>&1 & local q=$!; for i in $(seq 50); do grep -q ready $T/$p.s && break; sleep .1; done
  timeout 40 $T/link $p $T/$p.l $a "$@" > $T/$p.o 2>&1; kill $q
  local own=-1; case $k in ok|stale|silent|evilhost) own=1;; notowned) own=0;; esac
  if grep -q "^$want waiting" $T/$p.o && grep -qx -- "owns $own" $T/$p.o && { [ "$heard" = nothing ] && ! grep -q token $T/$p.s || grep -qF -- "$heard" $T/$p.s; } && ! grep -q 'token to' <(grep -v 'cm1.steamserver.net' $T/$p.s); then echo "good  $k $a"; else echo "BAD   $k $a: $(tail -3 $T/$p.o | tr '\n' ' ') / $(tail -2 $T/$p.s | tr '\n' ' ')"; fi; }
one ok 28601 250900 "state 2, 0" "store {1: 27, 2: 1, 7: 1000}" 1 5 33 & one ok 28608 686060 "state 2, 0" "store {2: 1}" class_unlock_fighter_ability class_unlock_thief_colorless_ability &
one notowned 28602 250900 "state 5, 1" "token to" 5 & one refused 28603 250900 "state 4, 1" "token to" 5 & one stale 28604 250900 "state 2, 0" "store {1: 1073741851" 5 & one silent 28605 250900 "state 3, 1" "token to" 5 & one evilhost 28606 250900 "state 2, 0" "store {1: 27" 5 & one evilonly 28607 250900 "state 3, 1" nothing 5 &
# and what it leaves for the screen, read by Badges.java
python3 -I ../test/steam/fake_steam.py 28609 "$S/UserGameStatsSchema_686060.bin" 686060 ok > $T/b.s 2>&1 & B=$!; sleep 1; KEEP=$T/kept timeout 40 $T/link 28609 $T/b.l 686060 class_unlock_tank_ability > $T/b.o 2>&1; kill $B
javac -d $T/j ../app/src/main/java/ch/plum/mewgenics/Badges.java ../test/BadgesTest.java && java -cp $T/j ch.plum.mewgenics.BadgesTest $T/kept; ls $T | grep kept
noise() { python3 -I ../test/steam/fake_steam.py $1 "$S/UserGameStatsSchema_250900.bin" 250900 noise:$1$RANDOM > $T/n$1 2>&1 & local q=$! n=0 bad=0 end=$((SECONDS+N)); sleep 1; while [ $SECONDS -lt $end ]; do timeout 40 $T/link $1 $T/l$1 250900 5 > $T/o$1 2>&1; [ $? = 0 ] || { bad=$((bad+1)); grep -m3 'ERROR\|runtime error\|#1 ' $T/o$1; }; n=$((n+1)); done; kill $q; echo "$([ $bad = 0 ] && grep -q "session with" "$T/n$1" && echo good || echo BAD)  noise: $n sessions, $bad broken"; }
for p in 28611 28612 28613 28614; do noise $p & done; wait 2>/dev/null
