/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* ISteamUserStats013 as the game sees it: its achievements, on the account that has signed in in the menu. */
#ifndef STEAM_GAME_H
#define STEAM_GAME_H
#include "steam_stats.h"
#define STEAM_GAME_METHODS 44
/** Before the game starts. account 0: nobody has signed in, and the game sees no achievements interface, as always. */
void steam_game_begin(uint32_t app, uint64_t account, const char *waiting_list);
int steam_game_on(void);
/** One call: a[] are the words on the stack; the bytes they take. */
typedef struct { uint32_t eax, edx; } steam_game_result;
int steam_game_call(unsigned method, const uint32_t *a, void *(*at)(uint32_t), steam_game_result *r);
/** The same as the game giving one, for a game whose calls are not seen from here. 1: new; 0: it was there; -1: no such one, or nobody has signed in. */
int steam_game_unlock(const char *name);
/** For who talks to Steam, on its own thread. */
size_t steam_game_ask(void *out, size_t cap); int steam_game_answer(const void *b, size_t n);
size_t steam_game_store(void *out, size_t cap); int steam_game_stored(const void *b, size_t n);
/** How many wait, and whether one has come since the last time (then it is time to store). */
int steam_game_waiting(int *fresh);
#endif
