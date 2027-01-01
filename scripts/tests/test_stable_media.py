"""Release gate for WebHTV's local Media3 and nextlib publications."""

import hashlib
import io
import json
import re
import unittest
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
MAVEN = ROOT / "third_party/maven"
LOCK = json.loads((ROOT / "third_party/media-lock.json").read_text(encoding="utf-8"))
CATALOG = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
MEDIA = LOCK["fongmi_media"]["version"]
NEXT = LOCK["nextlib"]["version"]
MODULES = re.findall(r'group = "androidx.media3", name = "(media3-[^"]+)", version.ref = "media3"', CATALOG)


def artifact(group, module, version):
    return MAVEN / group.replace(".", "/") / module / version / f"{module}-{version}.aar"


class MediaReleaseTest(unittest.TestCase):
    def test_release_coordinates(self):
        self.assertEqual(MEDIA, "1.12.0-rc02-fongmi")
        self.assertEqual(LOCK["nextlib"]["upstream_version"], "1.12.0-rc02-0.21.0")
        self.assertTrue(NEXT.startswith("1.12.0-rc02-0.21.0-"), NEXT)
        self.assertIn(f'media3 = "{MEDIA}"', CATALOG)
        self.assertIn(f'nextlib = "{NEXT}"', CATALOG)
        self.assertEqual(len(set(MODULES)), 17)

    def test_media3_runtime_version(self):
        with zipfile.ZipFile(artifact("androidx.media3", "media3-common", MEDIA)) as aar:
            with zipfile.ZipFile(io.BytesIO(aar.read("classes.jar"))) as jar:
                info = jar.read("androidx/media3/common/MediaLibraryInfo.class")
        self.assertIn(b"AndroidXMedia3/1.12.0-rc02", info, "Media3 still reports an old core")

    def test_release_publications(self):
        modules = [("androidx.media3", name, MEDIA) for name in MODULES]
        modules.append(("io.github.anilbeesetti", "nextlib-media3ext", NEXT))
        for group, name, version in modules:
            with self.subTest(module=name):
                aar = artifact(group, name, version)
                pom = ET.parse(aar.with_suffix(".pom"))
                metadata = json.loads(aar.with_suffix(".module").read_text(encoding="utf-8"))
                for part, key, value in (("groupId", "group", group),
                                         ("artifactId", "module", name), ("version", "version", version)):
                    self.assertEqual(pom.findtext("{*}" + part), value)
                    self.assertEqual(metadata["component"][key], value)
                for dep in pom.findall("./{*}dependencies/{*}dependency"):
                    if dep.findtext("{*}groupId") == "androidx.media3":
                        self.assertEqual(dep.findtext("{*}version"), MEDIA)
                files = {}
                for variant in metadata["variants"]:
                    for dep in variant.get("dependencies", []):
                        if dep["group"] == "androidx.media3":
                            self.assertEqual(dep["version"]["requires"], MEDIA)
                    for entry in variant.get("files", []):
                        files[entry["name"]] = entry
                for path in (aar, aar.with_name(aar.stem + "-sources.jar")):
                    contents = path.read_bytes()
                    self.assertEqual(files[path.name]["size"], len(contents))
                    self.assertEqual(files[path.name]["sha256"], hashlib.sha256(contents).hexdigest())

    def test_nextlib_decoders_both_abis(self):
        with zipfile.ZipFile(artifact("io.github.anilbeesetti", "nextlib-media3ext", NEXT)) as aar:
            self.assertEqual({p.split("/")[1] for p in aar.namelist() if p.endswith(".so")},
                             {"arm64-v8a", "armeabi-v7a"})
            for abi in ("arm64-v8a", "armeabi-v7a"):
                with self.subTest(abi=abi):
                    codec = aar.read(f"jni/{abi}/libavcodec.so")
                    self.assertIn(f"jni/{abi}/libmedia3ext.so", aar.namelist())
                    for marker in [b"libarcdav3a AV3A", b"libuavs3d", b"WebHTV HPM 15.0"]:
                        self.assertTrue(marker in codec, marker)
                    self.assertFalse(b"libmvcodec.so" in codec, "unexpected MPV dependency")

    def test_nextlib_does_not_shadow_app_libraries(self):
        # Android may reuse a loaded SONAME even when MPV loads its copy from assets.
        with zipfile.ZipFile(artifact("io.github.anilbeesetti", "nextlib-media3ext", NEXT)) as aar:
            for abi in ("arm64-v8a", "armeabi-v7a"):
                with self.subTest(abi=abi):
                    prefix = f"jni/{abi}/"
                    names = [p[len(prefix):] for p in aar.namelist() if p.startswith(prefix) and p.endswith(".so")]
                    self.assertEqual(len(names), len(set(names)))
                    self.assertNotIn("libexo_ass.so", names)
                    self.assertNotIn("libc++_shared.so", names)
                    mpv = ROOT / "app/src" / abi.replace("-", "_") / "assets/mpv-libs" / abi
                    self.assertFalse(set(names).intersection(p.name for p in mpv.glob("*.so")))
                    runtime = ROOT / "app/src/main/jniLibs" / abi / "libc++_shared.so"
                    if runtime.is_file():
                        self.assertEqual(hashlib.sha256(runtime.read_bytes()).digest(),
                                         hashlib.sha256((mpv / runtime.name).read_bytes()).digest())
