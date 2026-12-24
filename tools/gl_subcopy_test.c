/* Pieces written into a big vertex buffer in use, through a staging buffer and a copy on the GPU: do they arrive whole?
 * Way 0 gives the same staging buffer a new store each time (0.5.2; an Adreno 740 fails), way 1 takes a new buffer (now).
 *   aarch64-linux-android29-clang -O2 tools/gl_subcopy_test.c -lEGL -lGLESv3 -o subcopy
 *   adb push subcopy /data/local/tmp/ && adb shell /data/local/tmp/subcopy */
#include <EGL/egl.h>
#include <GLES3/gl32.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define BIG (80 << 20)
static unsigned s;
static unsigned rnd(void) { s ^= s << 13; s ^= s >> 17; s ^= s << 5; return s; }

static GLuint program(void)
{
    static const char *src[] = {
        "#version 300 es\nin vec4 p; void main() { gl_Position = vec4(fract(p.xy) * 2. - 1., 0., 1.); gl_PointSize = 1.; }",
        "#version 300 es\nprecision mediump float; out vec4 c; void main() { c = vec4(.01); }" };
    GLuint p = glCreateProgram();
    for (int i = 0; i < 2; i++) { GLuint h = glCreateShader(i ? GL_FRAGMENT_SHADER : GL_VERTEX_SHADER); glShaderSource(h, 1, &src[i], NULL); glCompileShader(h); glAttachShader(p, h); }
    glBindAttribLocation(p, 0, "p");
    glLinkProgram(p);
    return p;
}

static size_t round_of(int way, unsigned seed, EGLDisplay d, EGLSurface e, unsigned char *want)
{
    static unsigned char piece[8192];
    GLuint big, stage;
    size_t at = 0, bad = 0;
    s = seed;
    memset(want, 0, BIG);
    glGenBuffers(1, &big); glGenBuffers(1, &stage);
    glBindBuffer(GL_ARRAY_BUFFER, big);
    glBufferData(GL_ARRAY_BUFFER, BIG, want, GL_DYNAMIC_DRAW);
    glEnableVertexAttribArray(0); glVertexAttribPointer(0, 4, GL_FLOAT, 0, 16, 0);
    for (int f = 0; f < 240; f++) {
        for (int i = (int)(rnd() % 12); i > 0; i--) {
            size_t n = (16 + rnd() % 6000) & ~15u;
            for (size_t j = 0; j < n; j += 4) { unsigned w = rnd(); memcpy(piece + j, &w, 4); }
            GLuint b = stage;
            if (way) glGenBuffers(1, &b);
            glBindBuffer(GL_COPY_READ_BUFFER, b);
            glBufferData(GL_COPY_READ_BUFFER, (GLsizeiptr)n, piece, GL_STREAM_DRAW);
            glCopyBufferSubData(GL_COPY_READ_BUFFER, GL_ARRAY_BUFFER, 0, (GLintptr)at, (GLsizeiptr)n);
            if (way) glDeleteBuffers(1, &b);
            memcpy(want + at, piece, n);
            at += n;
            glDrawArrays(GL_POINTS, 0, (GLsizei)(at / 16));
        }
        for (int i = 0; i < 4; i++) glDrawArrays(GL_POINTS, 0, (GLsizei)(at / 16));
        eglSwapBuffers(d, e); glFlush();
    }
    glFinish();
    const unsigned char *got = glMapBufferRange(GL_ARRAY_BUFFER, 0, BIG, GL_MAP_READ_BIT);
    if (!got) { puts("cannot read the buffer back"); exit(2); }
    for (size_t i = 0; i < at; i++) bad += got[i] != want[i];
    glUnmapBuffer(GL_ARRAY_BUFFER);
    glDeleteBuffers(1, &big); glDeleteBuffers(1, &stage);
    return bad;
}

int main(int argc, char **argv)
{
    static const EGLint want[] = { EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_NONE };
    static const EGLint es3[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE }, size[] = { EGL_WIDTH, 1920, EGL_HEIGHT, 1080, EGL_NONE };
    EGLDisplay d = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLConfig cfg; EGLint n = 0;
    if (!eglInitialize(d, NULL, NULL) || !eglChooseConfig(d, want, &cfg, 1, &n) || n < 1) return puts("no EGL"), 2;
    EGLContext c = eglCreateContext(d, cfg, NULL, es3);
    EGLSurface e = eglCreatePbufferSurface(d, cfg, size);
    unsigned char *mem = malloc(BIG);
    if (!mem || !eglMakeCurrent(d, e, e, c)) return puts("no context"), 2;
    printf("%s | %s\n", (const char *)glGetString(GL_RENDERER), (const char *)glGetString(GL_VERSION));
    glUseProgram(program());
    int rounds = argc > 1 ? atoi(argv[1]) : 12, wrong[2] = { 0, 0 };
    for (int r = 0; r < rounds; r++) for (int way = 0; way < 2; way++) wrong[way] += round_of(way, 7 + (unsigned)r * 977, d, e, mem) != 0;
    printf("the same staging buffer: %d of %d rounds wrong\na new one each time:     %d of %d rounds wrong\n", wrong[0], rounds, wrong[1], rounds);
    return wrong[1] || glGetError() ? 1 : 0;
}
