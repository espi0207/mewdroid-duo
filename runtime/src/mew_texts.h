/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#pragma once
#include <stdint.h>
void mew_texts_frame(void);                                     /* a new frame */
int  mew_texts_ready(uint64_t unit, uint64_t cat);              /* the table already has this unit's words */
void mew_texts_begin(uint64_t unit, uint64_t cat);
void mew_texts_end(int ok);
void mew_texts_set(const uint8_t *word, const uint8_t *value);  /* somebody writes a word; both are the game's std::wstring */
uint64_t mew_texts_sum(void);                                   /* of the words and what they say, for W64_TEXTS=check */
