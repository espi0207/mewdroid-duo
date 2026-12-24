/* Does this device take DXT5 textures as they are? The same test the app does when it starts, on its own.
 *   aarch64-linux-android29-clang -O2 -Iruntime/src tools/gl_s3tc_test.c runtime/src/gl_s3tc.c -lEGL -lGLESv3 -o s3tc
 *   adb push s3tc /data/local/tmp/ && adb shell /data/local/tmp/s3tc */
#define BCDEC_IMPLEMENTATION
#include "../third_party/stb/bcdec.h"
#include "gl_s3tc.h"
#include <EGL/egl.h>
#include <GLES3/gl32.h>
#include <stdio.h>

void *gl_host_proc(const char *name) { return (void *)eglGetProcAddress(name); }

int main(void)
{
    static const EGLint want[] = { EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_NONE };
    static const EGLint es3[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE }, size[] = { EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE };
    EGLDisplay d = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLConfig cfg; EGLint n = 0;
    if (!eglInitialize(d, NULL, NULL) || !eglChooseConfig(d, want, &cfg, 1, &n) || n < 1) return puts("no EGL"), 2;
    EGLContext c = eglCreateContext(d, cfg, NULL, es3);
    EGLSurface s = eglCreatePbufferSurface(d, cfg, size);
    if (!eglMakeCurrent(d, s, s, c)) return puts("no context"), 2;
    printf("%s | %s\n", (const char *)glGetString(GL_RENDERER), (const char *)glGetString(GL_VERSION));
    const char *why = "";
    int ok = gl_s3tc_works(&why), same = eglGetCurrentContext() == c && eglGetCurrentSurface(EGL_DRAW) == s && !glGetError();
    printf("DXT5 as it is: %s, %s; the context %s\n", ok ? "yes" : "no", why, same ? "is as it was" : "HAS CHANGED");
    return ok && same ? 0 : 1;
}
