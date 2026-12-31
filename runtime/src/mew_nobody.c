/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* A hit can come from nobody: its first field, who makes it, is empty, and the game itself checks that in many places. Some
 * effects do not: "only if it is an enemy" asks the one who hits whose side it is on, and with nobody there the game closed
 * (read at 0x98). Here those effects get the answer that the game gives when it finds no side: no friend and no enemy. */
#include "cpu64.h"
#include "mew_build.h"
#include <string.h>

extern void w64_heap_free(void *p);
extern void w64_log(const char *fmt, ...) __attribute__((format(printf, 1, 2)));

enum { MET = 0x5c, MET_BIT = 4 };           /* in the hit: the last condition was met, so its "Else" is not for now */

/* The ones that read the source without looking first, with the answer: 1, the condition is met but what is inside also needs somebody. */
static const struct { const char *name; uint8_t met; } k_effects[] = {
    { "Conditional_Enemy", 0 }, { "Conditional_Ally", 0 }, { "Conditional_NotEnemy", 1 }, { "Conditional_NotAlly", 1 },
    { "Conditional_IsSelf", 0 }, { "Conditional_Adjacent", 0 }, { "Conditional_SourceHasStatus", 0 },
    { "ContextualHeal", 0 }, { "DamageOrHealConditionally", 0 }, { "BonusDamageBasedOnDistance", 0 }, { "ChanceGroup", 0 },
    { "ForceMoveNonAlliesInRangeTowardsTile", 0 },
};

/* 0: not one of them; 1: skip it; 2: skip it as met */
int mew_effect_needs_source(const char *name, size_t len)
{
    for (unsigned i = 0; i < sizeof k_effects / sizeof *k_effects; i++)
        if (strlen(k_effects[i].name) == len && !memcmp(name, k_effects[i].name, len)) return 1 + k_effects[i].met;
    return 0;
}

int mew_effect_nobody(uint64_t name, uint64_t hit)
{
    if (!name || !hit) return 0;
    uint64_t len = rd64(name + 16), cap = rd64(name + 24);
    const char *t = (const char *)(uintptr_t)(cap > 15 ? rd64(name) : name);    /* std::string of MSVC */
#ifdef MEW_TEST_NOBODY
    { extern char *getenv(const char *);
      if (getenv("MEW_NOBODY") && len == 17 && !memcmp(t, "Conditional_Enemy", 17)) { w64_log("[prueba] %.17s sin dueño", t); wr64(hit, 0); }
      if (getenv("MEW_NOGUARD")) return 0; }
#endif
    if (rd64(hit)) return 0;
    int r = mew_effect_needs_source(t, len);
    if (!r) return 0;
    w64_log("[nobody] %.*s", (int)len, t);
    if (!strncmp(t, "Conditional_", 12)) wr8(hit + MET, (uint8_t)((rd8(hit + MET) & ~MET_BIT) | (r == 2 ? MET_BIT : 0)));
    if (cap > 15) w64_heap_free((void *)(uintptr_t)rd64(name));
    wr64(name + 16, 0); wr64(name + 24, 15); wr8(name, 0);
    return 1;
}
