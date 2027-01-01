"""Check the local staging directory without executing Android code."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from zipfile import ZipFile

if not __debug__:
    raise SystemExit("Refusing to verify with Python assertions disabled")

lock_file = Path(sys.argv[1])
lock = json.loads(lock_file.read_text())
V = lock["nextlib"]["version"]
F = lock["nextlib"]["ffmpeg_commit"]
out = Path("maven/io/github/anilbeesetti/nextlib-media3ext") / V
aar = out / f"nextlib-media3ext-{V}.aar"
mod = json.loads(aar.with_suffix(".module").read_text())
xml = ET.parse(aar.with_suffix(".pom"))
assert mod["component"]["version"] == V == xml.findtext("{*}version")
expected = {(f"media3-{a}", "1.12.0-rc02-fongmi") for a in ("exoplayer", "datasource")}
assert {(d.findtext("{*}artifactId"), d.findtext("{*}version"))
        for d in xml.findall("./{*}dependencies/{*}dependency")
        if d.findtext("{*}groupId") == "androidx.media3"} == expected
assert {(d["module"], d["version"]["requires"]) for v in mod["variants"]
        for d in v.get("dependencies", []) if d["group"] == "androidx.media3"} == expected
for file in (aar, aar.with_name(aar.stem + "-sources.jar"), aar.with_suffix(".pom"), aar.with_suffix(".module")):
    raw = file.read_bytes()
    for alg in ("sha512", "sha256", "sha1", "md5"):
        digest = hashlib.new(alg, raw).hexdigest()
        assert digest == Path(f"{file}.{alg}").read_text().strip()
        for v in mod["variants"]:
            for info in v["files"]:
                if info["name"] == file.name:
                    assert info["url"] == file.name and info[alg] == digest and info["size"] == len(raw)
print("POM, module and 16 checksums OK", sorted(expected))

z = ZipFile(aar)
assert z.testzip() is None and len(set(z.namelist())) == len(z.namelist())
assert z.read("classes.jar") == Path("classes.jar").read_bytes()
assert z.read("proguard.txt") == Path("work/media3ext/consumer-rules.pro").read_bytes()
assert z.read("assets/licenses/hpm-avs3.txt") == (lock_file.parent / "avs3-hpm/LICENSE.HPM").read_bytes()
assert b"Permission is hereby granted" in z.read("assets/licenses/sse2neon.txt")
assert b"Redistribution and use" in z.read("assets/licenses/uavs3d.txt")
for part in ("arcdav3a/ear", "arcdav3a/boost", "arcdav3a/eigen", "arcdav3a/xsimd", "libass-0.17.5",
             "libunibreak-7.0", "freetype-2.14.1", "fribidi-1.0.16", "harfbuzz-14.4.0", "fontconfig-2.16.0",
             "expat-2.8.4", "libvpx-1.13.0", "dav1d-1.5.4", "mbedtls-3.6.7", "android-ndk", "nextlib", "ffmpeg-9.1"):
    assert any(k.startswith(f"assets/native-dependencies/{part}/") and z.read(k) for k in z.namelist()), part

# Derive JNI declarations from this build. The pinned source has no overloaded natives.
with ZipFile("classes.jar") as classes:
    names = [n[:-6].replace("/", ".") for n in classes.namelist() if n.endswith(".class")]
    j = "io/github/anilbeesetti/nextlib/media3ext/ffdecoder/"
    for name in [b"libuavs3d",b"libarcdav3a",b"ape",b"libdav1d",b"mpeg2video",b"pgssub"]: assert name in classes.read(j+"FfmpegLibrary.class"),name
raw = subprocess.check_output(["javap", "-J-Xmx256m", "-p", "-classpath", "classes.jar", *names], text=True)
native = set()
for line in raw.splitlines():
    match = re.search(r"(?:class|interface|enum) ([^ <]+)", line)
    if match:
        owner = match[1]
    elif " native " in line and "(" in line:
        method = line.split("(")[0].split()[-1]
        native.add("Java_" + owner.replace(".", "_") + "_" + method)
assert len(native) == 27, native


def readelf(*args):
    return subprocess.check_output(["readelf", "-W", *args], text=True,
                                   env=dict(os.environ, LC_ALL="C"))


def symbols(file):
    defined, required = set(), set()
    for row in readelf("--dyn-syms", file).splitlines():
        t = row.split()
        if len(t) < 8 or not t[0][0].isdigit():
            continue
        name = t[7].split("@")[0]
        if t[6] != "UND":
            defined.add(name)
        elif t[4] != "WEAK":
            required.add(name)
    return defined, required


abis = [("arm64-v8a","AArch64","aarch64-linux-android","ELF64"),("armeabi-v7a","ARM","arm-linux-androideabi","ELF32")]
names = {f"lib{n}.so" for n in "avutil avcodec avformat swscale swresample media3ext ass".split()}
platform = {f"lib{n}.so" for n in "android log jnigraphics z m dl c".split()}
assert {k for k in z.namelist() if k.endswith(".so")} == {f"jni/{a}/{n}" for a, *_ in abis for n in names}
ff = Path("work/ffmpeg")
audio_source = Path("work/media3ext/src/main/cpp/ffaudio.cpp").read_text()
for contract in ("struct FrameGuard", "FrameGuard frameGuard{av_frame_alloc()};",
                "std::memcpy(outputBuffer + outSize, frame->data[0],",
                "while (swr_get_out_samples(resampleContext, 0) >= 1)",
                "swr_convert(resampleContext, drainPlanes, pending, nullptr, 0)",
                'LOGD("av3a-stats win='):
    assert contract in audio_source, contract
assert sum(len(re.findall(r"\bassert\s*\(", p.read_text(errors="ignore")))
               for p in (ff / "sources/ffmpeg-9.1/dependency/avs3a/src").glob("*.[ch]")) > 0
conf = (ff / "setup.sh").read_text()
required = set(re.search(r'ENABLED_DECODERS="(.*?)"', conf)[1].upper().split())
ass = set((ff / "sources/libass-0.17.5/libass/libass.sym").read_text().split())
assert len(ass) == 50
sysroot = Path(os.environ["NDK"]) / "toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib"
for abi, machine, triple, bits in abis:
    flags_path = ff / "build" / "arcdav3a" / abi / "CMakeFiles/arcdav3a.dir/flags.make"
    flags = flags_path.read_text()
    cflags = next(line.split("=", 1)[1].split() for line in flags.splitlines() if line.startswith("C_FLAGS ="))
    toggles = [arg for arg in cflags if arg.startswith(("-D", "-U")) and "NDEBUG" in arg]
    assert "-O3" in cflags and toggles and toggles[-1] == "-UNDEBUG", (abi, cflags)
    cache = (ff / "build" / "arcdav3a" / abi / "CMakeCache.txt").read_text()
    assert "CMAKE_C_FLAGS_RELEASE:STRING=-O3 -UNDEBUG" in cache, abi
    exports = {n: symbols(sysroot / triple / "23" / n)[0] for n in platform}
    imports, deps = {}, {}
    config = (ff / "build" / abi / "config_components.h").read_text()
    dec = set(re.findall(r"^#define CONFIG_(\w+)_DECODER 1$", config, re.M))
    assert required <= dec and len(dec) == 37, dec
    for proto in "file http https mmsh mmst pipe rtmp rtmps rtmpt rtmpts rtp tls".split():
        assert f"CONFIG_{proto.upper()}_PROTOCOL 1" in config, proto
    for n in sorted(names):
        member = f"jni/{abi}/{n}"
        path = Path("package") / member
        assert z.read(member) == path.read_bytes()
        hdr = readelf("-h", "-l", "-d", path)
        assert bits in hdr and re.search(r"Machine:\s+" + machine + r"\s*$", hdr, re.M), n
        assert f"Library soname: [{n}]" in hdr and not re.search(r"TEXTREL|RPATH|RUNPATH", hdr), n
        align = [int(row.split()[-1], 16) for row in hdr.splitlines() if row.lstrip().startswith("LOAD ")]
        assert align and min(align) >= 16384, (n, align)
        deps[n] = set(re.findall(r"Shared library: \[([^]]+)\]", hdr))
        assert deps[n] <= platform | names, (n, deps[n])
        exports[n], imports[n] = symbols(path)
        assert not any(x.startswith(("_ZNSt6__ndk1", "__cxa_", "_Unwind_")) for x in exports[n])
    for n in names:
        missing = imports[n] - set().union(*(exports[s] for s in deps[n]))
        assert not missing, (abi, n, missing)
    jni = exports["libmedia3ext.so"]
    assert "JNI_OnLoad" in jni and {x for x in jni if x.startswith("Java_")} == native
    assert exports["libass.so"] == ass and "libass.so" in deps["libmedia3ext.so"]
    media = z.read(f"jni/{abi}/libmedia3ext.so")
    for marker in (b"av3a-stats win=", b"Failed to reallocate buffer for direct copy.",
                   b"Failed to reallocate output buffer for swr drain."):
        assert marker in media, (abi, marker)
    codec = z.read(f"jni/{abi}/libavcodec.so")
    for tag in ("libarcdav3a AV3A", "AV3A Audio Vivid", "libuavs3d", "WebHTV HPM 15.0", "Unsupported AVS3 profile",
                lock["avs3_video"]["decoder"]["commit"], lock["avs3_video"]["high_decoder"]["commit"],
                "libdav1d", "libvpx", "ape"):
        assert tag.encode() in codec, tag
    assert f"FFmpeg version 9.1-fongmi-{F}".encode() in z.read(f"jni/{abi}/libavutil.so")
    mpv = lock_file.parents[1] / "app/src" / abi.replace("-", "_") / "assets/mpv-libs" / abi
    assert not names.intersection(p.name for p in mpv.glob("*.so"))
    print(abi, "7 ELF; 16 KiB; API23 imports resolved; 27 JNI; 50 ASS exports; 37 decoders")
