/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What android/native/steam asks of the port it is in: random numbers, wiping, a line in the log, and who hears that the
 * game has given an achievement. */
#include <errno.h>
#include <jni.h>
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

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *x) { (void)x; android_steam_jni_init(vm); w64_steam_achievement = steam_game_unlock; return JNI_VERSION_1_6; }
