/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#pragma once
#include <stddef.h>
#include <stdint.h>
/* One piece of a depot, already decrypted, as Steam packs them: LZMA ("VZa") or Zstandard ("VSZa"). 1: `out` has its `len` bytes,
 * exactly. 0: it is something else, or damaged. That they are the right ones is for the caller to see, by their SHA-1. */
int steam_unpack(const uint8_t *in, size_t n, uint8_t *out, size_t len);
