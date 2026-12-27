/* w64_readahead.c against read() and lseek(): the same bytes, results and positions.
 *   cc -O2 -pthread -Iruntime/src tools/w64_readahead_test.c runtime/src/w64_readahead.c runtime/src/w64_weather.c -o t && ./t <folder> */
#define _GNU_SOURCE
#include "w64_readahead.h"
#include <fcntl.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define CHECK(x) do { if (!(x)) { printf("FAILS line %d: %s\n", __LINE__, #x); exit(1); } } while (0)
static char path[512];
static unsigned rnd(unsigned *s) { *s ^= *s << 13; *s ^= *s >> 17; *s ^= *s << 5; return *s; }
#define SIZE (3 * 1048576 + 1234)

static void walk(unsigned s, int writes)
{
    static __thread unsigned char a[400000], b[400000];
    int f = open(path, O_RDONLY), g = open(path, O_RDONLY), w = writes ? open(path, O_WRONLY) : -1;
    w64_ra *r = w64_ra_new(f);
    CHECK(f >= 0 && g >= 0 && r);
    for (int i = 0; i < 60000; i++) {
        unsigned k = rnd(&s) % 100;
        if (k < 80) {
            size_t n = k < 60 ? 4096 : k < 70 ? rnd(&s) % 9000 : k < 78 ? rnd(&s) % 70000 : rnd(&s) % sizeof a;
            memset(a, 0xAA, n); memset(b, 0xAA, n);
            ssize_t x = w64_ra_read(r, a, n), y = read(g, b, n);
            CHECK(x == y && !memcmp(a, b, n));
        } else if (k < 96 || !writes) {
            int wh = (int)(rnd(&s) % 3);
            off_t d = (off_t)(rnd(&s) % (SIZE + 9000));
            if (wh == 1) d = (off_t)(rnd(&s) % 40000) - 20000;
            if (wh == 2) d = -d + 4000;
            CHECK(w64_ra_seek(r, d, wh) == lseek(g, d, wh));
        } else {
            unsigned v[64]; for (int j = 0; j < 64; j++) v[j] = rnd(&s);
            off_t at = (off_t)(rnd(&s) % (SIZE - sizeof v));
            if (k == 99) at = lseek(g, 0, SEEK_CUR) + 5000;      /* right in what is read ahead */
            if (at + (off_t)sizeof v > SIZE) at = 0;
            CHECK(pwrite(w, v, sizeof v, at) == (ssize_t)sizeof v);
            w64_ra_wrote();
        }
        CHECK(w64_ra_seek(r, 0, SEEK_CUR) == lseek(g, 0, SEEK_CUR));
    }
    w64_ra_free(r); close(f); close(g); if (w >= 0) close(w);
}
static void *th(void *p) { walk((unsigned)(size_t)p * 7919u + 1, 0); return NULL; }

/* several threads with one handle: each block of the file goes to exactly one of them */
static w64_ra *sh; static _Atomic unsigned got[SIZE / 4096 + 1];
static void *share(void *p)
{
    unsigned char b[4096]; (void)p;
    while (w64_ra_read(sh, b, sizeof b) == (ssize_t)sizeof b) { unsigned q; memcpy(&q, b, 4); CHECK(q < SIZE / 4096); got[q]++; }
    return NULL;
}

int main(int c, char **v)
{
    snprintf(path, sizeof path, "%s/ra-test.bin", c > 1 ? v[1] : ".");
    int f = open(path, O_CREAT | O_TRUNC | O_RDWR, 0600); unsigned s = 5;
    CHECK(f >= 0);
    unsigned char *m = malloc(SIZE);
    for (size_t i = 0; i < SIZE; i++) m[i] = (unsigned char)rnd(&s);
    for (unsigned q = 0; q < SIZE / 4096; q++) memcpy(m + q * 4096, &q, 4);
    CHECK(write(f, m, SIZE) == SIZE);
    CHECK(!w64_ra_new(f));                                  /* open for writing: not ours */
    pthread_t t[6];
    int g = open(path, O_RDONLY); sh = w64_ra_new(g);
    for (int i = 0; i < 6; i++) pthread_create(&t[i], NULL, share, NULL);
    for (int i = 0; i < 6; i++) pthread_join(t[i], NULL);
    for (unsigned q = 0; q < SIZE / 4096; q++) CHECK(got[q] == 1);
    close(g);                                               /* an error of the file arrives as such */
    CHECK(w64_ra_seek(sh, 0, SEEK_SET) == 0); w64_ra_wrote();
    unsigned char b[16]; CHECK(w64_ra_read(sh, b, 16) == -1); w64_ra_free(sh);
    for (size_t i = 0; i < 6; i++) pthread_create(&t[i], NULL, th, (void *)(i + 1));
    for (int i = 0; i < 6; i++) pthread_join(t[i], NULL);
    for (unsigned i = 0; i < 6; i++) walk(i * 31 + 7, 1);
    CHECK(ftruncate(f, 1000) == 0); g = open(path, O_RDONLY); CHECK(!w64_ra_new(g));
    free(m); close(g); close(f); unlink(path); puts("all right");
}
