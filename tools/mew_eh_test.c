/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What runtime/include/eh64.c reads in the exception tables of the game, for tools/mew_eh_test.py to compare with its own reading:
 *   python3 tools/mew_eh_test.py ref/Mewgenics.exe
 * For every function and every state it can be in: what gets destroyed, in order, and which catch block takes an int. */
#include "../runtime/include/eh64.c"
#include <stdlib.h>
#include <sys/mman.h>

__thread uint8_t *w64_teb;
int es3_cs_depth_get(void) { return 0; }
void es3_cs_depth_set(int d) { (void)d; }
static uint8_t g_frame[1 << 20];
void dispatch(CPU *c, uint64_t target)                  /* a destructor of the game */
{
    int64_t o = (int64_t)(c->rcx - (uint64_t)(uintptr_t)g_frame);
    printf(" %llx:%lld", (unsigned long long)(target - es3_eh_image_base), (long long)o);
    c->rsp += 8;
}

int main(int argc, char **argv)
{
    FILE *f = fopen(argc > 1 ? argv[1] : "", "rb");      /* the image as it is in memory, written by the script */
    if (!f) return 2;
    fseek(f, 0, SEEK_END);
    size_t n = (size_t)ftell(f);
    rewind(f);
    uint8_t *m = mmap(0, n, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (fread(m, 1, n, f) != n) return 2;
    fclose(f);
    es3_eh_image_base = (uint64_t)(uintptr_t)m;
    eh_init();
    static uint64_t stack[4096];
    for (size_t i = 0; i + 8 <= sizeof g_frame; i += 8) wr64((uint64_t)(uintptr_t)g_frame + i, (uint64_t)(uintptr_t)g_frame + i + 1);  /* a pointer: one more than its place */
    for (uint32_t i = 0; i < pdata_n; i++) {
        walk_t w;
        memset(&w, 0, sizeof w);
        if (!funcinfo_at(&pdata[i], &w.fi)) continue;
        w.has_info = 1;
        w.frame = (uint64_t)(uintptr_t)g_frame;
        uint32_t p = w.fi.ip_map, k = p ? r_num(&p) : 0, at = w.fi.fn;
        for (; k; k--) {
            CPU c;
            memset(&c, 0, sizeof c);
            at += r_num(&p);
            r_num(&p);
            w.state = state_at(&w.fi, at);
            printf("%x %x %d d", w.fi.fn, at, w.state);
            walk_destroy(&c, &w, -1, (uint64_t)(uintptr_t)(stack + 4000));
            tryblock_t t; handler_t h; uint32_t ct;
            uint32_t q = w.fi.try_map, j;
            for (j = q ? r_num(&q) : 0; j; j--) {
                next_try(&q, &t);
                if (w.state < (int)t.low || w.state > (int)t.high) continue;
                printf(" | t%u", t.low);
                walk_destroy(&c, &w, (int)t.low, (uint64_t)(uintptr_t)(stack + 4000));
                uint32_t z = t.handlers, y = r_num(&z);
                for (; y; y--) { next_handler(&z, w.fi.fn, &h); printf(" c%x,%x,%x,%u,%x,%x", h.funclet, h.adjectives, h.type, h.obj_off, h.cont[0], h.cont[1]); }
            }
            (void)ct;
            printf("\n");
        }
    }
    return 0;
}
