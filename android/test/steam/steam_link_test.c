/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* steam_link_test <port> <waiting list> <app> <achievement>...: the whole way against a Steam of our own (fake_steam.py), on this computer */
#include "../../native/steam/steam_link.h"
#include "../../native/steam/steam_game.h"
#include <arpa/inet.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <unistd.h>
#include <sys/random.h>
static int port;
int sec_random(void *p, size_t n) { return getrandom(p, n, 0) == (ssize_t)n; } void sec_wipe(void *p, size_t n) { memset(p, 0, n); }
void isaac_log(const char *f, ...) { va_list a; va_start(a, f); vprintf(f, a); va_end(a); putchar('\n'); }
/* in the place of Java's TLS: the name goes first, and then all as it would be inside */
int isaac_android_tls_open(const char *host, int p, int ms, char *e, size_t n) { int s = socket(AF_INET, SOCK_STREAM, 0); struct timeval t = {ms > 4000 ? 4 : 1, 0}; struct sockaddr_in a = {.sin_family = AF_INET, .sin_port = htons((uint16_t)port), .sin_addr.s_addr = htonl(INADDR_LOOPBACK)}; setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, &t, sizeof t); if (connect(s, (void *)&a, sizeof a)) { snprintf(e, n, "no fake Steam"); close(s); return -1; } dprintf(s, "%s:%d\n", host, p); return s; }
int isaac_android_tls_write(int h, const void *d, size_t n) { const char *p = d; while (n) { ssize_t k = send(h, p, n, MSG_NOSIGNAL); if (k <= 0) return -1; p += k; n -= (size_t)k; } return 0; }
int isaac_android_tls_read(int h, void *b, size_t n) { ssize_t k = recv(h, b, n, 0); return k < 0 ? -1 : (int)k; }
void isaac_android_tls_close(int h) { close(h); }
static void *at(uint32_t a) { extern char names[][64]; return names[a]; } char names[16][64];
int main(int c, char **v) {
  port = atoi(v[1]); uint32_t app = (uint32_t)atoi(v[3]); steam_game_begin(app, 76561190000000001ull, v[2]);
  for (int i = 4; i < c; ++i) { snprintf(names[1], 64, "%s", v[i]); uint32_t a[6] = {1}; steam_game_result r; steam_game_call(6, a, at, &r); printf("gives %s: %u\n", v[i], r.eax); }
  printf("owns %d\n", steam_link_owns(app, 76561190000000001ull, "a.fake.token"));
  if (getenv("KEEP")) steam_link_keep(getenv("KEEP"));
  int s = steam_link_once(app, 76561190000000001ull, "a.fake.token"); printf("state %d, %d waiting\n", s, steam_game_waiting(NULL)); return 0;
}
