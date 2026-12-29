/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The LZMA half follows Igor Pavlov's public domain specification of the format. */
#include "steam_unpack.h"
#include <stdlib.h>
#include <string.h>

extern size_t ZSTD_decompress(void *dst, size_t cap, const void *src, size_t n); extern unsigned ZSTD_isError(size_t code);      /* third_party/zstd */

typedef struct { const uint8_t *p, *e; uint32_t range, code; int bad; } coder;
static inline void more(coder *c) {
  if (c->range >> 24) return;
  c->range <<= 8; c->code <<= 8;
  if (c->p < c->e) c->code |= *c->p++; else c->bad = 1;
}
static inline unsigned bit(coder *c, uint16_t *p) {
  more(c); uint32_t b = (c->range >> 11) * *p;
  if (c->code < b) { c->range = b; *p += (2048 - *p) >> 5; return 0; }
  c->range -= b; c->code -= b; *p -= *p >> 5; return 1;
}
static inline unsigned tree(coder *c, uint16_t *p, int bits) { unsigned m = 1; for (int i = 0; i < bits; ++i) m = m << 1 | bit(c, p + m); return m - (1u << bits); }
static inline unsigned back(coder *c, uint16_t *p, int bits) { unsigned m = 1, r = 0; for (int i = 0; i < bits; ++i) { unsigned b = bit(c, p + m); m = m << 1 | b; r |= b << i; } return r; }
static inline uint32_t plain(coder *c, int bits) { uint32_t r = 0; while (bits--) { more(c); c->range >>= 1; uint32_t b = c->code >= c->range; if (b) c->code -= c->range; r = r << 1 | b; } return r; }

typedef struct { uint16_t choice[2], low[16][8], mid[16][8], high[256]; } lengths;
typedef struct {
  uint16_t match[12][16], rep[12], rep0[12], rep0long[12][16], rep1[12], rep2[12], slot[4][64], special[128], align[16];
  lengths len, replen; uint16_t literal[0x300 << 4];
} odds;
static unsigned length(coder *c, lengths *l, unsigned pos) {
  if (!bit(c, &l->choice[0])) return 2 + tree(c, l->low[pos], 3);
  if (!bit(c, &l->choice[1])) return 10 + tree(c, l->mid[pos], 3);
  return 18 + tree(c, l->high, 8);
}

/* `in`: the five bytes of its settings, and the stream. The piece is its own dictionary: it is never longer than that. */
static int lzma(const uint8_t *in, size_t n, uint8_t *out, size_t len) {
  if (n < 10 || in[0] >= 9 * 5 * 5 || in[5]) return 0;
  unsigned lc = in[0] % 9, lp = in[0] / 9 % 5, pb = in[0] / 45; if (lc + lp > 4) return 0;
  odds *o = malloc(sizeof *o); if (!o) return 0;
  for (size_t i = 0; i < sizeof *o / 2; ++i) ((uint16_t *)o)[i] = 1024;
  coder c = {in + 10, in + n, 0xffffffffu, (uint32_t)in[6] << 24 | in[7] << 16 | in[8] << 8 | in[9], 0};
  uint32_t r0 = 0, r1 = 0, r2 = 0, r3 = 0; unsigned st = 0; size_t at = 0; int ok = 1;
  while (at < len && !c.bad) {
    unsigned ps = at & ((1u << pb) - 1), l;
    if (!bit(&c, &o->match[st][ps])) {
      uint16_t *p = o->literal + 0x300 * (((at & ((1u << lp) - 1)) << lc) + ((at ? out[at - 1] : 0) >> (8 - lc))); unsigned m = 1;
      if (st >= 7) {
        if (r0 >= at) { ok = 0; break; }
        unsigned w = out[at - r0 - 1];
        do { unsigned b = w >> 7 & 1; w <<= 1; unsigned g = bit(&c, p + ((1 + b) << 8) + m); m = m << 1 | g; if (g != b) break; } while (m < 256);
      }
      while (m < 256) m = m << 1 | bit(&c, p + m);
      out[at++] = (uint8_t)m; st = st < 4 ? 0 : st < 10 ? st - 3 : st - 6; continue;
    }
    if (bit(&c, &o->rep[st])) {
      if (r0 >= at) { ok = 0; break; }
      if (!bit(&c, &o->rep0[st])) {
        if (!bit(&c, &o->rep0long[st][ps])) { out[at] = out[at - r0 - 1]; ++at; st = st < 7 ? 9 : 11; continue; }
      } else {
        uint32_t d;
        if (!bit(&c, &o->rep1[st])) d = r1; else { if (!bit(&c, &o->rep2[st])) d = r2; else { d = r3; r3 = r2; } r2 = r1; }
        r1 = r0; r0 = d;
      }
      l = length(&c, &o->replen, ps); st = st < 7 ? 8 : 11;
    } else {
      r3 = r2; r2 = r1; r1 = r0; l = length(&c, &o->len, ps); st = st < 7 ? 7 : 10;
      unsigned s = tree(&c, o->slot[l < 6 ? l - 2 : 3], 6);
      if (s < 4) r0 = s;
      else {
        int k = (int)(s >> 1) - 1; r0 = (2 | (s & 1)) << k;
        if (s < 14) r0 += back(&c, o->special + r0 - s, k); else { r0 += plain(&c, k - 4) << 4; r0 += back(&c, o->align, 4); }
      }
      if (r0 == 0xffffffffu) { ok = 0; break; }                 /* the end, before its time */
    }
    if (r0 >= at || l > len - at) { ok = 0; break; }
    for (const uint8_t *f = out + at - r0 - 1; l; --l, ++at) out[at] = *f++;
  }
  ok = ok && !c.bad && at == len; free(o); return ok;
}

static uint32_t u32(const uint8_t *p) { return p[0] | p[1] << 8 | p[2] << 16 | (uint32_t)p[3] << 24; }
int steam_unpack(const uint8_t *in, size_t n, uint8_t *out, size_t len) {
  if (n > 7 + 5 + 10 && !memcmp(in, "VZa", 3) && !memcmp(in + n - 2, "zv", 2)) return u32(in + n - 6) == len && lzma(in + 7, n - 7 - 10, out, len);
  if (n > 8 + 15 && !memcmp(in, "VSZa", 4) && !memcmp(in + n - 3, "zsv", 3)) { size_t r = ZSTD_decompress(out, len, in + 8, n - 8 - 15); return !ZSTD_isError(r) && r == len; }
  return 0;
}
