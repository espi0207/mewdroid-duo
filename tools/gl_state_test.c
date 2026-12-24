/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* runtime/src/gl_state.c in front of a driver made of paper: after every call, does the driver have what it would have if
 * all had reached it? Calls that a driver refuses, the ones that set the same by another door, and noise in the registers.
 *   cc -O1 -g -fsanitize=address,undefined -Iruntime/include -Iruntime/src -Igen tools/gl_state_test.c -o gl_state && ./gl_state
 * (gen/ needs only a recomp_dispatch.h that includes cpu64.h) */
#include "../runtime/src/gl_state.c"
#include <stdio.h>
int w64_gles = 1, w64_trace;
void *gl_host_proc(const char *n) { (void)n; return NULL; }
static const w64_export_t *tab;
void w64_register(const w64_export_t *t) { tab = t; }

typedef struct { uint32_t smask[2], cmask[8], depth, sfunc[2][3], sop[2][3], bf[8][4], be[8][2], vao, cap[5], blendi[8]; } gl;
static gl real, want, *drv;
static uint32_t s = 24;
static uint32_t rnd(void) { s ^= s << 13; s ^= s >> 17; s ^= s << 5; return s; }
static int bad(uint32_t e) { return e >= 0xF000; }           /* an enum no driver takes: nothing changes */

#define F(name) static void d_##name(CPU *c)
#define ALL8 for (int i = 0; i < 8; i++)
F(glStencilMask) { drv->smask[0] = drv->smask[1] = AU(0); RETV(); }
F(glStencilMaskSeparate) { drv->smask[AU(0) & 1] = AU(1); RETV(); }
static uint32_t bits(CPU *c, int at) { uint32_t m = 0; for (int i = 0; i < 4; i++) m |= (uint32_t)!!(AU(at + i) & 0xFF) << i; return m; }
F(glColorMask) { uint32_t m = bits(c, 0); ALL8 drv->cmask[i] = m; RETV(); }
F(glColorMaski) { drv->cmask[AU(0) & 7] = bits(c, 1); RETV(); }
F(glDepthMask) { drv->depth = !!(AU(0) & 0xFF); RETV(); }
F(glStencilFunc) { if (!bad(AU(0))) for (int i = 0; i < 2; i++) for (int k = 0; k < 3; k++) drv->sfunc[i][k] = AU(k); RETV(); }
F(glStencilFuncSeparate) { for (int k = 0; k < 3; k++) drv->sfunc[AU(0) & 1][k] = AU(k + 1); RETV(); }
F(glStencilOp) { if (!bad(AU(0))) for (int i = 0; i < 2; i++) for (int k = 0; k < 3; k++) drv->sop[i][k] = AU(k); RETV(); }
F(glStencilOpSeparate) { for (int k = 0; k < 3; k++) drv->sop[AU(0) & 1][k] = AU(k + 1); RETV(); }
F(glBlendFuncSeparate) { if (!bad(AU(0))) ALL8 for (int k = 0; k < 4; k++) drv->bf[i][k] = AU(k); RETV(); }
F(glBlendFunc) { ALL8 for (int k = 0; k < 4; k++) drv->bf[i][k] = AU(k & 1); RETV(); }
F(glBlendFunci) { for (int k = 0; k < 4; k++) drv->bf[AU(0) & 7][k] = AU(1 + (k & 1)); RETV(); }
F(glBlendFuncSeparatei) { for (int k = 0; k < 4; k++) drv->bf[AU(0) & 7][k] = AU(1 + k); RETV(); }
F(glBlendEquationSeparate) { if (!bad(AU(0))) ALL8 for (int k = 0; k < 2; k++) drv->be[i][k] = AU(k); RETV(); }
F(glBlendEquation) { ALL8 for (int k = 0; k < 2; k++) drv->be[i][k] = AU(0); RETV(); }
F(glBlendEquationi) { for (int k = 0; k < 2; k++) drv->be[AU(0) & 7][k] = AU(1); RETV(); }
F(glBlendEquationSeparatei) { for (int k = 0; k < 2; k++) drv->be[AU(0) & 7][k] = AU(1 + k); RETV(); }
F(glEnablei) { drv->blendi[AU(1) & 7] = 1; RETV(); }
F(glDisablei) { drv->blendi[AU(1) & 7] = 0; RETV(); }
F(glBindVertexArray) { drv->vao = AU(0); RETV(); }
F(glDeleteVertexArrays) { if (AU(1) == drv->vao) drv->vao = 0; RETV(); }
#define T(name) { #name, d_##name },
const gl_thunk_t gl_thunks[] = {                             /* by name, as the real one */
    T(glBindVertexArray) T(glBlendEquation) T(glBlendEquationSeparate) T(glBlendEquationSeparatei) T(glBlendEquationi) T(glBlendFunc)
    T(glBlendFuncSeparate) T(glBlendFuncSeparatei) T(glBlendFunci) T(glColorMask) T(glColorMaski) T(glDeleteVertexArrays) T(glDepthMask)
    T(glDisablei) T(glEnablei) T(glStencilFunc) T(glStencilFuncSeparate) T(glStencilMask) T(glStencilMaskSeparate) T(glStencilOp)
    T(glStencilOpSeparate) };
const unsigned gl_thunk_count = sizeof gl_thunks / sizeof *gl_thunks;

static void cap(gl *g, uint32_t k, uint32_t on)
{
    static const uint32_t caps[5] = { 0x0B44, 0x0B71, 0x0B90, 0x0BE2, 0x0C11 };
    g->cap[k] = on;
    if (caps[k] == 0x0BE2) ALL8 g->blendi[i] = on;
}

int main(int argc, char **argv)
{
    static const uint32_t caps[5] = { 0x0B44, 0x0B71, 0x0B90, 0x0BE2, 0x0C11 };
    static uint64_t stack[64];
    long n = argc > 1 ? atol(argv[1]) : 20000000;
    int kept = 0; while (tab[kept].name && strcmp(tab[kept].name, "glStencilMaskSeparate")) kept++;
    int all = kept; while (tab[all].name) all++;
    if (all != (int)gl_thunk_count) { printf("the table has %d and the driver %u\n", all, gl_thunk_count); return 1; }
    for (long i = 0; i < n; i++) {
        uint32_t r = rnd() % 100;
        if (r < 25) {
            uint32_t k = rnd() % 5, on = rnd() & 1;
            cap(&want, k, on);
            if (!w64_glstate_cap(caps[k], on)) cap(&real, k, on);
        } else if (r == 25 && !(rnd() % 50)) w64_glstate_forget();
        else {
            const w64_export_t *e = &tab[r < 97 ? rnd() % (uint32_t)kept : (uint32_t)kept + rnd() % (uint32_t)(all - kept)];
            CPU c = { 0 }, d;
            for (int k = 0; k < 64; k++) stack[k] = ((uint64_t)rnd() << 32) | rnd() % 3;
            c.rsp = (uint64_t)(uintptr_t)&stack[16];
            uint64_t *a[4] = { &c.rcx, &c.rdx, &c.r8, &c.r9 };
            for (int k = 0; k < 4; k++) *a[k] = ((uint64_t)rnd() << 32) | (strstr(e->name, "Mask") ? (rnd() << 8 | (rnd() % 3)) & (rnd() & 1 ? 0xFFFFFFFF : 0xFF) : rnd() % 3);
            if (!(rnd() % 40)) c.rcx = 0xF000 + rnd() % 2;
            d = c;
            drv = &want; thunk(e->name)(&d);
            drv = &real; e->fn(&c);
            if (c.rsp != d.rsp) { printf("%s returns wrong\n", e->name); return 1; }
        }
        if (memcmp(&real, &want, sizeof real)) { printf("call %ld: the driver has something else\n", i); return 1; }
    }
    printf("%ld calls: the driver always had the same; %llu of %llu left out\n", n, (unsigned long long)w64_glstate_skipped, (unsigned long long)w64_glstate_asked);
    return 0;
}
