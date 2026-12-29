/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The achievements' way to Steam: a short session when there is something to say, and none the rest of the time. It does not
 * say "playing", so it neither throws the account out of a game on the PC nor counts hours. */
#ifndef STEAM_LINK_H
#define STEAM_LINK_H
#include <stddef.h>
#include <stdint.h>
enum { STEAM_LINK_OFF, STEAM_LINK_BUSY, STEAM_LINK_OK, STEAM_LINK_NO_NET, STEAM_LINK_SIGN_IN_AGAIN, STEAM_LINK_NOT_OWNED };
/** The token is copied, and wiped at the end. The waiting list is steam_game.c's. */
int steam_link_start(uint32_t app, uint64_t account, const char *token, const char *device, const char *waiting_list);
void steam_link_hurry(void);              /* the game goes to the background: say now what there is to say */
void steam_link_stop(void);
int steam_link_state(int *waiting);
/** Whether the account has the game: 1, 0, or -1 when Steam does not say. Not while the thread runs. */
int steam_link_owns(uint32_t app, uint64_t account, const char *token);
/** One session, start to end. For the thread, and for the tests. */
int steam_link_once(uint32_t app, uint64_t account, const char *token);
/** Where to leave Steam's last answer about the achievements, whole (Badges.java reads it). NULL or "": nowhere. */
void steam_link_keep(const char *file);
#endif
