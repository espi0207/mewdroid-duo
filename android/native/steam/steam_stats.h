/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* A Steam account's achievements for one game: what Steam's messages say and what is said back. No network and no game in
 * here, so that it can be tried on its own (android/test/steam_stats_test.c).
 *
 * Two rules it is made around. An achievement is only ever added: there is nothing here that can take one away, and what
 * Steam already had is always in what is sent. And one that the game gave stays on the waiting list, with the account it
 * was earned with, until Steam itself says that it has it. */
#ifndef STEAM_STATS_H
#define STEAM_STATS_H
#include <stddef.h>
#include <stdint.h>

#define STATS_ACHIEVEMENTS 1024
#define STATS_WORDS 64
#define STATS_NAME 64

typedef struct { char name[STATS_NAME]; uint16_t word; uint8_t bit, waiting; } stats_achievement;
typedef struct { uint32_t id, value, sent; uint8_t bits; char name[STATS_NAME]; } stats_word;
typedef struct {
  uint32_t app, crc; uint64_t account; int achievements, words, known;    /* known: Steam has said what the account has */
  stats_achievement a[STATS_ACHIEVEMENTS]; stats_word w[STATS_WORDS];
  char number[STATS_NAME]; uint32_t at_least;              /* see stats_number */
} steam_stats;

void stats_begin(steam_stats *s, uint32_t app, uint64_t account);
/** CMsgClientGetUserStats. Its length, 0 if it does not fit. */
size_t stats_ask(const steam_stats *s, void *out, size_t cap);
/** CMsgClientGetUserStatsResponse. 0, or -1 and nothing of `s` has changed. */
int stats_answer(steam_stats *s, const void *body, size_t len);
/** The game gives one. 1: new, and now waiting; 0: the account had it; -1: Steam has no such achievement. */
int stats_unlock(steam_stats *s, const char *name);
int stats_has(const steam_stats *s, const char *name);
int stats_waiting(const steam_stats *s);
/** A number the account has to have, at least, by the time it has an achievement from here: it goes with the first one.
 * Isaac on the PC wipes the whole account when its "version" is not 1000. */
void stats_number(steam_stats *s, const char *name, uint32_t at_least);
/** CMsgClientStoreUserStats2, with what is waiting. 0: nothing to say, or Steam has not yet said what the account has. */
size_t stats_store(steam_stats *s, void *out, size_t cap);
/** CMsgClientStoreUserStatsResponse. 0: Steam has them; 1: ask again and then store again; -1: refused. */
int stats_stored(steam_stats *s, const void *body, size_t len);
/** The waiting list, to keep between one day and another: "account app\nname\n...". */
size_t stats_save(const steam_stats *s, char *out, size_t cap);
/** Only what was earned with this same account and game. How many came back. */
int stats_load(steam_stats *s, const char *text, size_t len);
#endif
