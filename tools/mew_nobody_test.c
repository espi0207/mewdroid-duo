/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* Effects of a hit that comes from nobody (runtime/src/mew_nobody.c):
 *   gcc -O1 -fsanitize=undefined,address -Iruntime/src -Iruntime/include -o /tmp/nobody tools/mew_nobody_test.c && /tmp/nobody */
#include "../runtime/src/mew_nobody.c"
#include <stdio.h>
#include <stdlib.h>

static int bad, n;
static void check(int ok, const char *what) { n++; if (!ok) { bad++; printf("FAIL %s\n", what); } }
void w64_log(const char *fmt, ...) { (void)fmt; }
void w64_heap_free(void *p) { free(p); }

/* the effect, who hits, the byte of the conditions before -> skipped?, the byte after */
static void one(const char *name, uint64_t who, int met, int skipped, int after)
{
    uint64_t hit[32] = { who }, s[4] = { 0, 0, strlen(name), 15 };
    if (s[2] > 15) { s[3] = 31; s[0] = (uint64_t)(uintptr_t)strcpy(malloc(32 + s[2]), name); } else memcpy(s, name, s[2]);
    uint64_t was = s[0];
    ((uint8_t *)hit)[MET] = (uint8_t)met;
    int r = mew_effect_nobody((uint64_t)(uintptr_t)s, (uint64_t)(uintptr_t)hit);
    check(r == skipped, name);
    check(((uint8_t *)hit)[MET] == after, name);
    check(hit[0] == who, "who hits is not touched");
    if (r) check(s[2] == 0 && s[3] == 15, "its name is freed, as the game does");
    else { check(s[0] == was, "its name is for the game to free"); if (s[3] > 15) free((void *)(uintptr_t)s[0]); }
}

int main(void)
{
    one("Conditional_Enemy", 0, 0xff, 1, 0xfb);
    one("Conditional_Enemy", 0, 0x01, 1, 0x01);
    one("Conditional_Enemy", 0x1000, 0xff, 0, 0xff);
    one("Conditional_Ally", 0, 4, 1, 0);
    one("Conditional_NotEnemy", 0, 0, 1, 4);
    one("Conditional_NotAlly", 0, 0x08, 1, 0x0c);
    one("ChanceGroup", 0, 4, 1, 4);
    one("ContextualHeal", 0, 0, 1, 0);
    one("Bleed", 0, 4, 0, 4);
    one("Else", 0, 0, 0, 0);
    one("Conditional_Enem", 0, 4, 0, 4);
    one("Conditional_EnemyWithALongerName", 0, 4, 0, 4);
    one("", 0, 4, 0, 4);
    check(!mew_effect_nobody(0, 0), "nothing at all");
    if (bad) printf("%d of %d failed\n", bad, n); else printf("%d checks OK\n", n);
    return bad != 0;
}
