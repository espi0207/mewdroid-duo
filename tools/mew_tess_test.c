/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The game's own libtess2 (run as x86-64 code on the PC) against runtime/src/mew_tess.c, on random shapes, bit by bit:
 *   gcc -O2 -ffp-contract=off -DW64_LAZY_JIT -Iruntime/src -o /tmp/tess tools/mew_tess_test.c runtime/src/mew_tess.c runtime/src/mew_build.c -lm
 *   /tmp/tess ref/Mewgenics.exe [shapes] [points per contour]
 * Maps the executable's sections at their addresses (base 0x140000000), so x86-64 Linux only. */
#define _GNU_SOURCE
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <time.h>
#include "mew_build.h"
#include "mew_tess.h"

#define MS __attribute__((ms_abi))
typedef MS void (*guest_add)(void *, uint64_t, const float *, uint64_t, int32_t);
typedef MS int32_t (*guest_run)(void *, uint64_t, uint64_t, uint64_t, uint64_t, const float *);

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
    uint32_t pe, size, entry, stamp;
    uint16_t ns, opt;
    memcpy(&pe, d + 0x3c, 4); memcpy(&ns, d + pe + 6, 2); memcpy(&opt, d + pe + 20, 2);
    memcpy(&size, d + pe + 80, 4); memcpy(&entry, d + pe + 40, 4); memcpy(&stamp, d + pe + 8, 4);
    mew_build = mew_identify(0x140000000ull, size, entry, stamp);
    if (!mew_build) { fprintf(stderr, "not a build this knows\n"); return -1; }
    uint8_t *base = mmap((void *)0x140000000ull, size, PROT_READ | PROT_WRITE | PROT_EXEC,
                         MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED_NOREPLACE, -1, 0);
    if (base != (void *)0x140000000ull) return -1;
    for (int i = 0; i < ns; i++) {
        uint32_t v[4];                                  /* virtual size, address, raw size, offset */
        memcpy(v, d + pe + 24 + opt + 40 * i + 8, 16);
        memcpy(base + v[1], d + v[3], v[2] < v[0] ? v[2] : v[0]);
    }
    free(d);
    return 0;
}

static MS void *g_alloc(void *u, unsigned n) { (void)u; return malloc(n); }
static MS void *g_realloc(void *u, void *p, unsigned n) { (void)u; return realloc(p, n); }
static MS void g_free(void *u, void *p) { (void)u; free(p); }

/* the game's object, as tessNewTess leaves it (that one is not replaced, and calls the CRT of the game) */
#define AT(t, off, type) (*(type *)((uint8_t *)(t) + (off)))

static uint64_t rng = 88172645463325252ull;
static uint64_t rnd(void) { rng ^= rng << 13; rng ^= rng >> 7; rng ^= rng << 17; return rng; }
static double unit(void) { return (double)(rnd() >> 11) * 0x1p-53; }

enum { KINDS = 7, MAXP = 1 << 16 };
static float pt[2 * MAXP + 4];
static int contour(int kind, int n)
{
    double cx = unit() * 400 - 200, cy = unit() * 400 - 200, r = 1 + unit() * 150;
    int k = 0;
    for (int i = 0; i < n && k + 4 < 2 * MAXP; i++) {
        double x, y, a = 6.283185307 * i / n;
        switch (kind) {
        case 0: x = cx + r * cos(a) * (0.5 + unit()); y = cy + r * sin(a) * (0.5 + unit()); break;      /* a blot */
        case 1: x = unit() * 400 - 200; y = unit() * 400 - 200; break;                                  /* crosses itself */
        case 2: x = (double)(rnd() % 12) * 20; y = (double)(rnd() % 12) * 20; break;                    /* repeated points and sides */
        case 3: x = cx + r * cos(a); y = cy + r * sin(a); break;                                        /* a circle */
        case 4: x = (int)(cx * 20 + 20 * r * cos(a) * (0.5 + unit())) / 20.0;                           /* the 1/20 grid of a SWF */
                y = (int)(cy * 20 + 20 * r * sin(a) * (0.5 + unit())) / 20.0; break;
        case 5: x = i < n / 2 ? i : n - i; y = rnd() % 5 ? 0 : unit(); break;                           /* nearly a line */
        default: x = cx * 1e5 + unit(); y = cy * 1e-5 * unit(); }                                       /* far away and thin */
        pt[k++] = (float)x; pt[k++] = (float)y;
        if (rnd() % 30 == 0) { pt[k] = pt[k - 2]; pt[k + 1] = pt[k - 1]; k += 2; }
    }
    return k / 2;
}
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return (double)t.tv_sec * 1e3 + (double)t.tv_nsec * 1e-6; }

int main(int argc, char **argv)
{
    if (argc < 2 || map_exe(argv[1]) != 0) { fprintf(stderr, "usage: %s Mewgenics.exe [shapes] [points]\n", argv[0]); return 2; }
    long shapes = argc > 2 ? atol(argv[2]) : 20000, bad = 0, vertices = 0, none = 0;
    int most = argc > 3 ? atoi(argv[3]) : 60;
    MS void *(*g_new)(void *) = (MS void *(*)(void *))(uintptr_t)(mew_build->tess_out - 0x2a0);    /* tessNewTess, before it */
    guest_add add = (guest_add)(uintptr_t)mew_build->tess_add;
    guest_run run = (guest_run)(uintptr_t)mew_build->tess_run;
    void *alloc[7] = { (void *)(uintptr_t)g_alloc, (void *)(uintptr_t)g_realloc, (void *)(uintptr_t)g_free };
    double tg = 0, th = 0;
    void *g = g_new(alloc);
    for (long t = 0; t < shapes; t++) {
        int nc = (int)(rnd() % 40 ? 1 + rnd() % (rnd() % 4 ? 3 : 12) : 0), kind = (int)(rnd() % KINDS), reverse = rnd() % 8 == 0, cdt = rnd() % 8 == 0;
        float dir[3] = { 0, 0, rnd() % 8 ? 1.f : -1.f };
        uint32_t seen = 0;
        AT(g, 0x40, int32_t) = cdt; AT(g, 0x44, int32_t) = reverse;
        if (rnd() % 16 == 0) { int n = contour(kind, 5); mew_tess_add(1, 0, 0, 0, pt, n); }     /* an object thrown away halfway */
        for (int i = 0; i < nc; i++) {
            int n = rnd() % 50 ? contour(kind, 1 + (int)(rnd() % (unsigned)most)) : 0;
            double a = now();
            add(g, 2, pt, 8, n);
            double b = now();
            if (!mew_tess_add(1, seen, cdt, reverse, pt, n)) { printf("shape %ld: no memory\n", t); bad++; }
            th += now() - b; tg += b - a;
            seen += (uint32_t)n;
            if (AT(g, 0x70, uint32_t) != seen) { printf("shape %ld: the game counts its points in another way\n", t); return 1; }
        }
        struct mew_tess_result r;
        double a = now();
        int rg = run(g, 0, 0, 3, 2, dir);
        double b = now();
        int rh = mew_tess_run(1, seen, dir, &r);
        th += now() - b; tg += b - a;
        int nv = AT(g, 0x88, int32_t), ne = AT(g, 0x98, int32_t), diff = 0;
        if (rg != rh) diff = 1;
        else if (!rg) none++;
        else if (nv != r.nvertices || ne != r.nelements) diff = 2;
        else if (memcmp(AT(g, 0x78, void *), r.vertices, (size_t)nv * 8)) diff = 3;
        else if (memcmp(AT(g, 0x80, void *), r.indices, (size_t)nv * 4) || memcmp(AT(g, 0x90, void *), r.elements, (size_t)ne * 12)) diff = 4;
        if (rg) vertices += nv;
        if (diff && bad++ < 5) printf("shape %ld differs (%d): kind %d, %d contours, reverse %d, cdt %d, returns %d/%d, %d/%d vertices\n",
                                      t, diff, kind, nc, reverse, cdt, rg, rh, nv, r.nvertices);
        mew_tess_done();
    }
    printf("%ld shapes (%ld with nothing to draw), %ld vertices, %ld different; game %.0f ms, host %.0f ms\n", shapes, none, vertices, bad, tg, th);
    return bad != 0;
}
