/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#include "steam_cloud.h"
#include <pthread.h>
#include <string.h>

extern void isaac_log(const char *f, ...); extern pthread_mutex_t steam_one;       /* steam_link.c */
static isaac_steam_transport g_t; static int g_open; static uint32_t g_app; static uint8_t g_raw[ISAAC_STEAMCM_MAX_FILE]; static isaac_cloud_file g_files[1000];

static int told(int rc, const char *what, const char *err) { if (rc) isaac_log("[steam] cloud, %s: %s", what, err); return rc ? -1 : 0; }

int steam_cloud_open(uint32_t app, uint64_t account, const char *token) {
  char err[200] = ""; pthread_mutex_lock(&steam_one); g_app = app;
  if (isaac_steamcm_open(account, token, 12000, &g_t, err, sizeof err)) { int again = isaac_steamcm_token_refused(); isaac_log("[steam] cloud: %s", err); pthread_mutex_unlock(&steam_one); return again ? STEAM_CLOUD_SIGN_IN_AGAIN : STEAM_CLOUD_NO_NET; }
  g_open = 1; int own = g_t.owns(g_t.state, app, err, sizeof err); if (own == 1) return STEAM_CLOUD_OPEN;
  if (own < 0) isaac_log("[steam] cloud: %s", err);
  steam_cloud_close(); return own ? STEAM_CLOUD_NO_NET : STEAM_CLOUD_NOT_OWNED;
}
void steam_cloud_close(void) { if (!g_open) return; g_t.close(g_t.state); g_open = 0; pthread_mutex_unlock(&steam_one); }
int steam_cloud_list(const isaac_cloud_file **list) {
  char err[200] = "not open"; size_t n = 0; *list = g_files;
  return told(!g_open || g_t.enumerate(g_t.state, g_app, g_files, sizeof g_files / sizeof *g_files, &n, err, sizeof err), "list", err) ? -1 : (int)n;
}
int steam_cloud_get(const char *name, const uint8_t **bytes, size_t *len) {
  char err[200] = "not open", sha[41]; uint64_t when; *bytes = g_raw; *len = 0;
  return told(!g_open || g_t.download(g_t.state, g_app, name, g_raw, sizeof g_raw, len, sha, &when, err, sizeof err), name, err);
}
int steam_cloud_put(const char *name, const void *bytes, size_t len) {
  char err[200] = "not open"; uint64_t when; return told(!g_open || g_t.upload(g_t.state, g_app, name, bytes, len, &when, err, sizeof err), name, err);
}
int steam_cloud_delete(const char *name) { char err[200] = "not open"; return told(!g_open || isaac_steamcm_cloud_delete(g_app, name, err, sizeof err), name, err); }
uint64_t steam_cloud_begin(const char *const *up, size_t nup, const char *const *rm, size_t nrm) {
  char err[200] = "not open"; uint64_t b = g_open ? isaac_steamcm_batch_begin(g_app, up, nup, rm, nrm, err, sizeof err) : 0; told(!b, "batch", err); return b;
}
int steam_cloud_end(uint64_t batch, int ok) { char err[200] = "not open"; return told(!g_open || isaac_steamcm_batch_end(g_app, batch, ok, err, sizeof err), "batch", err); }
int steam_cloud_call_off(const char *name, const char *sha_hex) { return g_open && !isaac_steamcm_call_off(g_app, name, sha_hex) ? 0 : -1; }
int steam_cloud_service(const char *method, const void *ask, size_t n, const void **reply, size_t *len) {
  char err[200] = "not open"; int r = g_open ? isaac_steamcm_service(method, ask, n, 20000, reply, len, err, sizeof err) : -1; if (r < 0) isaac_log("[steam] %s", err); return r;
}
int steam_cloud_message(unsigned what, const void *ask, size_t n, unsigned answer, const void **reply, size_t *len) {
  char err[200] = "not open"; int r = g_open ? isaac_steamcm_exchange(what, ask, n, answer, 20000, reply, len, err, sizeof err) : -1; if (r < 0) isaac_log("[steam] %s", err); return r ? -1 : 1;
}
