/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#include "steam_stats.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* ---- protobuf, the little of it that is needed -------------------- */
typedef struct { const uint8_t *p, *e; } in;
typedef struct { unsigned field, wire; uint64_t v; const uint8_t *b; size_t n; } item;
static int varint(in *r, uint64_t *v) {
  *v = 0;
  for (int k = 0; k < 64; k += 7) { if (r->p >= r->e) return -1; uint8_t c = *r->p++; *v |= (uint64_t)(c & 127) << k; if (!(c & 128)) return 0; }
  return -1;
}
/** 1 one more, 0 the end, -1 broken */
static int next(in *r, item *i) {
  uint64_t t; if (r->p == r->e) return 0;
  if (varint(r, &t) || !(t >> 3) || t >> 32) return -1;
  i->field = (unsigned)(t >> 3); i->wire = t & 7; i->v = 0; i->b = NULL; i->n = 0; size_t left, n;
  if (i->wire == 0) return varint(r, &i->v) ? -1 : 1;
  left = (size_t)(r->e - r->p);
  if (i->wire == 2) { if (varint(r, &t) || t > (size_t)(r->e - r->p)) return -1; i->b = r->p; i->n = (size_t)t; r->p += i->n; return 1; }
  n = i->wire == 1 ? 8 : i->wire == 5 ? 4 : 0; if (!n || left < n) return -1;
  for (size_t k = 0; k < n; ++k) i->v |= (uint64_t)r->p[k] << (8 * k);
  r->p += n; return 1;
}
typedef struct { uint8_t *p; size_t n, cap; int bad; } out;
static void byte(out *o, unsigned c) { if (o->n < o->cap) o->p[o->n++] = (uint8_t)c; else o->bad = 1; }
static void vint(out *o, uint64_t v) { while (v > 127) { byte(o, (unsigned)(v & 127) | 128); v >>= 7; } byte(o, (unsigned)v); }
static void number(out *o, unsigned f, uint64_t v) { vint(o, f << 3); vint(o, v); }
static void fixed(out *o, unsigned f, uint64_t v) { vint(o, f << 3 | 1); for (int k = 0; k < 8; ++k) byte(o, (unsigned)(v >> (8 * k)) & 255); }

/* ---- the game's list of achievements: Steam's binary KeyValues ----- */
/* stats / <number> / {type, name, bits / <bit> / name}. Everything else (texts in thirty languages) is read over. */
typedef struct { const uint8_t *p, *e; steam_stats *s; int word; } kv;
static const char *text(kv *k) { const uint8_t *z = memchr(k->p, 0, (size_t)(k->e - k->p)); const char *r = (const char *)k->p; if (!z) return NULL; k->p = z + 1; return r; }
static int whole(const char *t, uint32_t max, uint32_t *v) { uint32_t n = 0; if (!*t) return 0; for (; *t; ++t) { if (*t < '0' || *t > '9' || n > 99999999u) return 0; n = n * 10 + (uint32_t)(*t - '0'); } *v = n; return n <= max; }
enum { OUTSIDE, GAME, STATS, STAT, BITS, BIT, OTHER };
static int copy(char *to, const char *t) { size_t n = strlen(t); if (!n || n >= STATS_NAME) return 0; for (size_t i = 0; i < n; ++i) if ((uint8_t)t[i] < 33 || (uint8_t)t[i] > 126) return 0; memcpy(to, t, n + 1); return 1; }
static int walk(kv *k, int where, int depth, uint32_t bit) {
  if (depth > 12) return -1;
  for (;;) {
    if (k->p >= k->e) return where == OUTSIDE ? 0 : -1;
    int t = *k->p++; if (t == 8) return 0;
    const char *name = text(k); if (!name) return -1;
    if (t == 0) {
      int in = OTHER; uint32_t n = 0;
      if (where == OUTSIDE) in = GAME;
      else if (where == GAME && !strcmp(name, "stats")) in = STATS;
      else if (where == STATS && whole(name, 0xffffff, &n) && k->s->words < STATS_WORDS) { in = STAT; k->word = k->s->words++; k->s->w[k->word] = (stats_word){.id = n}; }
      else if (where == STAT && !strcmp(name, "bits")) { in = BITS; k->s->w[k->word].bits = 1; }
      else if (where == BITS && whole(name, 31, &n)) in = BIT;
      if (walk(k, in, depth + 1, n)) return -1;
    } else if (t == 1) {
      const char *v = text(k); if (!v) return -1;
      if (strcmp(name, "name")) continue;
      if (where == STAT) copy(k->s->w[k->word].name, v);
      else if (where == BIT && k->s->achievements < STATS_ACHIEVEMENTS) { stats_achievement *a = &k->s->a[k->s->achievements]; if (copy(a->name, v)) { a->word = (uint16_t)k->word; a->bit = (uint8_t)bit; a->waiting = 0; ++k->s->achievements; } }
    } else { size_t n = t == 2 || t == 3 || t == 4 || t == 6 ? 4 : t == 7 || t == 10 ? 8 : 0; if (!n || (size_t)(k->e - k->p) < n) return -1; k->p += n; }
  }
}

/* ---- the messages -------------------------------------------------- */
void stats_begin(steam_stats *s, uint32_t app, uint64_t account) { memset(s, 0, sizeof *s); s->app = app; s->account = account; }
size_t stats_ask(const steam_stats *s, void *to, size_t cap) {
  out o = {to, 0, cap, 0}; fixed(&o, 1, s->app); fixed(&o, 4, s->account); number(&o, 3, 0xffffffffffffffffull); return o.bad ? 0 : o.n;   /* no list of ours: send it whole */
}
static stats_achievement *find(const steam_stats *s, const char *name) { for (int i = 0; i < s->achievements; ++i) if (!strcmp(s->a[i].name, name)) return (stats_achievement *)&s->a[i]; return NULL; }
static int pair(const item *i, uint32_t *id, uint32_t *v) { in r = {i->b, i->b + i->n}; item j; int k; *id = *v = 0; if (i->wire != 2) return -1; while ((k = next(&r, &j)) == 1) { if (j.field == 1) *id = (uint32_t)j.v; else if (j.field == 2) *v = (uint32_t)j.v; } return k; }
int stats_answer(steam_stats *s, const void *body, size_t len) {
  in r = {body, (const uint8_t *)body + len}; item i, list = {0}; int k, ok = 0, right = 0; uint32_t crc = 0;
  while ((k = next(&r, &i)) == 1) { if (i.field == 1) right = (i.v & 0xffffff) == s->app; else if (i.field == 2) ok = i.v == 1; else if (i.field == 3) crc = (uint32_t)i.v; else if (i.field == 4 && i.wire == 2) list = i; }
  if (k || !ok || !right || !list.n) return -1;
  steam_stats *n = malloc(sizeof *n); if (!n) return -1;
  stats_begin(n, s->app, s->account); n->crc = crc; kv v = {list.b, list.b + list.n, n, 0};
  if (walk(&v, OUTSIDE, 0, 0) || !n->achievements) { free(n); return -1; }
  r = (in){body, (const uint8_t *)body + len};
  while (next(&r, &i) == 1) { uint32_t id, val; if (i.field != 5) continue; if (pair(&i, &id, &val)) { free(n); return -1; } for (int w = 0; w < n->words; ++w) if (n->w[w].id == id) n->w[w].value = val; }
  memcpy(n->number, s->number, sizeof n->number); n->at_least = s->at_least;
  n->known = 1; for (int a = 0; a < s->achievements; ++a) if (s->a[a].waiting) stats_unlock(n, s->a[a].name);
  *s = *n; free(n); return 0;
}
int stats_has(const steam_stats *s, const char *name) { const stats_achievement *a = find(s, name); return a && (a->waiting || (s->w[a->word].value >> a->bit & 1)); }
int stats_unlock(steam_stats *s, const char *name) {
  stats_achievement *a = find(s, name);
  if (!a && !s->known && s->achievements < STATS_ACHIEVEMENTS) { a = &s->a[s->achievements]; memset(a, 0, sizeof *a); if (!copy(a->name, name)) return -1; ++s->achievements; }   /* no connection yet: Steam's list will say */
  if (!a) return -1;
  if (a->waiting || (s->known && s->w[a->word].value >> a->bit & 1)) return 0;
  a->waiting = 1; return 1;
}
int stats_waiting(const steam_stats *s) { int n = 0; for (int i = 0; i < s->achievements; ++i) n += s->a[i].waiting; return n; }
void stats_number(steam_stats *s, const char *name, uint32_t v) { if (copy(s->number, name)) s->at_least = v; }
size_t stats_store(steam_stats *s, void *to, size_t cap) {
  if (!s->known || !stats_waiting(s)) return 0;
  out o = {to, 0, cap, 0}; fixed(&o, 1, s->app); fixed(&o, 2, s->account); fixed(&o, 3, s->account); number(&o, 4, s->crc);
  for (int w = 0; w < s->words; ++w) {
    uint32_t add = 0; s->w[w].sent = 0; for (int i = 0; i < s->achievements; ++i) if (s->a[i].waiting && s->a[i].word == w) add |= 1u << s->a[i].bit;
    int count = !s->w[w].bits && s->number[0] && !strcmp(s->w[w].name, s->number) && s->w[w].value < s->at_least;
    if (!add && !count) continue;
    uint8_t b[16]; out m = {b, 0, sizeof b, 0}; number(&m, 1, s->w[w].id); number(&m, 2, count ? s->at_least : s->w[w].value | add); s->w[w].sent = count ? s->at_least : add;
    vint(&o, 6 << 3 | 2); vint(&o, m.n); for (size_t i = 0; i < m.n; ++i) byte(&o, b[i]);
  }
  return o.bad ? 0 : o.n;
}
int stats_stored(steam_stats *s, const void *body, size_t len) {
  in r = {body, (const uint8_t *)body + len}; item i; int k, ok = 0, right = 0, old = 0; uint32_t crc = s->crc, bad[STATS_WORDS]; int nb = 0;
  while ((k = next(&r, &i)) == 1) {
    uint32_t v;
    if (i.field == 1) right = (i.v & 0xffffff) == s->app; else if (i.field == 2) ok = i.v == 1; else if (i.field == 3) crc = (uint32_t)i.v; else if (i.field == 5) old = i.v != 0;
    else if (i.field == 4) { if (nb == STATS_WORDS || pair(&i, &bad[nb], &v)) return -1; ++nb; }
  }
  if (k || !right) return -1;
  if (old) { s->known = 0; return 1; }
  if (!ok) return -1;
  for (int w = 0; w < s->words; ++w) {
    int no = 0; for (int b = 0; b < nb; ++b) no |= bad[b] == s->w[w].id;
    if (no || !s->w[w].sent) continue;
    if (!s->w[w].bits) { s->w[w].value = s->w[w].sent; s->w[w].sent = 0; continue; }
    s->w[w].value |= s->w[w].sent; for (int a = 0; a < s->achievements; ++a) if (s->a[a].word == w && s->w[w].sent >> s->a[a].bit & 1) s->a[a].waiting = 0;
    s->w[w].sent = 0;
  }
  s->crc = crc; return nb ? -1 : 0;
}
size_t stats_save(const steam_stats *s, char *to, size_t cap) {
  int n = snprintf(to, cap, "%llu %u\n", (unsigned long long)s->account, s->app); if (n < 0 || (size_t)n >= cap) return 0;
  size_t o = (size_t)n; for (int i = 0; i < s->achievements; ++i) if (s->a[i].waiting) { size_t l = strlen(s->a[i].name); if (o + l + 2 > cap) return 0; memcpy(to + o, s->a[i].name, l); o += l; to[o++] = '\n'; to[o] = 0; }
  return o;
}
int stats_load(steam_stats *s, const char *t, size_t len) {
  char want[48], line[STATS_NAME]; int n = snprintf(want, sizeof want, "%llu %u\n", (unsigned long long)s->account, s->app), got = 0; if (!s->account || len < (size_t)n || memcmp(t, want, (size_t)n)) return 0;
  for (const char *p = t + n, *e = t + len; p < e;) { const char *z = memchr(p, '\n', (size_t)(e - p)); if (!z) break; size_t l = (size_t)(z - p); if (l && l < sizeof line) { memcpy(line, p, l); line[l] = 0; if (strlen(line) == l) got += stats_unlock(s, line) == 1; } p = z + 1; }
  return got;
}
