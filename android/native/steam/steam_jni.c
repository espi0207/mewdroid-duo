/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The Steam account, for the menu: SteamAccount.java. The calls that talk to Steam block: never from the screen's thread. */
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "steam_link.h"
#include "cm/native_steamauth.h"
#include "cm/native_steamcm.h"
#include "cm/native_qr.h"
extern void sec_wipe(void *p, size_t n);
#ifdef STEAM_MEWDROID
#define STEAM_JNI(name) Java_ch_plum_mewgenics_SteamAccount_##name
#else
#define STEAM_JNI(name) Java_org_tboi_recomp_SteamAccount_##name
#endif
/* one at a time talks to Steam: the client has one set of buffers */
static pthread_mutex_t g_one = PTHREAD_MUTEX_INITIALIZER; static isaac_steamauth_session g_auth; static int g_open;

/** What the QR code says, or null. */
JNIEXPORT jstring JNICALL STEAM_JNI(begin)(JNIEnv *env, jclass cls, jstring device) {
  (void)cls; char e[200] = ""; const char *d = (*env)->GetStringUTFChars(env, device, NULL); jstring r = NULL; if (!d) return NULL;
  pthread_mutex_lock(&g_one); isaac_steamcm_device(d); g_open = !isaac_steamcm_web_open(e, sizeof e) && !isaac_steamauth_begin(isaac_steamcm_webapi, NULL, d, &g_auth, e, sizeof e);
  if (g_open) r = (*env)->NewStringUTF(env, g_auth.url); else isaac_steamcm_web_close();
  pthread_mutex_unlock(&g_one); (*env)->ReleaseStringUTFChars(env, device, d); return r;
}
/** {"wait"}, {"code", url}, {"over"}, {"none"} (no connection), {"in", account number, its name, token} */
JNIEXPORT jobjectArray JNICALL STEAM_JNI(poll)(JNIEnv *env, jclass cls) {
  (void)cls; static isaac_steamauth_result res; char e[200] = "", id[24]; const char *t[4] = {"over"}; int n = 1; pthread_mutex_lock(&g_one); memset(&res, 0, sizeof res);
  if (g_open) switch (isaac_steamauth_poll(isaac_steamcm_webapi, NULL, &g_auth, &res, e, sizeof e)) {
    case ISAAC_STEAMAUTH_PENDING: t[0] = "wait"; break;
    case ISAAC_STEAMAUTH_NEW_CODE: t[0] = "code"; t[1] = g_auth.url; n = 2; break;
    case ISAAC_STEAMAUTH_APPROVED: snprintf(id, sizeof id, "%llu", (unsigned long long)res.steamid); t[0] = "in"; t[1] = id; t[2] = res.account; t[3] = res.token; n = 4; g_open = 0; break;
    case ISAAC_STEAMAUTH_EXPIRED: g_open = 0; break;
    default: t[0] = "none";
  }
  if (!g_open) isaac_steamcm_web_close();
  jclass sc = (*env)->FindClass(env, "java/lang/String"); jobjectArray a = (*env)->NewObjectArray(env, n, sc, NULL);
  for (int i = 0; a && i < n; ++i) { jstring s = (*env)->NewStringUTF(env, t[i]); (*env)->SetObjectArrayElement(env, a, i, s); (*env)->DeleteLocalRef(env, s); }
  sec_wipe(&res, sizeof res); pthread_mutex_unlock(&g_one); return a;
}
JNIEXPORT void JNICALL STEAM_JNI(forget)(JNIEnv *env, jclass cls) { (void)env; (void)cls; pthread_mutex_lock(&g_one); if (g_open) isaac_steamcm_web_close(); g_open = 0; sec_wipe(&g_auth, sizeof g_auth); pthread_mutex_unlock(&g_one); }
/** The code's squares, row by row, 1 dark. Its side is the square root. */
JNIEXPORT jbyteArray JNICALL STEAM_JNI(squares)(JNIEnv *env, jclass cls, jstring url) {
  (void)cls; const char *u = (*env)->GetStringUTFChars(env, url, NULL); if (!u) return NULL; static __thread uint8_t m[ISAAC_QR_MAX_SIZE * ISAAC_QR_MAX_SIZE]; int n = isaac_qr_encode(u, strlen(u), -1, m); (*env)->ReleaseStringUTFChars(env, url, u);
  if (n <= 0) return NULL;
  jbyteArray a = (*env)->NewByteArray(env, n * n); if (a) (*env)->SetByteArrayRegion(env, a, 0, n * n, (const jbyte *)m); return a;
}
/** 0: Steam has forgotten this device, or had already; -1: it could not be told. */
JNIEXPORT jint JNICALL STEAM_JNI(revoke)(JNIEnv *env, jclass cls, jstring account, jstring token) {
  (void)cls; char e[200] = ""; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL); int r = -1;
  if (a && t) { pthread_mutex_lock(&g_one); r = isaac_steamcm_revoke(strtoull(a, NULL, 10), t, 12000, e, sizeof e) < 0 ? -1 : 0; pthread_mutex_unlock(&g_one); }
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  return r;
}
/** 1: the account has the game; 0: it does not; -1: Steam did not say. */
JNIEXPORT jint JNICALL STEAM_JNI(owns)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token) {
  (void)cls; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL); int r = -1;
  if (a && t) { pthread_mutex_lock(&g_one); r = steam_link_owns((uint32_t)app, strtoull(a, NULL, 10), t); pthread_mutex_unlock(&g_one); }
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  return r;
}
JNIEXPORT jboolean JNICALL STEAM_JNI(start)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token, jstring device, jstring list) {
  (void)cls; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL), *d = (*env)->GetStringUTFChars(env, device, NULL), *l = (*env)->GetStringUTFChars(env, list, NULL);
  int r = a && t && d && l && steam_link_start((uint32_t)app, strtoull(a, NULL, 10), t, d, l);
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  if (d) (*env)->ReleaseStringUTFChars(env, device, d);
  if (l) (*env)->ReleaseStringUTFChars(env, list, l);
  return (jboolean)r;
}
JNIEXPORT void JNICALL STEAM_JNI(hurry)(JNIEnv *env, jclass cls) { (void)env; (void)cls; steam_link_hurry(); }
/** steam_link.h's state, and how many wait << 8 */
JNIEXPORT jint JNICALL STEAM_JNI(state)(JNIEnv *env, jclass cls) { (void)env; (void)cls; int n, s = steam_link_state(&n); return s | n << 8; }
