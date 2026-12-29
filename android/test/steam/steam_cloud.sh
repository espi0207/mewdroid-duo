#!/bin/bash
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
# steam_cloud.sh [seconds of noise]: the saves' way to Steam Cloud, against fake_steam.py on 127.0.0.1
cd "$(dirname "$0")/../../native"; N=${1:-25}; T=$(mktemp -d); trap 'kill $(jobs -p) 2>/dev/null; rm -rf "${T:?}"' EXIT; : > "$T/none"
gcc -std=gnu11 -g -O1 -fsanitize=address,undefined -fno-sanitize-recover=all -D_GNU_SOURCE -DSTEAM_OWN -w -Isteam -Isteam/cm $(ls steam/*.c | grep -v "jni\|steam_port\|unpack") steam/cm/native_steam{cm,proto,auth}.c steam/cm/native_{sha1,zip}.c ../test/steam/steam_cloud_test.c -lz -lpthread -o "$T/cloud" || exit 1
one() { python3 -I ../test/steam/fake_steam.py $2 "$T/none" 250900 $1 > "$T/$2.s" 2>&1 & local q=$!; for i in $(seq 50); do grep -q ready "$T/$2.s" && break; sleep .1; done; timeout 50 "$T/cloud" $2 $1 > "$T/$2.o" 2>&1 || { echo "BAD  $1"; grep -v '^\[' "$T/$2.o" | tail -12; tail -5 "$T/$2.s"; }; grep '^good' "$T/$2.o"; if grep -q "outside its batch" "$T/$2.s"; then echo "BAD  $1: outside its batch"; fi; kill $q; }
P=(); p=28700; for h in ok many putfails cut late notowned refused; do p=$((p+1)); one $h $p & P+=($!); done
noise() { python3 -I ../test/steam/fake_steam.py $1 "$T/none" 250900 noise:$1$RANDOM > "$T/n$1" 2>&1 & local q=$! n=0 b=0 end=$((SECONDS+N)); sleep 1; while [ $SECONDS -lt $end ]; do timeout 40 "$T/cloud" $1 noise > "$T/o$1" 2>&1; [ $? = 0 ] || { b=$((b+1)); grep -m3 'ERROR\|runtime error\|#1 ' "$T/o$1"; }; n=$((n+1)); done; kill $q; echo "$([ $b = 0 ] && grep -q "session with" "$T/n$1" && echo good || echo BAD)  noise: $n sessions, $b broken"; }
for p in 28711 28712 28713 28714 28715 28716; do noise $p & P+=($!); done; wait "${P[@]}" 2>/dev/null
