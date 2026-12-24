/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What only exists on ARM64, so tools/mew_natives_test.c (x86-64) cannot see it: the setjmp of the landing pads and the
 * search of 16 control bytes. Runs on the device:
 *   aarch64-linux-android29-clang -O2 -ffp-contract=off -Iruntime/include -Iruntime/src -o /tmp/armtest tools/mew_arm_test.c
 *   adb push /tmp/armtest /data/local/tmp/ && adb shell /data/local/tmp/armtest */
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#define ES3_JMP_IMPL
#include "../runtime/src/mew_natives.c"
#include "eh64_jmp.h"

static uint32_t rnd(void) { static uint64_t s = 88172645463325252ull; s ^= s << 13; s ^= s >> 7; s ^= s << 17; return (uint32_t)(s >> 16); }

/* Every register a call preserves gets a value, then something that destroys all of them jumps back. */
__attribute__((used)) es3_jmp_buf g_jb;
static __attribute__((noinline, noreturn)) void wreck_and_jump(int depth)
{
    volatile char pad[512];
    pad[depth & 511] = 1;
    if (depth) wreck_and_jump(depth - 1);
    __asm__ volatile(
        "mov x19, #-1\n mov x20, #-1\n mov x21, #-1\n mov x22, #-1\n mov x23, #-1\n mov x24, #-1\n mov x25, #-1\n mov x26, #-1\n"
        "mov x27, #-1\n mov x28, #-1\n movi v8.16b, #255\n movi v9.16b, #255\n movi v10.16b, #255\n movi v11.16b, #255\n"
        "movi v12.16b, #255\n movi v13.16b, #255\n movi v14.16b, #255\n movi v15.16b, #255\n"
        "adrp x0, g_jb\n add x0, x0, :lo12:g_jb\n b es3_longjmp\n" ::: "x0", "memory");
    __builtin_unreachable();
}
extern int regs_survive(uint64_t *out, void (*jump)(int), uint64_t *sp_before_after, void *jb);
__asm__(
    ".text\n.balign 16\n.globl regs_survive\n.type regs_survive, %function\nregs_survive:\n"
    "stp x29, x30, [sp, #-192]!\n stp x19, x20, [sp, #16]\n stp x21, x22, [sp, #32]\n stp x23, x24, [sp, #48]\n stp x25, x26, [sp, #64]\n"
    "stp x27, x28, [sp, #80]\n stp d8, d9, [sp, #96]\n stp d10, d11, [sp, #112]\n stp d12, d13, [sp, #128]\n stp d14, d15, [sp, #144]\n"
    "str x0, [sp, #160]\n str x1, [sp, #168]\n str x2, [sp, #176]\n"
    "mov x9, sp\n str x9, [x2]\n"
    "mov x19, #19\n mov x20, #20\n mov x21, #21\n mov x22, #22\n mov x23, #23\n mov x24, #24\n mov x25, #25\n mov x26, #26\n mov x27, #27\n mov x28, #28\n"
    "fmov d8, #8.0\n fmov d9, #9.0\n fmov d10, #10.0\n fmov d11, #11.0\n fmov d12, #12.0\n fmov d13, #13.0\n fmov d14, #14.0\n fmov d15, #15.0\n"
    "mov x0, x3\n bl es3_setjmp\n cbnz w0, 1f\n"
    "ldr x1, [sp, #168]\n mov w0, #5\n blr x1\n"
    "1: ldr x2, [sp, #176]\n mov x9, sp\n str x9, [x2, #8]\n str x0, [x2, #16]\n ldr x1, [sp, #160]\n"
    "stp x19, x20, [x1]\n stp x21, x22, [x1, #16]\n stp x23, x24, [x1, #32]\n stp x25, x26, [x1, #48]\n stp x27, x28, [x1, #64]\n"
    "stp d8, d9, [x1, #80]\n stp d10, d11, [x1, #96]\n stp d12, d13, [x1, #112]\n stp d14, d15, [x1, #128]\n"
    "ldp x19, x20, [sp, #16]\n ldp x21, x22, [sp, #32]\n ldp x23, x24, [sp, #48]\n ldp x25, x26, [sp, #64]\n ldp x27, x28, [sp, #80]\n"
    "ldp d8, d9, [sp, #96]\n ldp d10, d11, [sp, #112]\n ldp d12, d13, [sp, #128]\n ldp d14, d15, [sp, #144]\n ldp x29, x30, [sp], #192\n ret\n"
    ".size regs_survive, . - regs_survive\n");

/* As w64_jit_eh_call uses it: the same buffer again and again, and a local changed between one jump and the next. */
static int loop_of_jumps(int n)
{
    volatile int seen = 0;
    for (;;) {
        if (es3_setjmp(g_jb) == 0) {
            if (seen == n) return seen;
            wreck_and_jump(seen % 7);
        }
        seen++;
    }
}

static uint64_t *slow_find(const uint8_t *map, uint64_t *ret, const uint8_t *key, uint64_t hash)
{
    const uint8_t *ctrl = (const uint8_t *)(uintptr_t)ld64(map), *slots = (const uint8_t *)(uintptr_t)ld64(map + 8);
    uint64_t mask = ld64(map + 0x18), pos = (hash >> 7) & mask, step = 0, n = ld64(key + 0x10);
    for (;;) {
        int empty = 0;
        for (uint64_t k = 0; k < 16; k++) {
            uint64_t i = (pos + k) & mask;
            const uint8_t *s = slots + 40 * i;
            if (ctrl[pos + k] == (hash & 0x7f) && ld64(s + 0x10) == n && !memcmp(str_bytes(s), str_bytes(key), n)) {
                ret[0] = (uint64_t)(uintptr_t)(ctrl + i); ret[1] = (uint64_t)(uintptr_t)s;
                return ret;
            }
            empty |= ctrl[pos + k] == 0x80;
        }
        if (empty) { ret[0] = (uint64_t)(uintptr_t)(ctrl + mask); return ret; }
        step += 16;
        pos = (pos + step) & mask;
    }
}

int main(void)
{
    int bad = 0;
    uint64_t r[18], sp[3];
    regs_survive(r, wreck_and_jump, sp, g_jb);
    for (int i = 0; i < 10; i++) bad += r[i] != (uint64_t)(19 + i);
    for (int i = 0; i < 8; i++) { double d; memcpy(&d, &r[10 + i], 8); bad += d != 8 + i; }
    bad += sp[0] != sp[1] || sp[2] != 1;
    printf("registers after a jump: %d wrong\n", bad);
    int n = loop_of_jumps(100000);
    printf("jumps in a loop: %d of 100000\n", n);
    bad += n != 100000;

    long found = 0, runs = 0, diff = 0;
    for (int t = 0; t < 4000; t++) {
        uint64_t cap = (16ull << (rnd() % 7)) - 1;      /* mask: 15 to 1023 */
        uint8_t *ctrl = malloc(cap + 1 + 16), *slots = calloc(cap + 1, 40);
        uint32_t fill = rnd() % 100;
        for (uint64_t i = 0; i <= cap; i++) {
            uint32_t k = rnd() % 100;
            ctrl[i] = k < fill ? rnd() % 6 : k % 9 ? 0x80 : 0xFE;           /* few hashes, so many false hits; 0xFE: deleted */
            slots[40 * i] = (uint8_t)(rnd() % 5);
            uint64_t len = rnd() % 3, room = 15;
            memcpy(slots + 40 * i + 0x10, &len, 8); memcpy(slots + 40 * i + 0x18, &room, 8);
        }
        ctrl[rnd() % (cap + 1)] = 0x80;                 /* the search always ends */
        memcpy(ctrl + cap + 1, ctrl, 16);
        uint8_t map[32] = { 0 };
        uint64_t a = (uint64_t)(uintptr_t)ctrl, b = (uint64_t)(uintptr_t)slots;
        memcpy(map, &a, 8); memcpy(map + 8, &b, 8); memcpy(map + 0x18, &cap, 8);
        for (int k = 0; k < 200; k++) {
            uint8_t key[32] = { (uint8_t)(rnd() % 5) };
            uint64_t len = rnd() % 3, room = 15, h = ((uint64_t)rnd() << 7) | rnd() % 6;
            memcpy(key + 0x10, &len, 8); memcpy(key + 0x18, &room, 8);
            uint64_t x[2] = { 1, 2 }, y[2] = { 1, 2 };
            mew_strmap_find(map, x, key, h); slow_find(map, y, key, h);
            runs++; found += y[1] != 2; diff += x[0] != y[0] || x[1] != y[1];
        }
        free(ctrl); free(slots);
    }
    printf("map searches: %ld, %ld found, %ld different\n", runs, found, diff);
    return bad || diff;
}
