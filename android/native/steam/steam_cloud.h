/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#pragma once
/* The game's files in the account's Steam Cloud, one session at a time. What goes where is SaveSync.java's business. */
#include <stddef.h>
#include <stdint.h>
#include "cm/native_steamcm.h"
enum { STEAM_CLOUD_OPEN = 0, STEAM_CLOUD_NO_NET = 1, STEAM_CLOUD_SIGN_IN_AGAIN = 2, STEAM_CLOUD_NOT_OWNED = 3 };
/* STEAM_CLOUD_OPEN: until steam_cloud_close, by this same thread, nobody else in the process talks to Steam. */
int steam_cloud_open(uint32_t app, uint64_t account, const char *token);
/* How many there are, all of them in *list (good until the next one), or -1. */
int steam_cloud_list(const isaac_cloud_file **list);
/* 0 or -1. get: the bytes, good until the next call. */
int steam_cloud_get(const char *name, const uint8_t **bytes, size_t *len);
int steam_cloud_put(const char *name, const void *bytes, size_t len);
int steam_cloud_delete(const char *name);
/* Around what goes up and what is deleted: its number, or 0 (not now: another device is at it). Steam has to be told of its end,
 * well or not, or no device can upload for a while: if it cannot be (-1), in another session, with that number. And a file whose
 * upload was cut short is called off, by its name and the SHA-1 it was going to have, or nobody can read it. */
uint64_t steam_cloud_begin(const char *const *up, size_t nup, const char *const *rm, size_t nrm);
int steam_cloud_end(uint64_t batch, int ok);
int steam_cloud_call_off(const char *name, const char *sha_hex);
void steam_cloud_close(void);
/* In the same session, for the player's copy of the game (DepotCopy.java): a service method, or a message of the client and its
 * answer. The eresult (a message has its own inside: 1), or -1. */
int steam_cloud_service(const char *method, const void *ask, size_t n, const void **reply, size_t *len);
int steam_cloud_message(unsigned what, const void *ask, size_t n, unsigned answer, const void **reply, size_t *len);
