/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#pragma once
#include <stdint.h>
void w64_health_start(void);                            /* a line in runtime.log now and then: what a long game uses up */
void w64_short_of(const char *what, uint64_t bytes);    /* the system said no: the game does not look, and closes right after */
