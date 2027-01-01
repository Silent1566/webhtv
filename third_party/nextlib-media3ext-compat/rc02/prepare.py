"""Resolve verified RC02 inputs into an empty staging directory, never the checkout."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT, NEXT = map(Path, sys.argv[1:])
GRADLE = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle"))
CACHE = Path(os.getenv("NEXTLIB_CACHE", ROOT / ".gradle/nextlib-rc02-inputs"))
FF = Path("work/ffmpeg")
CP = Path("cp")


def digest(file):
    with file.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def stage_sources():
    lock = json.loads((ROOT / "third_party/media-lock.json").read_text())
    expected = {
        "commit": "d274bea48e3e5f62bde778397084e03d4de1891d",
        "version": "1.12.0-rc02-0.21.0-fongmi-softload-av3a-avs3-ffmpeg91-r1",
        "ffmpeg_commit": "6ce72d7d1b3fc03850fb07df8ac6443e92825e56",
        "ndk": "28.2.13676358", "cmake": "3.22.1",
        "abis": ["arm64-v8a","armeabi-v7a"],
    }
    for key, value in expected.items():
        if lock["nextlib"][key] != value:
            raise SystemExit(f"Incompatible nextlib.{key}: expected {value}")
    if lock["fongmi_media"]["version"] != "1.12.0-rc02-fongmi":
        raise SystemExit("Incompatible Media3 runtime version")
    patch = lock["avs3_video"]["ffmpeg_patch"]
    file = ROOT / "third_party/patches/ffmpeg-avs3.patch"
    if not (file == ROOT / patch["path"] and digest(file) == patch["sha256"] ==
            "26c1cfb7fc1bb26fd48ca6b2efc09ea837fd060bcc0e1f578ee97de870585544"):
        raise SystemExit("Unexpected FFmpeg AVS3 patch")

    # Pin the actual patched tree. Ignore Git metadata, old .done markers and binaries.
    paths = [Path(p) for p in ("LICENSE", "ffmpeg/setup.sh", "media3ext/consumer-rules.pro")]
    paths.extend(p.relative_to(NEXT) for p in (NEXT / "media3ext/src/main").rglob("*") if p.is_file())
    fingerprint = hashlib.sha256()
    for p in sorted(paths, key=str):
        target = Path("work") / p
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(NEXT / p, target)
        fingerprint.update(f"{digest(target)}  {p}\n".encode())
    if fingerprint.hexdigest() != "414bc13defada323dd2a14b651505542f9e7fa8a195ecaddda7d6ead9576ff1b":
        raise SystemExit("Expected the RC02 checkout with both WebHTV and AV3A patches applied")
    return file


def acquire(sha, urls, local=()):
    cached = CACHE / sha
    if cached.exists():
        if digest(cached) != sha:
            raise SystemExit(f"Corrupt cached input: {cached}")
        return cached
    for f in local:
        if f.is_file() and digest(f) == sha:
            return f
    if os.getenv("NEXTLIB_OFFLINE") == "1":
        raise SystemExit(f"Missing cached input: {sha} ({urls[0]})")
    with tempfile.NamedTemporaryFile(dir=CACHE, delete=False) as tmp:
        file = Path(tmp.name)
    try:
        for url in urls:
            result = subprocess.run(["curl", "-q", "-fsSL", "--proto", "=https", "--retry", "2",
                                     "--connect-timeout", "20", "--max-time", "900", "-o", file, url])
            if result.returncode == 0 and digest(file) == sha:
                file.replace(cached)
                return cached
        raise SystemExit(f"Cannot fetch verified input {sha}: {urls}")
    finally:
        file.unlink(missing_ok=True)


def maven(sha, coordinate):
    group, artifact, version, ext = coordinate.split(":")
    name = f"{artifact}-{version}.{ext}"
    maven_path = group.replace(".", "/") + f"/{artifact}/{version}/{name}"
    if group.startswith("androidx."):
        repos = ["https://dl.google.com/dl/android/maven2", "https://maven.aliyun.com/repository/google"]
    else:
        repos = ["https://repo.maven.apache.org/maven2"]
    gradle_cache = GRADLE / "caches/modules-2/files-2.1" / group / artifact / version
    file = acquire(sha, [f"{repo}/{maven_path}" for repo in repos], gradle_cache.glob(f"*/{name}"))
    if ext == "aar":
        with ZipFile(file) as z:
            (CP / f"{artifact}.jar").write_bytes(z.read("classes.jar"))
    elif ext == "jar":
        shutil.copyfile(file, CP / name)
    else:
        raise SystemExit(f"Unexpected Maven input: {coordinate}")


def prepare():
    patch = stage_sources()
    CACHE.mkdir(parents=True, exist_ok=True)
    CP.mkdir()
    for row in (HERE / "inputs.lock").read_text().splitlines():
        if not row or row.startswith("#"):
            continue
        sha, dest, *origins = row.split()
        if not re.fullmatch("[0-9a-f]{64}", sha):
            raise SystemExit(f"Missing SHA-256: {row}")
        if dest == "maven":
            maven(sha, *origins)
            continue
        directory = FF / "sources" / dest
        directory.mkdir(parents=True, exist_ok=True)
        paths = ["boost_1_87_0/boost", "boost_1_87_0/LICENSE_1_0.txt"] if dest == "boost" else []
        subprocess.run(["tar", "-xf", acquire(sha, origins), "--strip-components=1",
                        "--no-same-owner", "-C", directory, *paths], check=True)
    src = FF / "sources/ffmpeg-9.1"
    subprocess.run(["patch", "--batch", "--fuzz=0", "-p1", "-i", patch], cwd=src, check=True)
    if digest(src / "libavcodec/libuavs3d.c") != "2f57e3318fc21cf0b1bf00e1f69e9a2370dcc2f119874f43213ed93b4344aa76":
        raise SystemExit("Wrong FFmpeg AVS3 implementation after patch")
    print("Verified patched RC02, FFmpeg 9.1, 16 source archives and 18 Maven inputs")


if __name__ == "__main__":
    prepare()
