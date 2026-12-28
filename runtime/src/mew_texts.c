/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* While it is the player's turn, the game writes again in every frame the name and the description of each button of the
 * fight (abilities, items, passives), shown or not. Before each of them it fills a table with some forty words about the
 * cat that has the turn: its name, he or she, his or her… Always the same cat, so always the same words: thousands of
 * small allocations a frame, that on a phone are the drop in frame rate "when it is my turn" (issues #5 and #13).
 *
 * Here the table is filled once per frame and unit. It is filled again as soon as
 *   - a new frame starts,
 *   - the text is about another unit, or the unit has another cat behind,
 *   - anybody else writes one of those words (all of it goes through one function of the game, text_set).
 * The two functions are found by their code in a build nobody has listed. w64_jit.c calls this.
 * W64_TEXTS=full leaves the game as it is; W64_TEXTS=check fills the table always and logs any difference. */
#include "mew_texts.h"
#include <string.h>

enum { WORDS = 96 };
static struct {
    uint64_t unit, cat, word[WORDS], value[WORDS];
    int n, full, valid, inside;
} g;

static uint64_t rd(const uint8_t *p) { uint64_t v; memcpy(&v, p, 8); return v; }
/* an MSVC std::wstring: up to 7 characters inside, else a pointer */
static uint64_t hash(const uint8_t *s)
{
    uint64_t n = rd(s + 0x10), h = 0xcbf29ce484222325ull;
    const uint8_t *p = rd(s + 0x18) > 7 ? (const uint8_t *)(uintptr_t)rd(s) : s;
    for (uint64_t i = 0; i < 2 * n; i++) h = (h ^ p[i]) * 0x100000001b3ull;
    return h;
}
/* {Catname} and {catname}: for a unit that is no cat the game writes these two without text_set */
static int is_name(const uint8_t *s)
{
    static const char a[] = "{catname}";
    if (rd(s + 0x10) != 9) return 0;
    const uint8_t *p = (const uint8_t *)(uintptr_t)rd(s);       /* nine characters: never inside */
    for (int i = 0; i < 9; i++) if (p[2 * i + 1] || (p[2 * i] | (i == 1 ? 0x20 : 0)) != (uint8_t)a[i]) return 0;
    return 1;
}

void mew_texts_frame(void) { g.valid = g.inside = 0; }
int mew_texts_ready(uint64_t unit, uint64_t cat) { return g.valid && !g.inside && g.unit == unit && g.cat == cat; }
void mew_texts_begin(uint64_t unit, uint64_t cat) { g.unit = unit; g.cat = cat; g.n = g.full = g.valid = 0; g.inside = 1; }
void mew_texts_end(int ok) { g.valid = ok && g.inside && !g.full; g.inside = 0; }
void mew_texts_set(const uint8_t *word, const uint8_t *value)
{
    if (!g.inside && !g.valid) return;
    uint64_t h = hash(word);
    int i = 0;
    while (i < g.n && g.word[i] != h) i++;
    if (!g.inside) { if (i < g.n || is_name(word)) g.valid = 0; return; }
    if (i == WORDS) { g.full = 1; return; }                     /* more words than expected: never skip */
    if (i == g.n) g.n++;
    g.word[i] = h;
    g.value[i] = value ? hash(value) : 0;
}
uint64_t mew_texts_sum(void)
{
    uint64_t s = (uint64_t)g.n;
    for (int i = 0; i < g.n; i++) s = (s ^ g.word[i] ^ g.value[i] * 31) * 0x100000001b3ull;
    return s;
}
