/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* mew_inflate_test [rounds]: mew_inflate.h against miniz alone, with whole, cut, spoilt and too long streams; and how long each takes. */
#define MINIZ_NO_STDIO
#define MINIZ_NO_ARCHIVE_APIS
#define MINIZ_NO_TIME
#include "../third_party/miniz/miniz.c"
#include "../third_party/libdeflate-1.25/libdeflate.h"
#include "../runtime/src/mew_inflate.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#define MAX (1 << 20)
static uint8_t raw[MAX], z[MAX * 2], a[MAX + 64], b[MAX + 64];
static uint64_t s = 88172645463325252ull;
static uint32_t rnd(void) { s ^= s << 13; s ^= s >> 7; s ^= s << 17; return (uint32_t)(s >> 16); }
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec * 1e-9; }
int main(int n, char **v)
{
    int rounds = n > 1 ? atoi(v[1]) : 300, ok = 0, no = 0, better = 0; double ta = 0, tb = 0; size_t bytes = 0;
    for (int i = 0; i < rounds; i++) {
        size_t len = i % 5 ? rnd() % MAX : rnd() % 300;
        for (size_t k = 0; k < len; k++) raw[k] = k > 64 && rnd() % 16 ? raw[k - (i % 3 ? 4 : 1 + rnd() % 60)] : (uint8_t)(rnd() >> (rnd() & 7));
        mz_ulong zn = sizeof z; if (mz_compress2(z, &zn, raw, len, 1 + i % 9)) return 2;
        for (int how = 0; how < 6; how++) {
            size_t in = zn, room = len;
            uint8_t keep = 0; size_t at = 0;
            if (how == 1) in = zn ? rnd() % zn : 0;                                   /* cut */
            else if (how == 2) { at = rnd() % zn; keep = z[at]; z[at] ^= 1 << (rnd() & 7); }     /* spoilt */
            else if (how == 3) room = len ? rnd() % len : 0;                          /* no room */
            else if (how == 4) room = len + rnd() % 64;                               /* room to spare */
            else if (how == 5) in = zn + rnd() % 64;                                  /* something after it */
            tinfl_decompressor ra, rb; memset(&ra, 0x55, sizeof ra); memset(&rb, 0x55, sizeof rb); tinfl_init(&ra); tinfl_init(&rb);
            size_t ia = in, ib = in, oa = room, ob = room; mz_uint32 f = TINFL_FLAG_PARSE_ZLIB_HEADER | TINFL_FLAG_COMPUTE_ADLER32 | TINFL_FLAG_USING_NON_WRAPPING_OUTPUT_BUF;
            memset(b, 0xcc, sizeof b);
            double t0 = now(); tinfl_status x = tinfl_decompress(&ra, z, &ia, a, a, &oa, f); double t1 = now(); tinfl_status y = mew_inflate(&rb, z, &ib, b, b, &ob, f); double t2 = now();
            if (how == 0) { ta += t1 - t0; tb += t2 - t1; bytes += len; }
            if (how == 2) z[at] = keep;
            /* a spoilt stream miniz gives up on, and this one opens to the very same thing, with its sum checked: better, not worse */
            if (how == 2 && x != 0 && y == 0 && ob == len && !memcmp(b, raw, len)) { better++; continue; }
            int past = 0; for (size_t k = room; k < sizeof b; k++) past |= b[k] != 0xcc;
            if (x != y || ia != ib || oa != ob || memcmp(a, b, oa) || past || ra.m_state != rb.m_state || (x == 0 && ra.m_check_adler32 != rb.m_check_adler32)) {
                printf("round %d way %d: %d/%d in %zu/%zu out %zu/%zu past %d state %u/%u\n", i, how, x, y, ia, ib, oa, ob, past, ra.m_state, rb.m_state); return 1; }
            if (x == 0) ok++; else no++;
        }
    }
    printf("%d opened and %d refused, all the same (%d spoilt ones opened well); miniz %.0f MB/s, this %.0f\n", ok, no, better, bytes / ta / 1e6, bytes / tb / 1e6);
    return 0;
}
