/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* steam_unpack_test <seconds of noise> <packed> <plain>...: each one opens to what it was, cut or spoilt never gets out of its buffers. */
#include "steam_unpack.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
static uint8_t *load(const char *p, size_t *n) { FILE *f = fopen(p, "rb"); if (!f) { perror(p); exit(2); } fseek(f, 0, SEEK_END); *n = ftell(f); rewind(f); uint8_t *b = malloc(*n + !*n); if (fread(b, 1, *n, f) != *n) exit(2); fclose(f); return b; }
int main(int c, char **v) {
  int bad = 0; long tried = 0, opened = 0; srand(7);
  for (int i = 2; i + 1 < c; i += 2) {
    size_t n, m; uint8_t *z = load(v[i], &n), *p = load(v[i + 1], &m), *o = malloc(m + !m); clock_t t = clock();
    int ok = steam_unpack(z, n, o, m) && !memcmp(o, p, m); if (!ok) { ++bad; printf("BAD  %s\n", v[i]); }
    else if (m > 500000) printf("ok   %.4s %zu -> %zu, %.0f MB/s\n", z, n, m, m / 1e6 / ((clock() - t + 1.0) / CLOCKS_PER_SEC));
    if (m && steam_unpack(z, n, o, m - 1)) { ++bad; printf("BAD  %s: into less room\n", v[i]); }
    free(o); o = malloc(m + 1); if (steam_unpack(z, n, o, m + 1)) { ++bad; printf("BAD  %s: more than there is\n", v[i]); }
    free(o); o = malloc(m + !m);
    for (time_t e = time(NULL) + atoi(v[1]); time(NULL) < e; ++tried) {
      size_t k = rand() % 3 ? n : rand() % (n + 1); uint8_t *y = malloc(k + !k); memcpy(y, z, k);
      for (int j = rand() % 6; k && j; --j) y[rand() % 3 ? rand() % k : rand() % (k < 40 ? k : 40)] = rand();
      if (k > 10 && k < n) memcpy(y + k - 10, z + n - 10, 10);
      opened += steam_unpack(y, k, o, m); free(y);
    }
    free(o); free(p); free(z);
  }
  printf("%s: %d wrong, %ld spoilt ones tried (%ld opened anyway: the SHA-1 is for those)\n", bad ? "BAD" : "ok", bad, tried, opened); return bad != 0;
}
