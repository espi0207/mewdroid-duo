/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The Steam account, for the menu: SteamAccount.java. The calls that talk to Steam block: never from the screen's thread. */
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "steam_cloud.h"
#include "steam_link.h"
#include "steam_game.h"
#include "steam_unpack.h"
#include "cm/native_steamauth.h"
#include "cm/native_steamcm.h"
#include "cm/native_qr.h"
extern void sec_wipe(void *p, size_t n);
#ifdef STEAM_MEWDROID
#define STEAM_JNI(name) Java_ch_plum_mewgenics_SteamAccount_##name
#else
#define STEAM_JNI(name) Java_org_tboi_recomp_SteamAccount_##name
#endif
extern pthread_mutex_t steam_one;          /* steam_link.c */
static isaac_steamauth_session g_auth; static int g_open;

/** What the QR code says, or null. */
JNIEXPORT jstring JNICALL STEAM_JNI(begin)(JNIEnv *env, jclass cls, jstring device) {
  (void)cls; char e[200] = ""; const char *d = (*env)->GetStringUTFChars(env, device, NULL); jstring r = NULL; if (!d) return NULL;
  pthread_mutex_lock(&steam_one); isaac_steamcm_device(d); g_open = !isaac_steamcm_web_open(e, sizeof e) && !isaac_steamauth_begin(isaac_steamcm_webapi, NULL, d, &g_auth, e, sizeof e);
  if (g_open) r = (*env)->NewStringUTF(env, g_auth.url); else isaac_steamcm_web_close();
  pthread_mutex_unlock(&steam_one); (*env)->ReleaseStringUTFChars(env, device, d); return r;
}
/** {"wait"}, {"code", url}, {"over"}, {"none"} (no connection), {"in", account number, its name, token} */
JNIEXPORT jobjectArray JNICALL STEAM_JNI(poll)(JNIEnv *env, jclass cls) {
  (void)cls; static isaac_steamauth_result res; char e[200] = "", id[24]; const char *t[4] = {"over"}; int n = 1; pthread_mutex_lock(&steam_one); memset(&res, 0, sizeof res);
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
  sec_wipe(&res, sizeof res); pthread_mutex_unlock(&steam_one); return a;
}
JNIEXPORT void JNICALL STEAM_JNI(forget)(JNIEnv *env, jclass cls) { (void)env; (void)cls; pthread_mutex_lock(&steam_one); if (g_open) isaac_steamcm_web_close(); g_open = 0; sec_wipe(&g_auth, sizeof g_auth); pthread_mutex_unlock(&steam_one); }
/** The code's squares, row by row, 1 dark. Its side is the square root. */
JNIEXPORT jbyteArray JNICALL STEAM_JNI(squares)(JNIEnv *env, jclass cls, jstring url) {
  (void)cls; const char *u = (*env)->GetStringUTFChars(env, url, NULL); if (!u) return NULL; static __thread uint8_t m[ISAAC_QR_MAX_SIZE * ISAAC_QR_MAX_SIZE]; int n = isaac_qr_encode(u, strlen(u), -1, m); (*env)->ReleaseStringUTFChars(env, url, u);
  if (n <= 0) return NULL;
  jbyteArray a = (*env)->NewByteArray(env, n * n); if (a) (*env)->SetByteArrayRegion(env, a, 0, n * n, (const jbyte *)m); return a;
}
/** 0: Steam has forgotten this device, or had already; -1: it could not be told. */
JNIEXPORT jint JNICALL STEAM_JNI(revoke)(JNIEnv *env, jclass cls, jstring account, jstring token) {
  (void)cls; char e[200] = ""; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL); int r = -1;
  if (a && t) { pthread_mutex_lock(&steam_one); r = isaac_steamcm_revoke(strtoull(a, NULL, 10), t, 12000, e, sizeof e) < 0 ? -1 : 0; pthread_mutex_unlock(&steam_one); }
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  return r;
}
/** 1: the account has the game; 0: it does not; -1: Steam did not say. */
JNIEXPORT jint JNICALL STEAM_JNI(owns)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token) {
  (void)cls; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL); int r = -1;
  if (a && t) { pthread_mutex_lock(&steam_one); r = steam_link_owns((uint32_t)app, strtoull(a, NULL, 10), t); pthread_mutex_unlock(&steam_one); }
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
/** Asks Steam what the account has, for the screen that shows it, and leaves it in `file`. It only asks: nothing is sent. steam_link.h's state. */
JNIEXPORT jint JNICALL STEAM_JNI(look)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token, jstring device, jstring file) {
  (void)cls; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL), *d = (*env)->GetStringUTFChars(env, device, NULL), *f = (*env)->GetStringUTFChars(env, file, NULL);
  int r = STEAM_LINK_NO_NET;
  if (a && t && d && f) { uint64_t who = strtoull(a, NULL, 10); isaac_steamcm_device(d); steam_game_begin((uint32_t)app, who, NULL); steam_link_keep(f); r = steam_link_once((uint32_t)app, who, t); }
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  if (d) (*env)->ReleaseStringUTFChars(env, device, d);
  if (f) (*env)->ReleaseStringUTFChars(env, file, f);
  return r;
}
JNIEXPORT void JNICALL STEAM_JNI(keepAt)(JNIEnv *env, jclass cls, jstring file) { (void)cls; const char *f = (*env)->GetStringUTFChars(env, file, NULL); steam_link_keep(f); if (f) (*env)->ReleaseStringUTFChars(env, file, f); }
/** One that the game has just given and has not been told of yet, or null. */
extern int steam_port_given(char name[64]);
JNIEXPORT jstring JNICALL STEAM_JNI(given)(JNIEnv *env, jclass cls) { (void)cls; char n[64]; return steam_port_given(n) ? (*env)->NewStringUTF(env, n) : NULL; }
JNIEXPORT void JNICALL STEAM_JNI(hurry)(JNIEnv *env, jclass cls) { (void)env; (void)cls; steam_link_hurry(); }
/** steam_link.h's state, and how many wait << 8 */
JNIEXPORT jint JNICALL STEAM_JNI(state)(JNIEnv *env, jclass cls) { (void)env; (void)cls; int n, s = steam_link_state(&n); return s | n << 8; }

/* ---- Steam Cloud: CloudSaves.java. All from one thread, between open and close. ---- */
#define CLOUD_JNI(name) Java_ch_plum_mewgenics_CloudSaves_##name
/** steam_cloud.h's */
JNIEXPORT jint JNICALL CLOUD_JNI(open)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token, jstring device) {
  (void)cls; const char *a = (*env)->GetStringUTFChars(env, account, NULL), *t = (*env)->GetStringUTFChars(env, token, NULL), *d = (*env)->GetStringUTFChars(env, device, NULL); int r = STEAM_CLOUD_NO_NET;
  if (a && t && d) { isaac_steamcm_device(d); r = steam_cloud_open((uint32_t)app, strtoull(a, NULL, 10), t); }
  if (a) (*env)->ReleaseStringUTFChars(env, account, a);
  if (t) (*env)->ReleaseStringUTFChars(env, token, t);
  if (d) (*env)->ReleaseStringUTFChars(env, device, d);
  return r;
}
/** Name, SHA-1 and time of each, one after another; null: it could not be known. */
JNIEXPORT jobjectArray JNICALL CLOUD_JNI(files)(JNIEnv *env, jclass cls) {
  (void)cls; const isaac_cloud_file *l; int n = steam_cloud_list(&l); if (n < 0) return NULL;
  jclass sc = (*env)->FindClass(env, "java/lang/String"); jobjectArray a = (*env)->NewObjectArray(env, n * 3, sc, NULL);
  for (int i = 0; a && i < n; ++i) {
    char name[sizeof l[i].name], when[24]; const char *t[3] = {name, l[i].sha_hex, when}; snprintf(when, sizeof when, "%llu", (unsigned long long)l[i].timestamp);
    for (size_t k = 0; k < sizeof name; ++k) name[k] = l[i].name[k] & 0x80 ? '?' : l[i].name[k];                         /* ours are plain ASCII, and JNI takes nothing else safely */
    for (int k = 0; k < 3; ++k) { jstring s = (*env)->NewStringUTF(env, t[k]); (*env)->SetObjectArrayElement(env, a, i * 3 + k, s); (*env)->DeleteLocalRef(env, s); }
  }
  return a;
}
JNIEXPORT jbyteArray JNICALL CLOUD_JNI(download)(JNIEnv *env, jclass cls, jstring name) {
  (void)cls; const char *n = (*env)->GetStringUTFChars(env, name, NULL); const uint8_t *b; size_t len; jbyteArray a = NULL;
  if (n && !steam_cloud_get(n, &b, &len) && (a = (*env)->NewByteArray(env, (jsize)len))) (*env)->SetByteArrayRegion(env, a, 0, (jsize)len, (const jbyte *)b);
  if (n) (*env)->ReleaseStringUTFChars(env, name, n);
  return a;
}
JNIEXPORT jboolean JNICALL CLOUD_JNI(upload)(JNIEnv *env, jclass cls, jstring name, jbyteArray bytes) {
  (void)cls; const char *n = (*env)->GetStringUTFChars(env, name, NULL); jbyte *b = (*env)->GetByteArrayElements(env, bytes, NULL); int ok = n && b && !steam_cloud_put(n, b, (size_t)(*env)->GetArrayLength(env, bytes));
  if (b) (*env)->ReleaseByteArrayElements(env, bytes, b, JNI_ABORT);
  if (n) (*env)->ReleaseStringUTFChars(env, name, n);
  return (jboolean)ok;
}
/** Around what goes up and what is deleted: its number, or 0. */
JNIEXPORT jlong JNICALL CLOUD_JNI(begin)(JNIEnv *env, jclass cls, jobjectArray up, jobjectArray gone) {
  (void)cls; jobjectArray a[2] = {up, gone}; jstring s[2][8]; const char *c[2][8]; size_t n[2] = {0, 0}; jlong r = 0; int bad = 0;
  for (int k = 0; k < 2; ++k) for (jsize i = 0, m = (*env)->GetArrayLength(env, a[k]); i < m && i < 8; ++i) {
    s[k][n[k]] = (*env)->GetObjectArrayElement(env, a[k], i); const char *t = s[k][n[k]] ? (*env)->GetStringUTFChars(env, s[k][n[k]], NULL) : NULL;
    if (t) c[k][n[k]++] = t; else bad = 1;
  }
  if (!bad) r = (jlong)steam_cloud_begin(c[0], n[0], c[1], n[1]);
  for (int k = 0; k < 2; ++k) for (size_t i = 0; i < n[k]; ++i) (*env)->ReleaseStringUTFChars(env, s[k][i], c[k][i]);
  return r;
}
JNIEXPORT jboolean JNICALL CLOUD_JNI(end)(JNIEnv *env, jclass cls, jlong batch, jboolean ok) { (void)env; (void)cls; return !steam_cloud_end((uint64_t)batch, ok); }
JNIEXPORT jboolean JNICALL CLOUD_JNI(callOff)(JNIEnv *env, jclass cls, jstring name, jstring sha) {
  (void)cls; const char *n = (*env)->GetStringUTFChars(env, name, NULL), *h = (*env)->GetStringUTFChars(env, sha, NULL); int ok = n && h && !steam_cloud_call_off(n, h);
  if (n) (*env)->ReleaseStringUTFChars(env, name, n);
  if (h) (*env)->ReleaseStringUTFChars(env, sha, h);
  return (jboolean)ok;
}
JNIEXPORT void JNICALL CLOUD_JNI(close)(JNIEnv *env, jclass cls) { (void)env; (void)cls; steam_cloud_close(); }

/* ---- The player's copy of the game: SteamCopy.java and DepotCopy.java. The session is the cloud's. ---- */
#define COPY_JNI(name) Java_ch_plum_mewgenics_SteamCopy_##name
JNIEXPORT jint JNICALL COPY_JNI(open)(JNIEnv *env, jclass cls, jint app, jstring account, jstring token, jstring device) { return CLOUD_JNI(open)(env, cls, app, account, token, device); }
JNIEXPORT void JNICALL COPY_JNI(close)(JNIEnv *env, jclass cls) { (void)env; (void)cls; steam_cloud_close(); }
/** By its method, or (null) by the number of the message and of its answer. how[0]: the eresult, or -1. Null if it is not 1. */
JNIEXPORT jbyteArray JNICALL COPY_JNI(ask)(JNIEnv *env, jclass cls, jstring method, jint what, jbyteArray ask, jint answer, jintArray how) {
  (void)cls; const char *m = method ? (*env)->GetStringUTFChars(env, method, NULL) : NULL; jbyte *b = (*env)->GetByteArrayElements(env, ask, NULL); jsize n = (*env)->GetArrayLength(env, ask);
  const void *r; size_t len = 0; jint e = -1; jbyteArray a = NULL;
  if (b && (m || !method)) e = m ? steam_cloud_service(m, b, (size_t)n, &r, &len) : steam_cloud_message((unsigned)what, b, (size_t)n, (unsigned)answer, &r, &len);
  if (e == 1 && (a = (*env)->NewByteArray(env, (jsize)len))) (*env)->SetByteArrayRegion(env, a, 0, (jsize)len, r);
  if (b) (*env)->ReleaseByteArrayElements(env, ask, b, JNI_ABORT);
  if (m) (*env)->ReleaseStringUTFChars(env, method, m);
  if (!(*env)->ExceptionCheck(env)) (*env)->SetIntArrayRegion(env, how, 0, 1, &e);
  return a;
}
JNIEXPORT jboolean JNICALL COPY_JNI(unpack)(JNIEnv *env, jclass cls, jbyteArray in, jint n, jbyteArray out, jint len) {
  (void)cls; if (n < 0 || len < 0 || n > (*env)->GetArrayLength(env, in) || len > (*env)->GetArrayLength(env, out)) return JNI_FALSE;
  jbyte *i = (*env)->GetByteArrayElements(env, in, NULL), *o = i ? (*env)->GetByteArrayElements(env, out, NULL) : NULL; int ok = o && steam_unpack((const uint8_t *)i, (size_t)n, (uint8_t *)o, (size_t)len);
  if (o) (*env)->ReleaseByteArrayElements(env, out, o, ok ? 0 : JNI_ABORT);
  if (i) (*env)->ReleaseByteArrayElements(env, in, i, JNI_ABORT);
  return (jboolean)ok;
}
