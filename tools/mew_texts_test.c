/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* When the words about a cat may be left as they are (runtime/src/mew_texts.c):
 *   gcc -O1 -fsanitize=undefined,address -Iruntime/src -o /tmp/texts tools/mew_texts_test.c runtime/src/mew_texts.c && /tmp/texts */
#include <stdio.h>
#include <string.h>
#include "mew_texts.h"

typedef struct { union { uint16_t in[8]; const uint16_t *p; } d; uint64_t n, cap; } Str;     /* MSVC's std::wstring */
static uint16_t store[256][40]; static int used;
static const uint8_t *w(const char *s)
{
    static Str pool[256]; Str *t = &pool[used % 256]; uint16_t *b = store[used++ % 256];
    t->n = strlen(s); t->cap = t->n > 7 ? t->n : 7;
    if (t->n <= 7) b = t->d.in;
    for (size_t i = 0; i <= t->n; i++) b[i] = (uint8_t)s[i];
    if (t->n > 7) t->d.p = b;
    return (const uint8_t *)t;
}
static int n, bad;
static void check(int ok, const char *what) { n++; if (!ok) { bad++; printf("FAIL %s\n", what); } }
static void fill(uint64_t unit, uint64_t cat, const char *name, int ok)
{
    mew_texts_begin(unit, cat);
    mew_texts_set(w("{He}"), w("She")); mew_texts_set(w("{his}"), w("her")); mew_texts_set(w("{Catname's}"), w(name));
    mew_texts_end(ok);
}
int main(void)
{
    mew_texts_frame();
    check(!mew_texts_ready(1, 2), "nothing yet");
    fill(1, 2, "Bisso's", 1);
    check(mew_texts_ready(1, 2), "the same cat, the same frame");
    check(!mew_texts_ready(3, 2), "another unit");
    check(!mew_texts_ready(1, 4), "the unit has another cat");
    mew_texts_set(w("{count}"), w("3"));
    check(mew_texts_ready(1, 2), "a word that is not about the cat");
    mew_texts_set(w("{He}"), w("He"));
    check(!mew_texts_ready(1, 2), "a short word of the cat, written by somebody else");
    fill(1, 2, "Bisso's", 1); mew_texts_set(w("{Catname's}"), w("X"));
    check(!mew_texts_ready(1, 2), "a long word of the cat, written by somebody else");
    fill(1, 2, "Bisso's", 1); mew_texts_set(w("{Catname}"), w("X")); check(!mew_texts_ready(1, 2), "{Catname}");
    fill(1, 2, "Bisso's", 1); mew_texts_set(w("{catname}"), w("X")); check(!mew_texts_ready(1, 2), "{catname}");
    fill(1, 2, "Bisso's", 1); mew_texts_set(w("{catnamX}"), w("X")); check(mew_texts_ready(1, 2), "nine letters, not the name");
    fill(1, 2, "Bisso's", 1); mew_texts_frame(); check(!mew_texts_ready(1, 2), "a new frame");
    fill(1, 2, "Bisso's", 0); check(!mew_texts_ready(1, 2), "the game's function did not end well");
    mew_texts_begin(1, 2); check(!mew_texts_ready(1, 2), "half way"); mew_texts_frame(); mew_texts_end(1); check(!mew_texts_ready(1, 2), "an exception in the middle");
    mew_texts_begin(1, 2); for (int i = 0; i < 97; i++) { char s[16]; snprintf(s, sizeof s, "{w%d}", i); mew_texts_set(w(s), w("a")); } mew_texts_end(1);
    check(!mew_texts_ready(1, 2), "more words than fit");
    fill(1, 2, "Bisso's", 1); uint64_t a = mew_texts_sum(); fill(1, 2, "Bisso's", 1); check(a == mew_texts_sum(), "same words, same sum");
    fill(1, 2, "Ambrosa's", 1); check(a != mew_texts_sum(), "another name, another sum");
    printf("%s  %d checks\n", bad ? "BAD " : "good", n);
    return bad != 0;
}
