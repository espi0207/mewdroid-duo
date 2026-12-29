/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What android/native/steam asks of the port it is in: random numbers, wiping, a line in the log, and who hears that the
 * game has given an achievement. */
#include <errno.h>
#include <jni.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/random.h>
#include "android_steam_tls.h"
#include "steam_game.h"

extern void w64_log(const char *fmt, ...);
extern int (*w64_steam_achievement)(const char *name);          /* runtime/src/steam.c */

int sec_random(void *p, size_t n) {
  uint8_t *b = p;
  while (n) { ssize_t k = getrandom(b, n > 256 ? 256 : n, 0); if (k < 0 && errno == EINTR) continue; if (k <= 0) return 0; b += k; n -= (size_t)k; }
  return 1;
}
void sec_wipe(void *p, size_t n) { memset(p, 0, n); __asm__ volatile("" : : "r"(p) : "memory"); }       /* the compiler may not leave it out */
void isaac_log(const char *f, ...) { char b[400]; va_list a; va_start(a, f); vsnprintf(b, sizeof b, f, a); va_end(a); w64_log("%s", b); }

/* Those just given, for the notice on the screen. The game gives them from its own thread. */
static pthread_mutex_t g_m = PTHREAD_MUTEX_INITIALIZER; static char g_new[16][64]; static unsigned g_in, g_out;
static int gives(const char *name) {
  int k = steam_game_unlock(name);
  if (k == 1) { pthread_mutex_lock(&g_m); if (g_in - g_out < 16) snprintf(g_new[g_in++ % 16], 64, "%s", name); pthread_mutex_unlock(&g_m); }
  return k;
}
int steam_port_given(char name[64]) {
  pthread_mutex_lock(&g_m); int k = g_in != g_out; if (k) memcpy(name, g_new[g_out++ % 16], 64); pthread_mutex_unlock(&g_m); return k;
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *x) { (void)x; android_steam_jni_init(vm); w64_steam_achievement = gives; return JNI_VERSION_1_6; }
