/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* What a long game uses up, in runtime.log: addresses, memory, threads, mappings and files. The addresses ran out for a month
 * before anybody knew (mew_room.c), because a game closed by a crash left nothing written. */
#include "w64_health.h"
#include "w64.h"
#include <dirent.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <string.h>
#include <sys/auxv.h>
#include <time.h>
#include <unistd.h>

#define FIRST 20                    /* s: the title is there or about to */
#define EVERY 120

static long field(const char *file, const char *name)   /* the number after "name:", or -1 */
{
    char l[256]; long v = -1; size_t n = strlen(name);
    FILE *f = fopen(file, "r");
    if (!f) return -1;
    while (fgets(l, sizeof l, f)) if (!strncmp(l, name, n) && l[n] == ':') { sscanf(l + n + 1, "%ld", &v); break; }
    fclose(f);
    return v;
}
static long lines(const char *file)
{
    char b[4096]; long n = 0; size_t k;
    FILE *f = fopen(file, "r");
    if (!f) return -1;
    while ((k = fread(b, 1, sizeof b, f))) for (size_t i = 0; i < k; i++) n += b[i] == '\n';
    fclose(f);
    return n;
}
static int files(void)
{
    int n = 0; DIR *d = opendir("/proc/self/fd");
    if (!d) return -1;
    while (readdir(d)) n++;
    closedir(d);
    return n - 3;                   /* . and .. and this one */
}
/* The first stack sits at the top of the addresses: 39 bits (512 GB) on many Android devices, 47 or 48 on others. */
static int address_bits(void)
{
    unsigned long at = getauxval(AT_RANDOM);
    return at ? 64 - __builtin_clzl(at) : 0;
}

int w64_handles(void);          /* core.c */
static void say(const char *before)
{
    const char *st = "/proc/self/status", *mi = "/proc/meminfo";
    struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t);
    static time_t t0; if (!t0) t0 = t.tv_sec;
    int bits = address_bits();
    w64_log("[health] %s%ld min: addresses %ld of %llu GB, memory %ld MB and %ld in swap, %ld threads, %ld mappings, %d files, %d handles; free %ld of %ld MB",
            before, (long)(t.tv_sec - t0) / 60, field(st, "VmSize") >> 20, bits ? 1ull << (bits - 30) : 0ull, field(st, "VmRSS") >> 10,
            field(st, "VmSwap") >> 10, field(st, "Threads"), lines("/proc/self/maps"), files(), w64_handles(), field(mi, "MemAvailable") >> 10, field(mi, "MemTotal") >> 10);
}

static void *watch(void *a)
{
    (void)a;
    sleep(FIRST);
    for (;;) { say(""); sleep(EVERY); }
    return NULL;
}
void w64_health_start(void)
{
    pthread_t th; pthread_attr_t at;
    pthread_attr_init(&at);
    pthread_attr_setstacksize(&at, 256u << 10);
    pthread_attr_setdetachstate(&at, PTHREAD_CREATE_DETACHED);
    pthread_create(&th, &at, watch, NULL);
    pthread_attr_destroy(&at);
}

void w64_short_of(const char *what, uint64_t bytes)
{
    static atomic_int times;
    if (atomic_fetch_add(&times, 1) >= 8) return;       /* the first ones tell it all */
    char b[96]; snprintf(b, sizeof b, "NO ROOM for %s (%llu KB). ", what, (unsigned long long)(bytes >> 10));
    say(b);
}
