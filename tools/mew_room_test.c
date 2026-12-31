/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* Which reservations of addresses are made smaller (runtime/src/mew_room.c):
 *   gcc -Wall -fsanitize=address,undefined -Iruntime/src -o /tmp/room tools/mew_room_test.c runtime/src/mew_room.c && /tmp/room [Mewgenics.exe…]
 * With executables, also that each has the place exactly once. */
#include "mew_room.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static const uint8_t after[] = { 0x48, 0x8b, 0x54, 0x24, 0x38, 0x48, 0x03, 0xd0, 0x48, 0x89, 0x07, 0x48, 0x83, 0x7b, 0x30, 0x00 };
static uint8_t code[64];
static uint64_t stack[16], pool[8];
static int bad;
#define GB (1ull << 30)
static uint64_t ask(uint64_t size) { return mew_room((uint64_t)(uintptr_t)stack, (uint64_t)(uintptr_t)pool, size, (uint64_t)(uintptr_t)code, (uint64_t)(uintptr_t)(code + sizeof code)); }
static void fresh(void)
{
    memset(code, 0x90, sizeof code); memcpy(code + 20, after, sizeof after);
    stack[0] = (uint64_t)(uintptr_t)(code + 20); stack[8] = GB;
    pool[0] = GB; pool[1] = 1; pool[2] = 0xf8;
}
static void is(const char *what, uint64_t got, uint64_t want, uint64_t said)
{
    int ok = got == want && stack[8] == said;
    if (!ok) bad++;
    printf("%s %s\n", ok ? "ok  " : "BAD ", what);
}
int main(int n, char **v)
{
    fresh(); is("a pool gets 64 MB and is told", ask(GB), 64 << 20, 64 << 20);
    fresh(); is("another size is left alone", ask(20 << 20), 20 << 20, GB);
    fresh(); code[25] ^= 1; is("other code is left alone", ask(GB), GB, GB);
    fresh(); stack[0] = (uint64_t)(uintptr_t)(code + 60); is("code at the very end is not read past it", ask(GB), GB, GB);
    fresh(); stack[0] = 0x10; is("a return address outside the program", ask(GB), GB, GB);
    fresh(); stack[8] = 5; is("the variable says something else", ask(GB), GB, 5);
    fresh(); pool[0] = 7; is("not a pool", ask(GB), GB, GB);
    fresh(); pool[1] = 1 << 20; pool[2] = 1 << 10; is("a pool that takes 1 GB at a time", ask(GB), GB, GB);
    fresh(); pool[1] = 1ull << 40; pool[2] = 1ull << 40; is("sizes that do not fit in 64 bits", ask(GB), GB, GB);
    for (int i = 1; i < n; i++) {
        FILE *f = fopen(v[i], "rb"); if (!f) { bad++; continue; }
        fseek(f, 0, SEEK_END); long len = ftell(f); rewind(f);
        uint8_t *d = malloc((size_t)len); int c = 0;
        if (fread(d, 1, (size_t)len, f) != (size_t)len) bad++;
        for (long k = 0; k + (long)sizeof after <= len; k++) c += !memcmp(d + k, after, sizeof after);
        printf("%s %s: %d\n", c == 1 ? "ok  " : "BAD ", v[i], c); if (c != 1) bad++;
        free(d); fclose(f);
    }
    puts(bad ? "FAILED" : "all right");
    return bad != 0;
}
