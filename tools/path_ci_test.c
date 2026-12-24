/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
/* Windows file names on a host file system: any case finds the file, and a file that is not there costs little.
 *   gcc -O1 -Iruntime/src -o /tmp/pci tools/path_ci_test.c runtime/src/path_ci.c && /tmp/pci <empty folder>
 * On Android /sdcard ignores case by itself, a PC's disk does not: run it on both. With a second argument it measures. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>
void w64_ci_resolve(char *p);
static int bad;
static char root[600];
static void t(const char *in, const char *want)
{
    char p[1024], w[1024]; struct stat a, b;
    snprintf(p, sizeof p, "%s/%s", root, in); snprintf(w, sizeof w, "%s/%s", root, want);
    w64_ci_resolve(p);
    int ea = lstat(p, &a), eb = lstat(w, &b);
    if (ea != eb || (!ea && a.st_ino != b.st_ino) || (ea && strcasecmp(p, w))) { bad++; printf("FAIL %s -> %s, wanted %s\n", in, p, w); }
}
static void mk(const char *f) { char p[1024]; snprintf(p, sizeof p, "%s/%s", root, f); FILE *h = fopen(p, "w"); if (h) fclose(h); else { perror(p); exit(2); } }
static void md(const char *f) { char p[1024]; snprintf(p, sizeof p, "%s/%s", root, f); mkdir(p, 0777); }
int main(int c, char **v)
{
    snprintf(root, sizeof root, "%s", v[1]);
    md("Glaiel Games"); md("Glaiel Games/Saves"); md("123"); md("empty");
    mk("Glaiel Games/Saves/Test00.sav"); mk("123/456"); mk("Glaiel Games/Saves/\xc3\xb1.txt");
    for (int again = 0; again < 2; again++) {           /* the second time from what it remembers */
        t("Glaiel Games/Saves/Test00.sav", "Glaiel Games/Saves/Test00.sav");
        t("glaiel games/SAVES/test00.SAV", "Glaiel Games/Saves/Test00.sav");
        t("Glaiel Games/Saves/test00.sav", "Glaiel Games/Saves/Test00.sav");
        t("Glaiel Games/Saves/Test00.sav-wal", "Glaiel Games/Saves/Test00.sav-wal");
        t("glaiel games/nothing/here", "glaiel games/nothing/here");
        t("123/457", "123/457");
        t("empty/x", "empty/x");
    }
    mk("Glaiel Games/Saves/Test00.sav-wal");            /* made after having been missing */
    t("Glaiel Games/Saves/test00.sav-WAL", "Glaiel Games/Saves/Test00.sav-wal");
    mk("empty/Later"); t("empty/LATER", "empty/Later");
    if (c > 2) {
        char p[1024]; struct timespec a, b;
        clock_gettime(CLOCK_MONOTONIC, &a);
        for (int i = 0; i < 2000; i++) { snprintf(p, sizeof p, "%s/Glaiel Games/Saves/Test00.sav-journal", root); w64_ci_resolve(p); }
        clock_gettime(CLOCK_MONOTONIC, &b);
        printf("a missing file: %.1f us\n", ((b.tv_sec - a.tv_sec) * 1e9 + (b.tv_nsec - a.tv_nsec)) / 2000 / 1e3);
    }
    printf(bad ? "%d FAILED\n" : "all right\n", bad);
    return bad != 0;
}
