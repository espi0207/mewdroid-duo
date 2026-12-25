/* w64_own.c: a file that cannot be written becomes one that can, with the same bytes and date, or stays as it was.
 *   cc -O2 -Iruntime/src tools/w64_own_test.c runtime/src/w64_own.c -o t && ./t <empty folder>      (not as root) */
#define _GNU_SOURCE
#include "w64_own.h"
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#define CHECK(x) do { if (!(x)) { printf("FAILS line %d: %s (errno %d)\n", __LINE__, #x, errno); exit(1); } } while (0)
static char dir[400], path[512];
static int files(void) { DIR *d = opendir(dir); int n = 0; for (struct dirent *e; (e = readdir(d)); ) n += e->d_name[0] != '.'; closedir(d); return n; }
static void put(size_t n, mode_t mode)
{
    unlink(path);
    int f = open(path, O_CREAT | O_EXCL | O_WRONLY, 0600); CHECK(f >= 0);
    for (size_t i = 0; i < n; i++) { static unsigned char b[65536]; size_t k = i % sizeof b; b[k] = (unsigned char)(i * 7 + i / 251); if (k == sizeof b - 1 || i == n - 1) CHECK(write(f, b, k + 1) == (ssize_t)(k + 1)); }
    struct timespec t[2] = { { 1700000000, 5 }, { 1700000001, 6 } };
    CHECK(!futimens(f, t) && !fchmod(f, mode) && !close(f));
}
static void same(size_t n)
{
    int f = open(path, O_RDONLY); struct stat st; CHECK(f >= 0 && !fstat(f, &st) && (size_t)st.st_size == n && st.st_mtim.tv_sec == 1700000001);
    unsigned char *b = malloc(n + 1); size_t o = 0; for (ssize_t r; (r = read(f, b + o, n + 1 - o)) > 0; ) o += (size_t)r;
    CHECK(o == n); for (size_t i = 0; i < n; i++) CHECK(b[i] == (unsigned char)(i * 7 + i / 251));
    free(b); close(f);
}

int main(int c, char **v)
{
    CHECK(c == 2 && geteuid() != 0);
    snprintf(dir, sizeof dir, "%s", v[1]); snprintf(path, sizeof path, "%s/steamcampaign01.sav", dir);
    size_t sizes[] = { 0, 1, 4096, 311296, 5 * 1048576 + 3 };
    for (unsigned i = 0; i < sizeof sizes / sizeof *sizes; i++) {
        put(sizes[i], 0444); CHECK(open(path, O_RDWR) < 0 && errno == EACCES);
        CHECK(w64_own(path) == 0); same(sizes[i]);
        int f = open(path, O_RDWR); CHECK(f >= 0 && pwrite(f, "x", 1, 0) == 1); close(f); CHECK(files() == 1);
    }
    put(9000, 0); CHECK(w64_own(path) == EACCES); CHECK(files() == 1); CHECK(!chmod(path, 0444)); same(9000);     /* not even readable */
    CHECK(!chmod(dir, 0555)); CHECK(w64_own(path) == EACCES); CHECK(!chmod(dir, 0755)); CHECK(files() == 1); same(9000);   /* locked folder */
    CHECK(w64_own(dir) != 0);
    unlink(path); CHECK(w64_own(path) == ENOENT); CHECK(files() == 0);
    int f = open(path, O_CREAT | O_WRONLY, 0444); CHECK(f >= 0 && !ftruncate(f, 65 * 1048576)); close(f);      /* not a save */
    CHECK(w64_own(path) == EFBIG && files() == 1); unlink(path);
    puts("all as it should be"); return 0;
}
