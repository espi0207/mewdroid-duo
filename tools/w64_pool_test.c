/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The heap of the game (runtime/src/k32_sync.c with w64_pool.c) with many threads that free each other's blocks:
 *   F="-Iruntime/include -Iruntime/src -DW64_LAZY_JIT -w tools/w64_pool_test.c runtime/src/k32_sync.c runtime/src/w64_pool.c -lpthread
 *      -no-pie -Wl,-z,lazy,--unresolved-symbols=ignore-all"        (the rest of the runtime is not called)
 *   gcc -O2 -fsanitize=thread -o /tmp/pool $F && /tmp/pool 2
 *   gcc -O2 -o /tmp/pool $F && /tmp/pool 40
 * Each block is full of a number of its own while it is in use, so two owners, or a header on top of the data, show up. */
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
void w64_register(const void *t) { (void)t; }        /* the only thing of the runtime that k32_sync.c calls at the start, */
void w64_log(const char *f, ...) { (void)f; }        /* and when it opens the arena */
extern void *w64_heap_alloc(size_t n);
extern void  w64_heap_free(void *p);
extern void *w64_heap_realloc(void *p, size_t n);
extern void *w64_local_alloc(size_t n);         /* zeroed */

enum { SHARED = 4096, THREADS = 12, ROUNDS = 4 };
typedef struct { uint32_t *p; size_t n; uint32_t tag; } blk;
static struct { pthread_mutex_t mu; blk b; } g_sh[SHARED];
static long g_bad, g_ops, g_each = 300000;

static size_t size_of(uint64_t r)
{
    switch (r % 16) {
    case 0: return 960 + (r >> 8) % 140;            /* around the last size of the pool */
    case 1: return (r >> 8) % 5000;                 /* and of the thread's cache */
    case 2: return (r >> 8) % 90000;                /* and the big ones */
    default: return (r >> 8) % 200;
    }
}
static void fill(blk *b) { for (size_t i = 0; i < b->n / 4; i++) b->p[i] = b->tag; }
static int whole(const blk *b, size_t n) { for (size_t i = 0; i < n / 4; i++) if (b->p[i] != b->tag) return 0; return 1; }
static void bad(const char *what, size_t n) { if (__atomic_fetch_add(&g_bad, 1, __ATOMIC_RELAXED) < 8) printf("FAIL %s, %zu bytes\n", what, n); }

static void *worker(void *a)
{
    uint64_t r = 88172645463325252ull ^ ((uint64_t)(uintptr_t)a * 0x9E3779B97F4A7C15ull);
    for (long k = 0; k < g_each; k++) {
        r ^= r << 13; r ^= r >> 7; r ^= r << 17;
        blk n = { 0 };
        n.n = size_of(r >> 13); n.tag = (uint32_t)(r >> 32) | 1;
        if (r & 64) {
            n.p = w64_local_alloc(n.n);
            for (size_t i = 0; i < n.n; i++) if (((uint8_t *)n.p)[i]) { bad("zeroed block is not", n.n); break; }
        } else n.p = w64_heap_alloc(n.n);
        if (!n.p || ((uintptr_t)n.p & 15)) { bad("no block, or not aligned", n.n); continue; }
        fill(&n);
        int s = (int)((r >> 20) % SHARED);
        pthread_mutex_lock(&g_sh[s].mu); blk o = g_sh[s].b; g_sh[s].b = n; pthread_mutex_unlock(&g_sh[s].mu);
        if (!o.p) continue;
        if (!whole(&o, o.n)) bad("somebody wrote on it", o.n);
        if ((r & 0x700) == 0) {
            size_t m = size_of(r >> 27), had = o.n;
            o.p = w64_heap_realloc(o.p, m ? m : 1); o.n = m;
            if (!o.p || !whole(&o, m < had ? m : had)) bad("realloc lost something", had);
            else fill(&o);
        }
        w64_heap_free(o.p);
    }
    __atomic_fetch_add(&g_ops, g_each, __ATOMIC_RELAXED);
    return NULL;
}

int main(int argc, char **argv)
{
    int rounds = argc > 1 ? atoi(argv[1]) : ROUNDS;
    for (int i = 0; i < SHARED; i++) pthread_mutex_init(&g_sh[i].mu, NULL);
    struct timespec t0, t1;
    clock_gettime(CLOCK_MONOTONIC, &t0);
    for (int k = 0; k < rounds; k++) {              /* the threads end and others begin, as in the game's loader */
        pthread_t t[THREADS];
        for (long i = 0; i < THREADS; i++) pthread_create(&t[i], NULL, worker, (void *)(i + 1 + 100L * k));
        for (int i = 0; i < THREADS; i++) pthread_join(t[i], NULL);
    }
    clock_gettime(CLOCK_MONOTONIC, &t1);
    printf("%ld blocks, %ld wrong, %.0f ns each\n", g_ops, g_bad, ((double)(t1.tv_sec - t0.tv_sec) * 1e9 + (double)(t1.tv_nsec - t0.tv_nsec)) / (double)g_ops);
    return g_bad != 0;
}
