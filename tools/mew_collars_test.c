/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What the pause menu gets when there are more classes than places (runtime/src/mew_collars.c):
 *   gcc -O1 -fsanitize=undefined,address -Iruntime/src -Iruntime/include -o /tmp/collars tools/mew_collars_test.c && /tmp/collars */
#include "../runtime/src/mew_collars.c"
#include <stdio.h>
#include <stdlib.h>

uint64_t w64_image_base, w64_image_size;
static int bad, n;
static void check(int ok, const char *what) { n++; if (!ok) { bad++; printf("FAIL %s\n", what); } }
static const char *text(const uint64_t *s) { return s[3] > 15 ? (const char *)(uintptr_t)s[0] : (const char *)s; }

/* names, separated by spaces -> the list, and what it should be after */
static void list(const char *in, const char *want, const char *what)
{
    char a[2000], out[2000] = ""; strcpy(a, in);
    uint64_t *v = calloc(64, STR); uint64_t k = 0;
    for (char *t = strtok(a, " "); t; t = strtok(NULL, " "), k++) {
        uint64_t *s = v + 4 * k; s[2] = strlen(t); s[3] = s[2] > 15 ? s[2] : 15;
        if (s[2] > 15) s[0] = (uint64_t)(uintptr_t)strdup(t); else memcpy(s, t, s[2]);
    }
    uint64_t vec[3] = { (uint64_t)(uintptr_t)v, (uint64_t)(uintptr_t)(v + 4 * k), (uint64_t)(uintptr_t)(v + 4 * 64) };
    mew_collars_fit((uint64_t)(uintptr_t)vec);
    check(vec[0] == (uint64_t)(uintptr_t)v && vec[2] == (uint64_t)(uintptr_t)(v + 4 * 64), "the memory is the same");
    for (uint64_t s = vec[0]; s < vec[1]; s += STR) { const uint64_t *p = (const uint64_t *)(uintptr_t)s; strncat(out, text(p), p[2]); strcat(out, " "); }
    if (strcmp(out, want)) printf("  %s\n", out);
    check(!strcmp(out, want), what);
}

int main(void)
{
#define G "Fighter Hunter Mage Tank Medic Thief Necromancer Druid Psychic Tinkerer Butcher Monk "
    list("", "", "nothing");
    list("Mage ", "Mage ", "one");
    list(G "Jester ", G "Jester ", "the game's 13 stay as they are");
    list(G "Jester Chef ", G "Jester Chef ", "14 fit");
    list(G "Jester Chef Hacker ", G "Jester Chef ", "15: the last one is left out");
    list("Chef Bomber " G "Hacker Handyman Grandmaster Jester ", G "Jester Chef ", "the game's first, in their order");
    list("A B C D E F G H I J K L M N O P ", "A B C D E F G H I J K L M N ", "16 and none of the game's");
    list("AClassWithAVeryLongName A B C D E F G H I J K L M N O Mage ", "Mage AClassWithAVeryLongName A B C D E F G H I J K L ", "a name that is not in place");
    uint64_t none[3] = { 0, 0, 0 }; mew_collars_fit((uint64_t)(uintptr_t)none); check(!none[1], "an empty list");

    static uint8_t img[4096]; w64_image_base = (uint64_t)(uintptr_t)img; w64_image_size = sizeof img;
    memcpy(img + 100, k_pause, sizeof k_pause);
    check(mew_collars_asked(w64_image_base + 100), "the pause menu");
    check(!mew_collars_asked(w64_image_base + 101) && !mew_collars_asked(w64_image_base + 4090) && !mew_collars_asked(5), "nobody else");
    printf("%d checks, %d wrong\n", n, bad);
    return bad != 0;
}
