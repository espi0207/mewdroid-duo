/* w64_weather.c: only the rates of the weather change, they take the same room, and it does not matter how the file is read.
 *   cc -O2 -fsanitize=address,undefined -pthread -Iruntime/src tools/w64_weather_test.c runtime/src/w64_weather.c runtime/src/w64_readahead.c -o t
 *   ./t <folder>                       with a small made-up resources.gpak
 *   ./t <resources.gpak> <folder>      with the game's: leaves there both texts, before and after */
#include "w64_readahead.h"
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#define CHECK(x) do { if (!(x)) { printf("FAILS line %d: %s\n", __LINE__, #x); exit(1); } } while (0)

static void text(const char *in, const char *want)
{
    w64_edits x = { 0 }; char b[1024]; size_t n = strlen(in);
    CHECK(strlen(want) == n && n < sizeof b);
    char *exact = malloc(n ? n : 1); memcpy(exact, in, n);      /* no zero at the end: it must not look further */
    w64_weather_text(&x, exact, n, 1000); free(exact);
    memcpy(b, in, n + 1);
    if (x.n) w64_edits_apply(&x, b, 1000, n);
    if (strcmp(b, want)) { printf("FAILS\n  %s\n  %s\n", b, want); exit(1); }
}

static void through(const char *path, int rounds)       /* the same bytes for any size and order of the reads */
{
    int f = open(path, O_RDONLY); CHECK(f >= 0);
    w64_edits *x = w64_weather_gpak(f), *y = w64_weather_gpak(f); CHECK(x && y && x->n == y->n);
    CHECK(lseek(f, 0, SEEK_CUR) == 0);
    w64_ra *r = w64_ra_new(f); CHECK(r); w64_ra_edits(r, x);
    unsigned s = 7;
    for (int i = 0; i < rounds; i++) {
        static char a[90000], b[90000];
        s = s * 1103515245u + 12345u; size_t n = (s >> 8) % 3 ? 4096 : (s >> 12) % sizeof a;
        s = s * 1103515245u + 12345u; off_t at = y->lo - 100000 + (off_t)((s >> 4) % (size_t)(y->hi - y->lo + 200000)); if (at < 0) at = 0;
        if (i % 3) at = w64_ra_seek(r, 0, SEEK_CUR); else CHECK(w64_ra_seek(r, at, SEEK_SET) == at);
        ssize_t k = pread(f, b, n, at); CHECK(k >= 0); w64_edits_apply(y, b, at, (size_t)k);
        CHECK(w64_ra_read(r, a, n) == k && !memcmp(a, b, (size_t)k));
    }
    w64_ra_free(r); free(y); close(f);
}

static void put(FILE *f, const char *name, uint32_t size) { uint16_t l = (uint16_t)strlen(name); fwrite(&l, 2, 1, f); fwrite(name, 1, l, f); fwrite(&size, 4, 1, f); }

int main(int c, char **v)
{
    CHECK(c > 1);
    if (c > 2) {
        int f = open(v[1], O_RDONLY); CHECK(f >= 0);
        w64_edits *x = w64_weather_gpak(f); CHECK(x);
        size_t n = (size_t)(x->hi - x->lo) + 4000; char *b = malloc(n), p[512]; off_t at = x->lo - 2000;
        CHECK(pread(f, b, n, at) == (ssize_t)n);
        for (int k = 0; k < 2; k++) { snprintf(p, sizeof p, "%s/%s.txt", v[2], k ? "after" : "before"); FILE *o = fopen(p, "wb"); CHECK(o); if (k) w64_edits_apply(x, b, at, n); fwrite(b, 1, n, o); fclose(o); }
        printf("%d changes\n", x->n); free(b); free(x); close(f); through(v[1], 4000); puts("ok"); return 0;
    }
    text("Snow {\n emit_rate 200\n emit_amount 1\n}", "Snow {\n emit_rate 100\n emit_amount 1\n}");
    text("Snow{emit_rate 100}", "Snow{emit_rate 50 }");
    text("Blood { emit_rate 200 }", "Blood { emit_rate 200 }");                                  /* not the weather */
    text("SnowMan { emit_rate 200 } test { movieclip Snow emit_rate 200 }", "SnowMan { emit_rate 200 } test { movieclip Snow emit_rate 200 }");
    text("Snow { //emit_rate 200\n /* } emit_rate 200 */ emit_rate 200 }", "Snow { //emit_rate 200\n /* } emit_rate 200 */ emit_rate 100 }");
    text("Snow { scripts { P { emit_rate 200 } } emit_rate 200//30\n }", "Snow { scripts { P { emit_rate 200 } } emit_rate 100//30\n }");
    text("Snow { emit_rate [100 200] }", "Snow { emit_rate [100 200] }");
    text("Snow { emit_rate .5 } Rain { emit_rate 1 }", "Snow { emit_rate .5 } Rain { emit_rate 1 }");
    text("Rain { combo [RainB RainM] } RainB { emit_rate 1000 }", "Rain { combo [RainB RainM] } RainB { emit_rate 500  }");
    text("Snow { emit_rate", "Snow { emit_rate"); text("Snow { emit_rate 9", "Snow { emit_rate 5"); text("/*", "/*"); text("Snow { \"a\\", "Snow { \"a\\"); text("}}}] /", "}}}] /"); text("", "");

    char p[512]; snprintf(p, sizeof p, "%s/weather-test.gpak", v[1]);
    static char big[1500000]; memset(big, 'x', sizeof big);
    const char *a = "Snow {\n emit_rate 200\n}\nBlood {\n emit_rate 200\n}\n", *b = "SnowB { emit_rate 100 }";
    FILE *f = fopen(p, "wb"); CHECK(f); uint32_t n = 5; fwrite(&n, 4, 1, f);
    put(f, "a.png", sizeof big); put(f, "data/particles.gon", (uint32_t)strlen(a)); put(f, "mid", 9000); put(f, "data/particles2d.gon", (uint32_t)strlen(b)); put(f, "z", 100000);
    fwrite(big, 1, sizeof big, f); fputs(a, f); fwrite(big, 1, 9000, f); fputs(b, f); fwrite(big, 1, 100000, f); fclose(f);
    through(p, 60000);
    int d = open(p, O_RDONLY); w64_edits *x = w64_weather_gpak(d); CHECK(x && x->n == 2); free(x); close(d);
    CHECK(!truncate(p, 30)); d = open(p, O_RDONLY); CHECK(!w64_weather_gpak(d)); close(d);        /* cut short */
    CHECK(!truncate(p, 0)); d = open(p, O_RDONLY); CHECK(!w64_weather_gpak(d)); close(d);
    unlink(p); puts("ok"); return 0;
}
