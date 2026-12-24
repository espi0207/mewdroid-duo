/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#include "steam_game.h"
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER; static steam_stats g_s; static int g_on, g_fresh; static char g_file[600];

/* The list is written whole beside the old one and then put in its place: a battery that dies leaves one of the two. */
static void keep(void) {
  static char t[STATS_ACHIEVEMENTS * STATS_NAME + 64]; char p[640]; size_t n = stats_save(&g_s, t, sizeof t); if (!n || !g_file[0]) return;
  snprintf(p, sizeof p, "%s.new", g_file); FILE *f = fopen(p, "wb"); if (!f) return;
  int ok = fwrite(t, 1, n, f) == n && !fflush(f) && !fsync(fileno(f)); ok &= !fclose(f); if (ok) rename(p, g_file); else remove(p);
}
void steam_game_begin(uint32_t app, uint64_t account, const char *list) {
  pthread_mutex_lock(&g_lock); stats_begin(&g_s, app, account); g_on = account != 0; g_fresh = 0; snprintf(g_file, sizeof g_file, "%s", list ? list : "");
  if (app == 250900) stats_number(&g_s, "version", 1000);
  FILE *f = g_on && g_file[0] ? fopen(g_file, "rb") : NULL; if (f) { static char t[STATS_ACHIEVEMENTS * STATS_NAME + 64]; size_t n = fread(t, 1, sizeof t, f); fclose(f); g_fresh = stats_load(&g_s, t, n) > 0; }
  pthread_mutex_unlock(&g_lock);
}
static int name_of(const char *p, char out[STATS_NAME]) { if (!p) return 0; size_t n = strnlen(p, STATS_NAME); if (!n || n == STATS_NAME) return 0; memcpy(out, p, n); out[n] = 0; return 1; }
int steam_game_on(void) { return g_on; }
/* with the lock held */
static int unlock(const char *p) { char n[STATS_NAME]; if (!name_of(p, n)) return -1; int k = stats_unlock(&g_s, n); if (k == 1) { g_fresh = 1; keep(); } return k; }
int steam_game_unlock(const char *p) { pthread_mutex_lock(&g_lock); int k = g_on ? unlock(p) : -1; pthread_mutex_unlock(&g_lock); return k; }
#define AT(i) (a[i] ? at(a[i]) : NULL)
int steam_game_call(unsigned m, const uint32_t *a, void *(*at)(uint32_t), steam_game_result *r) {
  /* the bytes each one takes from the stack: a wrong one breaks the game, so all are here, used or not */
  static const uint8_t BYTES[STEAM_GAME_METHODS] = {8, 8, 8, 8, 16, 8, 4, 4, 12, 0, 4, 8, 12, 0, 4, 8, 16, 16, 16, 20, 4, 12, 4, 8, 8, 8, 8, 20, 16, 24, 24, 16, 0, 0, 16, 20, 8, 4, 8, 8, 12, 12, 12, 12};
  char n[STATS_NAME]; r->eax = r->edx = 0; if (m >= STEAM_GAME_METHODS) return 0;
  pthread_mutex_lock(&g_lock);
  switch (m) {
  case 1: if (name_of(AT(0), n) && !strcmp(n, "version") && a[1]) { uint32_t v = 1000; memcpy(at(a[1]), &v, 4); r->eax = 1; } break;    /* always the good one: with another, the game asks for all to be wiped */
  case 3: r->eax = 1; break;
  case 5: if (name_of(AT(0), n) && a[1]) { *(uint8_t *)at(a[1]) = (uint8_t)stats_has(&g_s, n); r->eax = 1; } break;
  case 6: r->eax = unlock(AT(0)) >= 0; break;
  case 9: r->eax = 1; break;
  /* 7, ClearAchievement, and 20, ResetAllStats: never. The daily run's tables, from 21 on: this is not the PC game, and its times do not belong there. */
  }
  pthread_mutex_unlock(&g_lock); return BYTES[m];
}
size_t steam_game_ask(void *o, size_t c) { pthread_mutex_lock(&g_lock); size_t n = g_on ? stats_ask(&g_s, o, c) : 0; pthread_mutex_unlock(&g_lock); return n; }
int steam_game_answer(const void *b, size_t n) { pthread_mutex_lock(&g_lock); int r = stats_answer(&g_s, b, n); if (!r) { g_fresh = stats_waiting(&g_s) > 0; keep(); } pthread_mutex_unlock(&g_lock); return r; }
size_t steam_game_store(void *o, size_t c) { pthread_mutex_lock(&g_lock); size_t n = stats_store(&g_s, o, c); pthread_mutex_unlock(&g_lock); return n; }
int steam_game_stored(const void *b, size_t n) { pthread_mutex_lock(&g_lock); int r = stats_stored(&g_s, b, n); keep(); pthread_mutex_unlock(&g_lock); return r; }
int steam_game_waiting(int *fresh) { pthread_mutex_lock(&g_lock); int n = stats_waiting(&g_s); if (fresh) { *fresh = g_fresh; g_fresh = 0; } pthread_mutex_unlock(&g_lock); return n; }
