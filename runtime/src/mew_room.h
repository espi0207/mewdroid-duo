/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
#pragma once
#include <stdint.h>
/* How much address space to give to a VirtualAlloc of `size` bytes that only reserves: less for the pools of the game (mew_room.c).
 * rsp and rbx are the game's as the call begins; [lo, hi) is its program in memory. */
uint64_t mew_room(uint64_t rsp, uint64_t rbx, uint64_t size, uint64_t lo, uint64_t hi);
