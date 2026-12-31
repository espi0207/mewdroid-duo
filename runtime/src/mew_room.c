/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* The game keeps each kind of object (every status, passive, effect, ability…, some 2,250 kinds) in a pool of its own, and the first
 * time that a kind appears its pool reserves 1 GB of addresses, which it never gives back. On Windows a program has 128 TB of
 * them; on most Android devices, 512 GB, and the game does not look whether it got them: the longer the run and the more
 * different things in it, the closer to a crash, with memory to spare (issue #18). Around 100 GB are gone at the title, and 180 in
 * the first fight.
 *
 * A pool that is full reserves another block and goes on there: that is the game's own code. So here each block is 64 MB, and
 * all the kinds together fit. The pool asks for the block through a function that says how much it has reserved in a variable
 * of the pool's; that is where the new size goes. The place is known by its code, the same in 1.1.21239 and 1.2.21765, and
 * not by its address; whatever does not look exactly like it gets what it asks for. */
#include "mew_room.h"
#include <string.h>

#define ASKED (1ull << 30)
#define GIVEN (64ull << 20)
/* what the pool does with the answer: mov rdx,[rsp+38h]; add rdx,rax; mov [rdi],rax; cmp qword ptr [rbx+30h],0 */
static const uint8_t k_after[] = { 0x48, 0x8b, 0x54, 0x24, 0x38, 0x48, 0x03, 0xd0, 0x48, 0x89, 0x07, 0x48, 0x83, 0x7b, 0x30, 0x00 };

static uint64_t rd(uint64_t a) { uint64_t v; memcpy(&v, (const void *)(uintptr_t)a, 8); return v; }

uint64_t mew_room(uint64_t rsp, uint64_t rbx, uint64_t size, uint64_t lo, uint64_t hi)
{
    if (size != ASKED) return size;
    uint64_t back = rd(rsp), said = rsp + 8 + 0x38;             /* where it returns to, and the variable */
    if (back < lo || back >= hi || hi - back < sizeof k_after || memcmp((const void *)(uintptr_t)back, k_after, sizeof k_after)) return size;
    if (rd(said) != ASKED || !rbx || rd(rbx) != ASKED) return size;
    uint64_t many = rd(rbx + 8), each = rd(rbx + 16);           /* it takes this many objects at a time, of this size */
    if (!many || !each || many > GIVEN / 4 || each > GIVEN / 4 || many * each > GIVEN / 4) return size;
    uint64_t v = GIVEN;
    memcpy((void *)(uintptr_t)said, &v, 8);
    return GIVEN;
}
