#!/usr/bin/env python3
"""在隔离的 Linux TinyDroid 设备上验证 WebHTV 手机版 ARM64 Debug APK。"""

from __future__ import annotations

import argparse
import fcntl
import hashlib
import os
from pathlib import Path
import platform
import re
import shutil
import signal
import subprocess
import sys
import tarfile
import tempfile
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / "app/build/outputs/apk/mobileArm64_v8a/debug/app-mobile-arm64_v8a-debug.apk"
VERSION = "v0.11.5"
ARCHIVE = f"tinydroid-{VERSION}-linux-x86_64.tar.xz"
URL = f"https://github.com/zhinea/tinydroid/releases/download/{VERSION}/{ARCHIVE}"
SHA256 = "ea4dda0ab312f455ba64d6c276074c3736fa8a7643086c8d2b88c5ec30207730"
ACTIVITY = "com.fongmi.android.tv.ui.activity."
SERIAL = "127.0.0.1:5555"
OUT = Path("/out")


def runtime(cache: Path, work: Path) -> Path:
    archive = cache / ARCHIVE
    source = archive if archive.exists() else work / ARCHIVE
    if not source.exists():
        print(f"下载 {URL}", flush=True)
        subprocess.run(["curl", "--proto", "=https", "-fsSL", "--max-time", "120",
                        "-o", source, URL], check=True)
    if hashlib.sha256(source.read_bytes()).hexdigest() != SHA256:
        raise ValueError(f"TinyDroid 校验失败，请检查或移除缓存 {archive}")
    if source != archive:
        with tempfile.TemporaryDirectory(dir=cache) as temp:
            staged = Path(temp) / ARCHIVE
            shutil.copyfile(source, staged)
            staged.replace(archive)
    with tarfile.open(source) as bundle:
        bundle.extractall(work, filter="data")
    return work / "tinydroid-linux-x86_64"


def sdk_tool(name: str) -> Path:
    if path := shutil.which(name):
        return Path(path).resolve()
    for home in (os.getenv("ANDROID_HOME"), os.getenv("ANDROID_SDK_ROOT"),
                 Path.home() / "android-sdk", Path.home() / "Android/Sdk"):
        if home:
            pattern = "build-tools/*/aapt" if name == "aapt" else "platform-tools/adb"
            for tool in sorted(Path(home).glob(pattern), reverse=True):
                if os.access(tool, os.X_OK):
                    return tool.resolve()
    raise ValueError(f"缺少 Android SDK 工具 {name}，请配置 ANDROID_HOME")


def check_apk(badging: str) -> str:
    match = re.search(r"^package: name='([\w.]+)'", badging, re.M)
    if not match or not re.fullmatch(r"com\.silent\.android\.webhtv(?:\.\w+)*", match[1]):
        raise ValueError("仅支持 WebHTV APK")
    if ("application-debuggable" not in badging.splitlines()
            or "native-code: 'arm64-v8a'" not in badging.splitlines()
            or "android.software.leanback" in badging):
        raise ValueError("仅支持 mobile arm64-v8a Debug，电视版请使用已分配的设备")
    return match[1]


def center(node: ET.Element) -> tuple[int, int]:
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if bounds:
        left, top, right, bottom = map(int, bounds.groups())
        if left < right and top < bottom:
            return (left + right) // 2, (top + bottom) // 2
    raise ValueError(f"控件坐标无效 {node.get('resource-id')}")


# Only the private network/PID namespace runs these commands.
def adb(*args: str) -> bytes:
    result = subprocess.run(["/adb", "-s", SERIAL, *args], stdout=subprocess.PIPE,
                            check=True, timeout=30)
    return result.stdout


def screenshot(label: str) -> None:
    png = adb("exec-out", "screencap", "-p")
    if not png.startswith(b"\x89PNG\r\n\x1a\n") or not png.endswith(b"IEND\xaeB`\x82"):
        raise ValueError(f"{label} 截图失败")
    (OUT / f"{label}.png").write_bytes(png)


def page(package: str, label: str, *ids: str) -> dict[str, ET.Element]:
    deadline = time.monotonic() + 12
    while time.monotonic() < deadline:
        # ADB survives app startup, but the first shell or view dump can exit
        # before the new process has a window. Only retry read-only probes.
        time.sleep(0.35)
        try:
            state = adb("shell", "dumpsys", "activity", "activities").decode()
            resumed = next((line for line in state.splitlines() if "mResumedActivity" in line), "")
            if "CrashActivity" in resumed:
                raise RuntimeError("进入 CrashActivity")
            if f"{package}/" not in resumed:
                continue
            adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
            xml = adb("shell", "cat", "/sdcard/window.xml")
            (OUT / f"{label}.xml").write_bytes(xml)
            tree = ET.fromstring(xml)
        except (subprocess.CalledProcessError, ET.ParseError):
            continue
        nodes = {node.get("resource-id"): node for node in tree.iter("node")}
        if all(f"{package}:id/{name}" in nodes for name in ids):
            screenshot(label)
            print(f"已验证 {label} · {', '.join(ids)}", flush=True)
            return {name: nodes[f"{package}:id/{name}"] for name in ids}
    raise RuntimeError(f"{label} 等待控件超时 {ids}")


def playing(log: bytes) -> bool:
    positions = [int(ms) for ms in re.findall(rb"video\.syncKaraokePosition pos=(\d+)", log)]
    return (b"action=first-frame " in log and b"playing changed isPlaying=true" in log
            and len(positions) >= 2 and positions[-1] - positions[0] >= 1000)


def make_pattern(target: Path) -> None:
    subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i",
                    "testsrc2=s=320x180:r=15:d=18", "-c:v", "libx264", "-threads", "2",
                    "-pix_fmt", "yuv420p", target], check=True, timeout=15)


def play_pattern(package: str) -> None:
    adb("push", "/work/pattern.mp4", "/sdcard/Download/pattern.mp4")
    adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "video/mp4",
        "-d", "file:///sdcard/Download/pattern.mp4", "-n", f"{package}/{ACTIVITY}HomeActivity")
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        time.sleep(0.5)
        if playing(adb("logcat", "-d")):
            screenshot("playback")
            print("已验证本地 H.264 首帧和播放进度", flush=True)
            return
    raise RuntimeError("未检测到本地 H.264 首帧、播放状态或连续进度")


def check_device(package: str, playback: bool = False) -> None:
    with (OUT / "tinydroid.log").open("wb") as log:
        server = subprocess.Popen(["/td/tinydroid", "--serve", "8080", "--adb", "5555",
                                   "--no-stats", "--data", "/work/data", "--sys", "/td/image",
                                   "--locale", "zh-CN", "--gl", "cpu"], stdout=log, stderr=log)
    try:
        for _ in range(30):
            if server.poll() is not None:
                raise RuntimeError(f"TinyDroid 提前退出 ({server.returncode})")
            result = subprocess.run(["/adb", "connect", SERIAL], stdout=subprocess.PIPE, timeout=5)
            if b"connected to " + SERIAL.encode() in result.stdout:
                break
            time.sleep(0.3)
        else:
            raise RuntimeError("等待本地 ADB 超时")
        if adb("shell", "getprop", "ro.build.version.sdk").strip() != b"30":
            raise RuntimeError("设备 API 不符")
        installed = adb("install", "-r", "/test.apk")
        if b"Success" not in installed.splitlines():
            raise RuntimeError(f"覆盖安装失败 {installed!r}")
        adb("shell", "am", "start", "-n", f"{package}/{ACTIVITY}HomeActivityCurrent")
        home = page(package, "home", "search", "setting")
        adb("shell", "input", "tap", *map(str, center(home["search"])))
        page(package, "search", "keyword")
        adb("shell", "input", "keyevent", "4")
        home = page(package, "return", "search", "setting")
        adb("shell", "input", "tap", *map(str, center(home["setting"])))
        page(package, "settings", "vodHome", "enhance")
        if playback:
            play_pattern(package)
    except Exception:
        try:
            screenshot("failure")
        except (OSError, subprocess.SubprocessError, ValueError):
            pass
        raise
    finally:
        try:
            (OUT / "logcat.txt").write_bytes(adb("logcat", "-d"))
        finally:
            server.terminate()
    logs = (OUT / "tinydroid.log").read_text(errors="replace")
    logs += (OUT / "logcat.txt").read_text(errors="replace")
    if re.search(r"AndroidRuntime: (?:uncaught|FATAL EXCEPTION)|App has crashed", logs):
        raise RuntimeError("运行日志中检测到应用崩溃")


def sandbox(runtime_dir: Path, apk: Path, output: Path, work: Path) -> list[str]:
    # v0.11.5 updates its temporary image on first boot. Share /dev/full for
    # the upstream single-instance check, never the host ADB server or HOME.
    return [
        "bwrap", "--die-with-parent", "--new-session", "--unshare-pid", "--unshare-net",
        "--unshare-ipc", "--unshare-uts", "--clearenv", "--setenv", "PATH", "/usr/bin:/bin",
        "--setenv", "HOME", "/work", "--setenv", "LANG", "C.UTF-8",
        "--ro-bind", "/usr", "/usr", "--symlink", "usr/bin", "/bin",
        "--symlink", "usr/lib", "/lib", "--symlink", "usr/lib64", "/lib64",
        "--dev", "/dev", "--dev-bind", "/dev/full", "/dev/full", "--proc", "/proc",
        "--tmpfs", "/tmp", "--ro-bind", "/etc/fonts", "/etc/fonts",
        "--ro-bind", "/etc/ld.so.cache", "/etc/ld.so.cache",
        "--ro-bind", str(runtime_dir), "/td", "--bind", str(runtime_dir / "image"), "/td/image",
        "--ro-bind", str(apk), "/test.apk", "--ro-bind", str(sdk_tool("adb")), "/adb",
        "--ro-bind", str(Path(__file__).resolve()), "/runner/tinydroid_smoke.py",
        "--bind", str(output), "/out", "--bind", str(work / "device"), "/work",
        "--chdir", "/runner", "--", "/usr/bin/python3", "-B", "-c",
        "import sys, tinydroid_smoke as smoke; smoke.check_device(sys.argv[1], sys.argv[2] == '1')",
    ]


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, default=APK, help="现有 mobile ARM64 Debug APK")
    parser.add_argument("--playback", action="store_true", help="附加本地 H.264 首帧及进度检查")
    args = parser.parse_args()
    apk = args.apk.resolve(strict=True)
    if platform.system() != "Linux" or platform.machine() != "x86_64" or not shutil.which("bwrap"):
        raise RuntimeError("需要 Linux x86_64 和 bubblewrap")
    badging = subprocess.check_output([sdk_tool("aapt"), "dump", "badging", apk], text=True)
    package = check_apk(badging)
    cache = Path.home() / ".cache/webhtv-tinydroid"
    cache.mkdir(mode=0o700, parents=True, exist_ok=True)
    with (cache / "device.lock").open("a") as lock:
        print("等待本机 TinyDroid 队列…", flush=True)
        fcntl.flock(lock, fcntl.LOCK_EX)
        results = ROOT / "build/tinydroid"
        results.mkdir(parents=True, exist_ok=True)
        output = Path(tempfile.mkdtemp(prefix=time.strftime("%Y%m%d-%H%M%S-"), dir=results))
        print(f"验证结果 {output}", flush=True)
        print(f"APK {apk} · {package} · TinyDroid {VERSION}", flush=True)
        with tempfile.TemporaryDirectory(prefix="webhtv-tinydroid-") as temp:
            work = Path(temp)
            (work / "device").mkdir()
            if args.playback:
                make_pattern(work / "device/pattern.mp4")
            command = sandbox(runtime(cache, work), apk, output, work)
            result = subprocess.run([*command, package, str(int(args.playback))], timeout=120)
            if result.returncode:
                raise RuntimeError(f"本地验证失败 ({result.returncode})，请查看 {output}")
        print(f"PASS · 手机版本地冒烟验证通过 · {output}")


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    try:
        main()
    except (OSError, subprocess.SubprocessError, tarfile.TarError, RuntimeError, ValueError) as exc:
        sys.exit(f"FAIL · {exc}")
