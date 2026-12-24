/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* mew_dxt_test [rounds]: mew_dxt.c against stb_dxt, block by block, on drawings of every kind; and how long each takes. For the device:
 *   clang --target=aarch64-linux-android29 -O2 tools/mew_dxt_test.c -o t -lm, with the flags of android/native/CMakeLists.txt */
#include "../runtime/src/mew_dxt.c"
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#define W 512
#define H 256
static uint8_t in[W * H * 4], a[W * H * 4], b[W * H * 4];
static uint64_t s = 88172645463325252ull;
static uint32_t rnd(void) { s ^= s << 13; s ^= s >> 7; s ^= s << 17; return (uint32_t)(s >> 16); }
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec * 1e-9; }
static void __attribute__((noinline)) ref(void)
{
    for (int y = 0; y < H; y += 4) for (int x = 0; x < W; x += 4) {
        uint8_t k[64];
        for (int r = 0; r < 4; r++) memcpy(k + 16 * r, in + ((y + r) * W + x) * 4, 16);
        stb_compress_dxt_block(a + (y / 4 * W + x) * 4, k, 1, STB_DXT_NORMAL);
    }
}
static void fill(int kind)
{
    for (int y = 0; y < H; y += 4) for (int x = 0; x < W; x += 4) {
        uint32_t c[4] = { rnd(), rnd(), rnd(), rnd() }; int k = kind == 9 ? (int)(rnd() % 9) : kind, dx = rnd() % 33 - 16, dy = rnd() % 33 - 16, base = rnd() & 255, sh = rnd() % 8;
        for (int i = 0; i < 16; i++) {
            uint32_t v; int l;
            switch (k) {
            case 0: v = rnd(); break;                                                                   /* noise */
            case 1: v = c[0]; break;                                                                    /* one color */
            case 2: v = c[rnd() & 1]; break;                                                            /* two */
            case 3: v = c[rnd() & 3]; break;                                                            /* four */
            case 4: l = base + dx * (i & 3) + dy * (i >> 2); l = l < 0 ? 0 : l > 255 ? 255 : l; v = (uint32_t)l * 0x01010101u; break;          /* a slope of grey, alpha with it */
            case 5: v = (c[0] & 0xf8f8f8f8u) | (rnd() & 0x07070707u); break;                            /* almost one color */
            case 6: v = (c[0] & 0xffffff) | (rnd() & 1 ? 0xff000000u : 0); break;                       /* an edge */
            case 7: v = rnd() % 16 ? c[0] : c[0] ^ (1u << (rnd() & 31)); break;                         /* one bit */
            default: v = (rnd() >> sh) & 0x01010101u * (255u >> sh); break;                             /* dark, little */
            }
            memcpy(in + ((y + (i >> 2)) * W + x + (i & 3)) * 4, &v, 4);
        }
    }
}
int main(int n, char **v)
{
    int rounds = n > 1 ? atoi(v[1]) : 200; double ta = 0, tb = 0, ka[10] = { 0 }, kb[10] = { 0 }; long blocks = 0;
    for (int i = 0; i < rounds; i++) {
        fill(i % 10);
        double t0 = now(); ref(); double t1 = now(); mew_dxt5_image(b, in, W, H); double t2 = now();
        ta += t1 - t0; tb += t2 - t1; ka[i % 10] += t1 - t0; kb[i % 10] += t2 - t1; blocks += W * H / 16;
        for (int k = 0; k < W * H; k += 16) if (memcmp(a + k, b + k, 16)) {
            printf("kind %d block %d:", i % 10, k / 16); for (int j = 0; j < 16; j++) printf(" %02x/%02x", a[k + j], b[k + j]); puts(""); return 1;
        }
    }
    for (int k = 0; k < 10; k++) printf("kind %d: %.0f -> %.0f\n", k, ka[k] / blocks * 1e10, kb[k] / blocks * 1e10);
    printf("%ld blocks, all the same; stb %.0f ns a block, this %.0f\n", blocks, ta / blocks * 1e9, tb / blocks * 1e9);
    return 0;
}
