/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The game's own functions (run as x86-64 code on the PC) against runtime/src/mew_natives.c, on random inputs:
 *   gcc -O1 -ffp-contract=off -fsanitize=undefined -DW64_LAZY_JIT -Iruntime/src -o /tmp/natives tools/mew_natives_test.c runtime/src/mew_natives.c runtime/src/mew_build.c
 *   /tmp/natives ref/Mewgenics.exe
 * Maps the executable's sections at their addresses (base 0x140000000), so x86-64 Linux only. */
#define _GNU_SOURCE
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include "mew_build.h"

uint64_t *mew_strmap_find(const uint8_t *map, uint64_t *ret, const uint8_t *key, uint64_t hash);
uint32_t mew_memcmp(const void *a, const void *b, size_t n);
typedef uint64_t (__attribute__((ms_abi)) *guest_memcmp)(const void *, const void *, size_t);
typedef uint64_t (__attribute__((ms_abi)) *guest_memmove)(void *, const void *, size_t);
void mew_snd_gain(float *p, uint32_t n, float g);
int mew_snd_mix(uint32_t frames, const float *in, float *out, const float *m);
typedef void (__attribute__((ms_abi)) *guest_gain)(float *, uint32_t, float);
typedef void (__attribute__((ms_abi)) *guest_mix)(uint32_t, uint64_t, uint64_t, const float *, float *, const float *);
typedef uint64_t *(__attribute__((ms_abi)) *guest_find)(const uint8_t *, uint64_t *, const uint8_t *, uint64_t);

static int map_exe(const char *path)
{
    FILE *f = fopen(path, "rb");
    if (!f) return -1;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    uint8_t *d = malloc((size_t)n);
    rewind(f);
    if (fread(d, 1, (size_t)n, f) != (size_t)n) return -1;
    fclose(f);
    uint32_t pe; memcpy(&pe, d + 0x3c, 4);
    uint16_t ns, opt; memcpy(&ns, d + pe + 6, 2); memcpy(&opt, d + pe + 20, 2);
    uint32_t size; memcpy(&size, d + pe + 24 + 56, 4);
    uint32_t entry, stamp; memcpy(&entry, d + pe + 24 + 16, 4); memcpy(&stamp, d + pe + 8, 4);
    mew_build = mew_identify(0x140000000ull, size, entry, stamp);
    if (!mew_build) { fprintf(stderr, "not a build this knows\n"); return -1; }
    uint8_t *base = mmap((void *)0x140000000ull, size, PROT_READ | PROT_WRITE | PROT_EXEC,
                         MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED_NOREPLACE, -1, 0);
    if (base != (void *)0x140000000ull) return -1;
    for (int i = 0; i < ns; i++) {
        const uint8_t *s = d + pe + 24 + opt + 40 * i;
        uint32_t vs, va, rs, ra;
        memcpy(&vs, s + 8, 4); memcpy(&va, s + 12, 4); memcpy(&rs, s + 16, 4); memcpy(&ra, s + 20, 4);
        memcpy(base + va, d + ra, rs < vs ? rs : vs);
    }
    return 0;
}

static uint64_t rng = 88172645463325252ull;
static uint64_t rnd(void) { rng ^= rng << 13; rng ^= rng >> 7; rng ^= rng << 17; return rng; }

/* an MSVC std::string of `len` bytes, all from `alphabet` */
static void make_str(uint8_t *s, size_t len, const char *alphabet)
{
    memset(s, 0, 32);
    uint64_t cap = len > 15 ? len : 15;
    uint8_t *b = s;
    if (len > 15) { b = calloc(1, len + 1); uint64_t p = (uint64_t)(uintptr_t)b; memcpy(s, &p, 8); }
    for (size_t i = 0; i < len; i++) b[i] = (uint8_t)alphabet[rnd() % strlen(alphabet)];
    memcpy(s + 0x10, &len, 8);
    memcpy(s + 0x18, &cap, 8);
}

/* a sample: mostly sound, sometimes silence, something tiny (denormal), huge or infinite */
static float sample(void)
{
    uint64_t r = rnd(); uint32_t u = (uint32_t)(r >> 32);
    float f;
    switch (r % 40) {
    case 0: return 0.0f;
    case 1: return -0.0f;
    case 2: u &= 0x807fffff; break;
    case 3: u = (u & 0x80000000) | 0x7f800000; break;
    case 4: if ((u & 0x7f800000) == 0x7f800000) u ^= 0x00800000; break;
    default: return (float)(int32_t)u * 0x1p-31f;
    }
    memcpy(&f, &u, 4);
    return f;
}
/* the same bits; any NaN is as good as another (which one comes out depends on the order of the operands) */
static int same(const float *a, const float *b, size_t n, int zero)     /* zero: +0 and -0 are the same */
{
    for (size_t i = 0; i < n; i++) if (memcmp(a + i, b + i, 4) && !(zero && a[i] == 0 && b[i] == 0) && !(a[i] != a[i] && b[i] != b[i])) return 0;
    return 1;
}

int main(int argc, char **argv)
{
    if (argc < 2 || map_exe(argv[1]) != 0) { fprintf(stderr, "usage: %s Mewgenics.exe\n", argv[0]); return 2; }
    guest_find game = (guest_find)(uintptr_t)mew_build->strmap_find;
    long tests = 0, bad = 0, found = 0;
    for (int t = 0; t < 4000; t++) {
        uint64_t mask = (16ull << (rnd() % 6)) - 1;               /* 16 .. 512 slots */
        uint8_t *ctrl = malloc(mask + 1 + 16);
        uint8_t *slots = calloc(mask + 1, 40);
        int fill = (int)(rnd() % 100);
        for (uint64_t i = 0; i <= mask; i++) {
            int r = (int)(rnd() % 100);
            ctrl[i] = r < fill ? (uint8_t)(rnd() % 4) : r < fill + 5 ? 0xFE : 0x80;   /* few hash values: many clashes */
            if (ctrl[i] < 0x80) make_str(slots + 40 * i, rnd() % 3 ? rnd() % 6 : 14 + rnd() % 6, "ab");
        }
        ctrl[rnd() % (mask + 1)] = 0x80;                            /* at least one empty: the search ends */
        for (int i = 0; i < 16; i++) ctrl[mask + 1 + i] = ctrl[i & mask];
        uint8_t map[32] = { 0 };
        uint64_t p = (uint64_t)(uintptr_t)ctrl, q = (uint64_t)(uintptr_t)slots;
        memcpy(map, &p, 8); memcpy(map + 8, &q, 8); memcpy(map + 0x18, &mask, 8);
        for (int k = 0; k < 40; k++) {
            uint8_t key[32];
            uint64_t i = rnd() % (mask + 1);
            if (ctrl[i] < 0x80 && rnd() % 2) memcpy(key, slots + 40 * i, 32);   /* a key that is there (shares the bytes) */
            else make_str(key, rnd() % 3 ? rnd() % 6 : 14 + rnd() % 6, "ab");
            uint64_t hash = (rnd() << 7) | (rnd() % 4);
            uint64_t a[2] = { 0x1111, 0x2222 }, b[2] = { 0x1111, 0x2222 };
            uint64_t *ra = game(map, a, key, hash), *rb = mew_strmap_find(map, b, key, hash);
            tests++;
            found += a[1] != 0x2222;
            if (ra != a || rb != b || a[0] != b[0] || a[1] != b[1]) {
                if (bad++ < 5) fprintf(stderr, "differs: mask %llu hash %#llx game %#llx %#llx host %#llx %#llx\n",
                                       (unsigned long long)mask, (unsigned long long)hash, (unsigned long long)a[0],
                                       (unsigned long long)a[1], (unsigned long long)b[0], (unsigned long long)b[1]);
            }
        }
    }
    printf("find: %ld searches (%ld found), %ld different\n", tests, found, bad);
    /* memcmp: every length up to 80 and offset, equal buffers and one differing byte anywhere, either way */
    guest_memcmp gmem = (guest_memcmp)(uintptr_t)mew_build->memcmp;
    long mt = 0, mbad = 0;
    static uint8_t x[160], y[160];
    for (int t = 0; t < 400000; t++) {
        size_t n = rnd() % 81, oa = rnd() % 16, ob = rnd() % 16;
        for (size_t i = 0; i < n; i++) x[oa + i] = y[ob + i] = (uint8_t)rnd();
        if (n && rnd() % 4) { size_t k = rnd() % n; y[ob + k] = (uint8_t)rnd(); if (rnd() % 2) x[oa + k] = 0xFF - y[ob + k]; }
        uint64_t g = gmem(x + oa, y + ob, n), h = mew_memcmp(x + oa, y + ob, n);
        mt++;
        if (g != h && mbad++ < 5) fprintf(stderr, "memcmp differs: n %zu game %#llx host %#llx\n", n, (unsigned long long)g, (unsigned long long)h);
    }
    printf("memcmp: %ld comparisons, %ld different\n", mt, mbad);
    /* memmove: overlapping both ways, with the bytes around it */
    guest_memmove gmov = (guest_memmove)(uintptr_t)mew_build->memmove;
    long vt = 0, vbad = 0;
    static uint8_t p[4096], q[4096];
    for (int t = 0; t < 200000; t++) {
        size_t n = rnd() % 4 ? rnd() % 300 : rnd() % 1800, from = rnd() % 2000, to = rnd() % 2 ? from + rnd() % 64 : rnd() % 2000;
        for (size_t i = 0; i < 32; i++) p[rnd() % sizeof p] = (uint8_t)rnd();
        memcpy(q, p, sizeof p);
        uint64_t g = gmov(p + to, p + from, n);
        memmove(q + to, q + from, n);
        vt++;
        if ((g != (uint64_t)(uintptr_t)(p + to) || memcmp(p, q, sizeof p)) && vbad++ < 5) fprintf(stderr, "memmove differs: n %zu from %zu to %zu\n", n, from, to);
    }
    printf("memmove: %ld moves, %ld different\n", vt, vbad);
    /* the sound engine: any length and alignment, the mix also in place and half on top of itself, with the floats around it */
    guest_gain ggain = (guest_gain)(uintptr_t)mew_build->snd_gain;
    guest_mix gmix = (guest_mix)(uintptr_t)mew_build->snd_mix;
    enum { S = 4400 };
    static float s0[S] __attribute__((aligned(16))), s1[S] __attribute__((aligned(16))), s2[S] __attribute__((aligned(16)));
    long st = 0, sbad = 0, left = 0;
    for (int t = 0; t < 300000; t++) {
        uint32_t n = (uint32_t)(rnd() % 8 ? rnd() % 70 : rnd() % 1025), len = 2 * n + 64;
        for (uint32_t i = 0; i < 2 * len && i < S; i++) s0[i] = sample();
        if (t & 2) for (uint32_t i = 0; i < 2 * len && i < S; ) {       /* silence, in stretches */
            uint32_t k = 1 + (uint32_t)(rnd() % 90);
            if (rnd() % 4) for (uint32_t j = i; j < i + k && j < S; j++) s0[j] = 0;
            i += k;
        }
        memcpy(s1, s0, sizeof s1); memcpy(s2, s0, sizeof s2);
        if (t & 1) {
            uint32_t off = (uint32_t)(rnd() % 8), head = (4 - off % 4) % 4;
            if (n < head) continue;                         /* the game goes past the end: w64_jit.c leaves those to it */
            float g = sample();
            ggain(s1 + off, n, g); mew_snd_gain(s2 + off, n, g);
        } else {
            float m[4] = { sample(), sample(), sample(), sample() };
            uint32_t in = (uint32_t)(rnd() % 8), out = rnd() % 4 ? len + (uint32_t)(rnd() % 8) : rnd() % 2 ? in : in + (uint32_t)(rnd() % 12);
            if (rnd() % 2 == 0 && out < len) { uint32_t k = in; in = out; out = k; }
            gmix(n, 0, 0, s1 + in, s1 + out, m);
            int done = mew_snd_mix(n, s2 + in, s2 + out, m), over = in != out && in < out + 2 * n && out < in + 2 * n;
            if (done == over) { sbad++; fprintf(stderr, "mix: overlap not told, n %u\n", n); }
            if (!done) { left++; if (memcmp(s2, s0, sizeof s0)) sbad++; continue; }      /* w64_jit.c calls the game's */
        }
        st++;
        if (!same(s1, s2, S, !(t & 1)) && sbad++ < 5) fprintf(stderr, "sound differs: %s, n %u\n", t & 1 ? "gain" : "mix", n);
    }
    printf("sound: %ld calls, %ld different, %ld left to the game\n", st, sbad, left);
    return bad != 0 || mbad != 0 || vbad != 0 || sbad != 0;
}
