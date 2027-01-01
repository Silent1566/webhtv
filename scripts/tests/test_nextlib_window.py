"""Run nextlib's real window dispatch on the host, without Android or EGL libraries."""

import json
import os
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path


HERE = Path(__file__).resolve().parent


def video_source():
    if override := os.environ.get("NEXTLIB_VIDEO_SOURCE"):
        return Path(override).read_text(encoding="utf-8")
    lock = next(p / "third_party/media-lock.json" for p in HERE.parents
                if (p / "third_party/media-lock.json").is_file())
    version = json.loads(lock.read_text(encoding="utf-8"))["nextlib"]["version"]
    module = lock.parent / "maven/io/github/anilbeesetti/nextlib-media3ext" / version
    with zipfile.ZipFile(module / f"nextlib-media3ext-{version}-sources.jar") as jar:
        return jar.read("cpp/ffvideo.cpp").decode("utf-8")


def window_code(source):
    def section(start, stop):
        pos = source.index(start)
        return source[pos:source.index(stop, pos)]

    # Keep the original dispatch and ownership code; omit unrelated packet decoding.
    release = source.rindex("\n", 0, source.index(" ReleaseSurface(JNIEnv"))
    render = section("_ffmpegRenderFrame(", '\nextern "C"')
    return (section("static int DiscardLockedBuffer", "~JniContext(")
            + source[release:source.index("JniContext *createVideoContext(", release)]
            + "jint render" + render[render.index("("):])


STUBS = r"""
#include <climits>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <deque>
#include <iostream>
#include <mutex>
#include <string_view>
#include <utility>
#define LOGE(...) ((void)0)
using std::cout;
using std::string_view;
using jobject = const char *;
using jclass = jobject; using jmethodID = jobject; using jfieldID = jobject;
using jint = int; using jlong = intptr_t; using AVCodecContext = void;
constexpr int VIDEO_DECODER_SUCCESS = 0, VIDEO_DECODER_ERROR_OTHER = -2, PROP_VALUE_MAX = 92;
constexpr int AV_PIX_FMT_RGBA = 26, WINDOW_FORMAT_RGBA_8888 = 1, NATIVE_WINDOW_API_CPU = 2;
constexpr int AV_INPUT_BUFFER_PADDING_SIZE = 64;
string_view property, fault;
const char *isa;
int __system_property_get(const char *key, char *value) {
    return snprintf(value, PROP_VALUE_MAX, "%s", property == key ? isa : "");
}

struct AVFrame { int width, height; } frame{6, 4};
uint8_t native_pixels[256], *converted;
void *av_malloc(size_t bytes) { return fault == "alloc" ? nullptr : malloc(bytes); }
void av_freep(uint8_t **p) { if (*p) cout << "free "; free(*p); *p = nullptr; }
struct ScaleContext {
    bool PrepareSurfaceFrame(const AVFrame *, AVFrame &) { return false; }
    bool Convert(const AVFrame *src, int format, uint8_t **dst, int *stride, int angle) {
        if (src != &frame || format != AV_PIX_FMT_RGBA || !*dst) cout << "invalid-frame ";
        cout << "convert:" << angle << ":" << *stride << " ";
        converted = fault == "convert" ? nullptr : *dst;
        return converted != nullptr;
    }
};

// Object labels distinguish the caller's Surface from the independently owned copy.
struct JNIEnv {
    bool pending = false;
    bool ExceptionCheck() { return pending; }
    void ExceptionClear() { pending = false; }
    jlong GetLongField(jobject, jfieldID) { return reinterpret_cast<jlong>(&frame); }
    jclass FindClass(jobject name) { return name; }
    jmethodID GetMethodID(jclass, jobject name, jobject) { return name; }
    jmethodID GetStaticMethodID(jclass, jobject name, jobject) { return name; }
    jobject NewGlobalRef(jobject obj) { cout << "ref:" << obj << " "; return obj; }
    void DeleteGlobalRef(jobject obj) { cout << "unref:" << obj << " "; }
    bool IsSameObject(jobject a, jobject b) { return !strcmp(a, b); }
    jobject CallStaticObjectMethod(jclass, string_view method) {
        return method == "obtain" ? "parcel" : nullptr;
    }
    jobject source = nullptr;
    void CallVoidMethod(jobject, string_view method, jobject obj, int flags) {
        if (method != "writeParcelable" || flags) cout << "invalid-write ";
        source = obj;
        if (method == fault) pending = true;
    }
    void CallVoidMethod(jobject obj, string_view method, int pos=0) {
        if (pending || pos) cout << "invalid-call ";
        if (method == "release") cout << "release:" << obj << " ";
        if (method == fault) pending = true;
    }
    jobject CallObjectMethod(jobject, string_view method, jobject) {
        if (fault == method) pending = true;
        if (method != "readParcelable" || pending) return nullptr;
        return fault == "alias" ? source : "copy";
    }
};

using ANativeWindow = const char;
struct ANativeWindow_Buffer { int width, height, stride, format; void *bits; } buffer;
ANativeWindow *ANativeWindow_fromSurface(JNIEnv *, jobject obj) {
    cout << "acquire:" << obj << " "; return fault == "acquire" ? nullptr : obj;
}
void ANativeWindow_release(ANativeWindow *win) { cout << "drop:" << win << " "; }
int ANativeWindow_setBuffersGeometry(ANativeWindow *win, int w, int h, int format) {
    cout << win << ":" << w << "x" << h << " ";
    buffer = {w, h, w, format, native_pixels}; return fault == "geometry" ? -1 : 0;
}
int ANativeWindow_lock(ANativeWindow *, ANativeWindow_Buffer *out, void *) {
    cout << "native-lock "; *out = buffer; return 0;
}
int ANativeWindow_unlockAndPost(ANativeWindow *) { cout << "native-post "; return 0; }
int native_window_api_disconnect(ANativeWindow *, int) { cout << "disconnect "; return 0; }

// Resolve the actual GraphicsApi slots against in-process boundary doubles.
using EGLConfig = void *;
using EGLint = int; using EGLDisplay = int; using EGLSurface = int; using EGLContext = int;
using GLint = int; using GLenum = unsigned; using GLuint = unsigned; using GLfloat = float;
constexpr int EGL_NO_DISPLAY=0, EGL_DEFAULT_DISPLAY=0, EGL_NO_SURFACE=0, EGL_NO_CONTEXT=0;
constexpr int GL_NO_ERROR=0, GL_FALSE=0;
enum { RTLD_NOW=1, RTLD_LOCAL=2, EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RENDERABLE_TYPE,
       EGL_OPENGL_ES2_BIT, EGL_RED_SIZE, EGL_GREEN_SIZE, EGL_BLUE_SIZE, EGL_ALPHA_SIZE,
       EGL_NONE, EGL_NATIVE_VISUAL_ID, EGL_CONTEXT_CLIENT_VERSION, EGL_WIDTH, EGL_HEIGHT,
       GL_COMPILE_STATUS, GL_MAX_TEXTURE_SIZE, GL_VERTEX_SHADER, GL_FRAGMENT_SHADER,
       GL_LINK_STATUS, GL_FLOAT, GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER,
       GL_NEAREST, GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE, GL_RGBA,
       GL_UNSIGNED_BYTE, GL_TRIANGLE_STRIP };
int egl, gles, current, error;
void *dlopen(string_view name, int) {
    cout << "open:" << name << " ";
    if (name == fault) return nullptr;
    return name == "libEGL.so" ? &egl : name == "libGLESv2.so" ? &gles : nullptr;
}
void dlclose(void *lib) { cout << (lib == &egl ? "egl- " : "gl- "); }
int eglGetCurrentContext() { return fault == "busy" ? 99 : current; }
int eglGetDisplay(int) { return 1; }
bool eglInitialize(int, int *, int *) { return fault != "init"; }
bool eglChooseConfig(int, const int *, EGLConfig *cfg, int, int *count) {
    *cfg = &egl; *count = 1; return true;
}
bool eglGetConfigAttrib(int, EGLConfig, int, int *out) { *out = 1; return true; }
int eglCreateContext(int, EGLConfig, int, const int *) { return fault == "context" ? 0 : 2; }
int eglCreateWindowSurface(int, EGLConfig, ANativeWindow *win, const int *) {
    cout << "surface:" << win << " "; return fault == "surface" ? 0 : 3;
}
bool eglMakeCurrent(int, int draw, int read, int ctx) {
    if (draw != read || draw != (ctx ? 3 : 0)) cout << "invalid-bind ";
    if (ctx && fault == "bind") return false;
    current = ctx; cout << (ctx ? "bind " : "detach "); return true;
}
bool eglQuerySurface(int, int, int name, int *out) {
    *out = name == EGL_WIDTH ? buffer.width + (fault == "width") : buffer.height + (fault == "height");
    return true;
}
bool eglSwapBuffers(int, int) { cout << "swap "; return fault != "swap"; }
bool eglDestroySurface(int, int) { cout << "surface- "; return true; }
bool eglDestroyContext(int, int) {
    if (fault == "retry") { fault = ""; cout << "context-failed "; return false; }
    cout << "context- "; return true;
}
bool eglTerminate(int) { cout << "terminate "; return true; }

void glGetIntegerv(GLenum, int *v) { *v = 4096; }
int glGetError() { int code = error; error = 0; return code; }
GLuint glCreateProgram() { return 1; }
GLuint glCreateShader(GLenum) { return 1; }
void glGetShaderiv(GLuint, GLenum, int *v) { *v = fault != "shader"; }
void glGetProgramiv(GLuint, GLenum, int *v) { *v = fault != "link"; }
void glGenTextures(int, GLuint *id) { *id = 1; }
void glShaderSource(...) {} void glCompileShader(...) {} void glDeleteShader(...) {}
void glAttachShader(...) {} void glBindAttribLocation(...) {} void glLinkProgram(...) {}
void glUseProgram(...) {} void glBindTexture(...) {} void glTexParameteri(...) {}
void glEnableVertexAttribArray(...) {} void glVertexAttribPointer(...) {}
void glViewport(int, int, int w, int h) { cout << "viewport:" << w << "x" << h << " "; }
void glTexImage2D(int, int, int, int w, int h, int, int, int, const void *) {
    if (w != buffer.width || h != buffer.height) cout << "invalid-texture ";
    error = fault == "texture";
}
void glTexSubImage2D(int, int, int, int, int w, int h, int, int, const void *data) {
    if (current != 2 || !converted || data != converted) cout << "invalid-upload ";
    cout << "upload:" << w << "x" << h << " "; error = fault == "upload";
}
void glDrawArrays(int, int, int) { cout << "draw "; error = fault == "draw"; }
void *dlsym(void *lib, string_view name) {
    if (name == fault || lib != (name.substr(0, 3) == "egl" ? &egl : &gles)) return nullptr;
#define SYM(fn) if (name == #fn) return reinterpret_cast<void *>(&fn);
    SYM(eglGetCurrentContext) SYM(eglGetDisplay) SYM(eglInitialize) SYM(eglChooseConfig)
    SYM(eglGetConfigAttrib) SYM(eglCreateContext) SYM(eglCreateWindowSurface) SYM(eglMakeCurrent)
    SYM(eglQuerySurface) SYM(eglSwapBuffers) SYM(eglDestroySurface) SYM(eglDestroyContext)
    SYM(eglTerminate) SYM(glGetIntegerv) SYM(glGetError) SYM(glCreateProgram) SYM(glCreateShader)
    SYM(glGetShaderiv) SYM(glGetProgramiv) SYM(glGenTextures) SYM(glShaderSource) SYM(glCompileShader)
    SYM(glDeleteShader) SYM(glAttachShader) SYM(glBindAttribLocation) SYM(glLinkProgram)
    SYM(glUseProgram) SYM(glBindTexture) SYM(glTexParameteri) SYM(glEnableVertexAttribArray)
    SYM(glVertexAttribPointer) SYM(glViewport) SYM(glTexImage2D) SYM(glTexSubImage2D) SYM(glDrawArrays)
#undef SYM
    return nullptr;
}

// Simulate target macros only after including the host standard library.
#undef __aarch64__
#undef __arm__
"""

MAIN = r"""
int main(int argc, char **argv) {
    property = argv[1]; isa = argv[2]; fault = argv[3];
    JNIEnv env;
    JniContext ctx;
    for (int i = 4; i < argc; i += 4) {
        int result = render(&env, nullptr, reinterpret_cast<jlong>(&ctx), argv[i], nullptr,
                            atoi(argv[i+1]), atoi(argv[i+2]), atoi(argv[i+3]));
        cout << "result:" << result << " ";
        if (env.ExceptionCheck() || current) cout << "invalid-state ";
    }
    ctx.ReleaseSurface(&env);
    ctx.ReleaseSurface(&env); // closing twice must be harmless
}
"""


class NextlibWindowTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        code = window_code(video_source())
        tmp = tempfile.TemporaryDirectory(dir=HERE)
        cls.addClassCleanup(tmp.cleanup)
        cls.work = Path(tmp.name)
        for arch, macro in (("arm64", "__aarch64__"), ("arm", "__arm__"), ("other", None)):
            define = f"#define {macro} 1\n" if macro else ""
            subprocess.run(["c++", "-std=c++17", "-pthread", "-x", "c++", "-", "-o", arch],
                           input=STUBS + define + code + MAIN, text=True, check=True,
                           cwd=cls.work, env=dict(os.environ, TMPDIR=tmp.name), timeout=30)

    def trace(self, arch="arm64", isa="x86_64", fault="", frames=(("src", 6, 4, 0),)):
        key = "ro.dalvik.vm.isa." + ("arm" if arch == "arm" else "arm64")
        args = [str(arg) for frame in frames for arg in frame]
        trace = subprocess.check_output([self.work / arch, key, isa, fault, *args],
                                        cwd=self.work, text=True, timeout=5).strip()
        self.assertNotIn("invalid-", trace)
        return trace

    def test_native_window_without_graphics_load(self):
        for arch, isa in (("arm64", ""), ("arm64", "arm64"), ("arm64", "x86"),
                          ("arm", "arm"), ("arm", "x86_64"), ("other", "x86_64")):
            with self.subTest(arch=arch, isa=isa):
                self.assertEqual(self.trace(arch, isa),
                                 "acquire:src ref:src src:6x4 native-lock convert:0:24 native-post "
                                 "result:0 disconnect drop:src unref:src")

    COPY = "acquire:copy release:copy ref:src "
    OPEN = "open:libEGL.so open:libGLESv2.so "
    START = COPY + OPEN + "copy:6x4 surface:copy "
    DRAW = "convert:0:24 bind viewport:6x4 upload:6x4 draw "
    DESTROY = "surface- context- terminate gl- egl- "
    CLOSE = "free " + DESTROY
    DROP = "drop:copy unref:src"

    def test_translated_abis_use_rotated_extent_and_release_once(self):
        for arch, isa, angle in (("arm64", "x86_64", 90), ("arm", "x86", 270)):
            with self.subTest(arch=arch, angle=angle):
                trace = self.trace(arch, isa, frames=(("src", 4, 6, angle),))
                self.assertEqual(trace, self.COPY + self.OPEN + "copy:4x6 surface:copy "
                                 f"convert:{angle}:16 bind viewport:4x6 upload:4x6 draw "
                                 "swap detach result:0 " + self.CLOSE + self.DROP)

    def test_reuse_then_handoff_closes_before_acquiring_new_window(self):
        trace = self.trace(frames=(("src", 6, 4, 0), ("src", 6, 4, 180), ("next", 6, 4, 0)))
        first = self.START + self.DRAW + "swap detach result:0 "
        again = "convert:180:24 bind upload:6x4 draw swap detach result:0 "
        end = self.CLOSE + self.DROP
        self.assertEqual(trace, first + again + end + " " + (first + end).replace(":src", ":next"))

    def test_cleanup_failure_blocks_handoff_and_retries_only_live_handles(self):
        trace = self.trace(fault="retry", frames=(("src", 6, 4, 0), ("next", 6, 4, 0)))
        self.assertEqual(trace, self.START + self.DRAW + "swap detach result:0 free surface- "
                         "context-failed " + self.DROP + " result:-2 context- terminate gl- egl-")

    def test_resize_rebuilds_output_on_same_window(self):
        trace = self.trace(frames=(("src", 6, 4, 0), ("src", 4, 6, 90)))
        self.assertEqual(trace, self.START + self.DRAW + "swap detach result:0 " + self.CLOSE
                         + self.OPEN + "copy:4x6 surface:copy convert:90:16 bind viewport:4x6 "
                         "upload:4x6 draw swap detach result:0 " + self.CLOSE + self.DROP)

    def test_copy_failure_never_uses_borrowed_surface(self):
        for fault in ("alias", "writeParcelable", "readParcelable", "acquire", "release"):
            with self.subTest(fault=fault):
                prefix = {"acquire": "acquire:copy release:copy ",
                          "release": "acquire:copy release:copy drop:copy "}.get(fault, "")
                self.assertEqual(self.trace(fault=fault), prefix + "result:-2")

    def test_invalid_rotation_or_size_never_opens_output(self):
        for dims in ((6, 4, 90), (6, 4, 45), (0, 4, 0), (6, 5, 0)):
            with self.subTest(dims=dims):
                self.assertEqual(self.trace(frames=(("src", *dims),)),
                                 self.COPY + self.DROP + " result:-2")

    def test_partial_init_cleans_only_acquired_resources(self):
        opened = self.OPEN + "gl- egl-"
        sized = self.OPEN + "copy:6x4 "
        for fault, events in (("libEGL.so", "open:libEGL.so"), ("libGLESv2.so", self.OPEN + "egl-"),
                              ("eglSwapBuffers", opened), ("busy", opened), ("init", opened),
                              ("geometry", sized + "terminate gl- egl-"),
                              ("context", sized + "terminate gl- egl-"),
                              ("surface", sized + "surface:copy context- terminate gl- egl-"),
                              ("alloc", sized + "surface:copy surface- context- terminate gl- egl-")):
            with self.subTest(fault=fault):
                self.assertEqual(self.trace(fault=fault), self.COPY + events + " " + self.DROP + " result:-2")

    def test_failed_frame_never_submits_and_failed_swap_is_not_retried(self):
        bound = "convert:0:24 bind "
        for fault, events in (("convert", "convert:0:24 free "), ("bind", "convert:0:24 free "),
                              ("width", bound + "free detach "), ("height", bound + "free detach "),
                              ("shader", bound + "free detach "), ("link", bound + "free detach "),
                              ("texture", bound + "viewport:6x4 free detach "),
                              ("upload", bound + "viewport:6x4 upload:6x4 free detach "),
                              ("draw", self.DRAW + "free detach "), ("swap", self.DRAW + "swap free detach ")):
            with self.subTest(fault=fault):
                self.assertEqual(self.trace(fault=fault), self.START + events + self.DESTROY
                                 + self.DROP + " result:-2")


if __name__ == "__main__":
    unittest.main()
