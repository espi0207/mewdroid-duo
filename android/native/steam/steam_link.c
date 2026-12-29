/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#include "steam_link.h"
#include "steam_game.h"
#include "cm/native_steamcm.h"
#include <pthread.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

extern void sec_wipe(void *p, size_t n); extern void isaac_log(const char *f, ...);
enum { GET = 818, GOT = 819, STORE = 5466, STORED = 821 };
static pthread_mutex_t g_m = PTHREAD_MUTEX_INITIALIZER; static pthread_cond_t g_c = PTHREAD_COND_INITIALIZER; static pthread_t g_t;
static struct { uint32_t app; uint64_t account; char token[1024]; int run, hurry, state; } g;

/* one at a time talks to Steam: the client has one set of buffers */
pthread_mutex_t steam_one = PTHREAD_MUTEX_INITIALIZER;
static char g_keep[600];
void steam_link_keep(const char *file) { snprintf(g_keep, sizeof g_keep, "%s", file ? file : ""); }
/* Beside the old one and then in its place. The menu and the game are two processes, and either may be at it: each has its own beside. */
static void keep(const void *b, size_t n) {
  if (!g_keep[0]) return;
  char p[640]; snprintf(p, sizeof p, "%s.%d", g_keep, (int)getpid()); FILE *f = fopen(p, "wb"); if (!f) return;
  int ok = fwrite(b, 1, n, f) == n; ok &= !fclose(f); if (!ok || rename(p, g_keep)) remove(p);
}

static int once(uint32_t app, uint64_t account, const char *token) {
  isaac_steam_transport t; char err[200] = ""; uint8_t b[2048]; const void *r; size_t n, l;
  if (isaac_steamcm_open(account, token, 12000, &t, err, sizeof err)) { isaac_log("[steam] %s", err); return isaac_steamcm_token_refused() ? STEAM_LINK_SIGN_IN_AGAIN : STEAM_LINK_NO_NET; }
  int state = STEAM_LINK_NO_NET, own = t.owns(t.state, app, err, sizeof err);
  if (own == 0) state = STEAM_LINK_NOT_OWNED;              /* an account without the game gets nothing from here */
  else if (own == 1) for (int again = 0; again < 3; ++again) {
    if (!(n = steam_game_ask(b, sizeof b)) || isaac_steamcm_exchange(GET, b, n, GOT, 20000, &r, &l, err, sizeof err) || steam_game_answer(r, l)) break;
    keep(r, l);
    if (!(n = steam_game_store(b, sizeof b))) { state = STEAM_LINK_OK; break; }
    if (isaac_steamcm_exchange(STORE, b, n, STORED, 20000, &r, &l, err, sizeof err)) break;
    int k = steam_game_stored(r, l);
    if (!k) {                                              /* they are there: once more, for the day and hour Steam gives them */
      state = STEAM_LINK_OK;
      if ((n = steam_game_ask(b, sizeof b)) && !isaac_steamcm_exchange(GET, b, n, GOT, 20000, &r, &l, err, sizeof err) && !steam_game_answer(r, l)) keep(r, l);
      break;
    }
    if (k < 0) break;                                      /* k == 1: something changed meanwhile; look again and say it again */
  }
  if (state == STEAM_LINK_NO_NET) isaac_log("[steam] %s", err[0] ? err : "not the answer that was expected");
  t.close(t.state); return state;
}
int steam_link_once(uint32_t app, uint64_t account, const char *token) { pthread_mutex_lock(&steam_one); int s = once(app, account, token); pthread_mutex_unlock(&steam_one); return s; }
int steam_link_owns(uint32_t app, uint64_t account, const char *token) {
  isaac_steam_transport t; char err[200] = ""; if (isaac_steamcm_open(account, token, 12000, &t, err, sizeof err)) { isaac_log("[steam] %s", err); return -1; }
  int own = t.owns(t.state, app, err, sizeof err); if (own < 0) isaac_log("[steam] %s", err);
  t.close(t.state); return own;
}
static void *work(void *x) {
  (void)x; int wait = 0, fails = 0; pthread_mutex_lock(&g_m);
  while (g.run) {
    if (wait && !g.hurry) { struct timespec t; clock_gettime(CLOCK_REALTIME, &t); t.tv_sec += 5; pthread_cond_timedwait(&g_c, &g_m, &t); wait -= 5; if (wait < 0) wait = 0; if (!g.run) break; }
    int fresh, n = steam_game_waiting(&fresh); if (fresh && !fails && wait > 15) wait = 15;    /* those that come together go together */
    if (g.state != STEAM_LINK_OFF && !n && g.state == STEAM_LINK_OK) { g.hurry = 0; wait = 3600; continue; }
    if (wait && !g.hurry) continue;
    g.hurry = 0; g.state = STEAM_LINK_BUSY; uint32_t app = g.app; uint64_t who = g.account; pthread_mutex_unlock(&g_m);
    int s = steam_link_once(app, who, g.token); pthread_mutex_lock(&g_m); g.state = s;
    if (s == STEAM_LINK_SIGN_IN_AGAIN || s == STEAM_LINK_NOT_OWNED) break;                     /* asking again would change nothing */
    if (s == STEAM_LINK_OK) { fails = 0; wait = 3600; } else { if (fails < 6) ++fails; wait = 30 << fails; }
  }
  sec_wipe(g.token, sizeof g.token); pthread_mutex_unlock(&g_m); return NULL;
}
int steam_link_start(uint32_t app, uint64_t account, const char *token, const char *device, const char *list) {
  if (!account || !token || !*token || strlen(token) >= sizeof g.token) return 0;
  steam_link_stop(); steam_game_begin(app, account, list); isaac_steamcm_device(device); pthread_mutex_lock(&g_m);
  g.app = app; g.account = account; strcpy(g.token, token); g.hurry = 0; g.state = STEAM_LINK_OFF; g.run = !pthread_create(&g_t, NULL, work, NULL); int ok = g.run; pthread_mutex_unlock(&g_m); return ok;
}
void steam_link_hurry(void) { pthread_mutex_lock(&g_m); if (g.run && steam_game_waiting(NULL)) { g.hurry = 1; pthread_cond_signal(&g_c); } pthread_mutex_unlock(&g_m); }
void steam_link_stop(void) { pthread_mutex_lock(&g_m); int was = g.run; g.run = 0; pthread_cond_signal(&g_c); pthread_mutex_unlock(&g_m); if (was) pthread_join(g_t, NULL); }
int steam_link_state(int *waiting) { pthread_mutex_lock(&g_m); int s = g.state; pthread_mutex_unlock(&g_m); if (waiting) *waiting = steam_game_waiting(NULL); return s; }
