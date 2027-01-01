"""Assemble the local Maven layout in the build stage; no upload or installation."""
import hashlib
import json
import os
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

G = "io.github.anilbeesetti"
A = "nextlib-media3ext"
lock = json.loads(Path(sys.argv[1]).read_text())
V = lock["nextlib"]["version"]
M = lock["fongmi_media"]["version"]
out = Path("maven") / G.replace(".", "/") / A / V
out.mkdir(parents=True)
prefix = f"{A}-{V}"
aar, src, pom, module = (out / (prefix + suffix) for suffix in (".aar", "-sources.jar", ".pom", ".module"))


def archive(target, entries):
    with ZipFile(target, "w") as z:
        for name, item in sorted(entries.items()):
            info = ZipInfo(name, (1980, 2, 1, 0, 0, 0))
            info.external_attr = 0o100644 << 16
            raw = item.read_bytes() if isinstance(item, Path) else item.encode()
            z.writestr(info, raw, compress_type=ZIP_DEFLATED, compresslevel=9)


def tree(root, prefix=""):
    return {prefix + str(x.relative_to(root)): x for x in root.rglob("*") if x.is_file()}


def hashes(file):
    raw = file.read_bytes()
    return {alg: hashlib.new(alg, raw).hexdigest() for alg in ("sha512", "sha256", "sha1", "md5")}


def variant(label, usage, file, deps):
    attrs = {"org.gradle.category": "library", "org.gradle.dependency.bundling": "external",
             "org.gradle.usage": "java-" + usage}
    if file == aar:
        attrs["org.gradle.libraryelements"] = "aar"
    else:
        attrs.update({"org.gradle.category": "documentation", "org.gradle.docstype": "sources"})
    result = {
        "name": f"releaseVariantRelease{label}Publication",
        "attributes": attrs,
        "files": [dict(name=file.name, url=file.name, size=file.stat().st_size, **hashes(file))],
    }
    if deps:
        result["dependencies"] = [dict(group=g, module=a, version={"requires": v}) for g, a, v, _ in deps]
    return result


main = Path("work/media3ext/src/main")
libs = Path("work/ffmpeg")
licenses = libs / "build/external" / lock["nextlib"]["abis"][0] / "share/licenses"
manifest = (main/"AndroidManifest.xml").read_text().replace('xmlns:android=','package="io.github.anilbeesetti.nextlib.media3ext" xmlns:android=').replace("</manifest>",'    <uses-sdk android:minSdkVersion="23" />\n</manifest>')
meta = "aarFormatVersion=1.0\naarMetadataVersion=1.0\nminCompileSdk=37\nminCompileSdkExtension=0\nminAndroidGradlePluginVersion=1.0.0\ncoreLibraryDesugaringEnabled=false\n"
entries = {
    "AndroidManifest.xml": manifest,
    "R.txt": "",
    "classes.jar": Path("classes.jar"),
    "proguard.txt": Path("work/media3ext/consumer-rules.pro"),
    "META-INF/com/android/build/gradle/aar-metadata.properties": meta,
    **tree(Path("package/jni"), "jni/"),
    **tree(main / "assets", "assets/"),
    **tree(libs / "output/licenses", "assets/"),
    **tree(licenses / "arcdav3a", "assets/native-dependencies/arcdav3a/"),
    "assets/licenses/hpm-avs3.txt": licenses / "hpm-avs3/LICENSE",
    "assets/licenses/sse2neon.txt": licenses / "hpm-avs3/SSE2NEON",
    "assets/native-dependencies/nextlib/LICENSE": Path("work/LICENSE"),
    "assets/native-dependencies/android-ndk/NOTICE.toolchain": Path(os.environ["NDK"]) / "NOTICE.toolchain",
}
for notice in ("libvpx-1.13.0/LICENSE", "libvpx-1.13.0/PATENTS", "ffmpeg-9.1/COPYING.LGPLv3",
               "ffmpeg-9.1/COPYING.GPLv3", "ffmpeg-9.1/LICENSE.md", "dav1d-1.5.4/COPYING",
               "mbedtls-3.6.7/LICENSE"):
    entries["assets/native-dependencies/" + notice] = libs / "sources" / notice
archive(aar, entries)
archive(src, {**tree(main / "java"), **tree(main / "cpp", "cpp/"), "META-INF/LICENSE": Path("work/LICENSE")})

# Preserve the original component order and exact POM formatting.
dep = [
    ("org.jetbrains.kotlin", "kotlin-stdlib", "2.3.20", "compile"),
    ("androidx.media3", "media3-exoplayer", M, "runtime"),
    ("androidx.media3", "media3-datasource", M, "runtime"),
    ("androidx.annotation", "annotation", "1.11.0", "runtime"),
    ("com.google.errorprone", "error_prone_annotations", "2.48.0", "runtime"),
]
p = [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<project xmlns="http://maven.apache.org/POM/4.0.0">',
    "  <!-- do_not_remove: published-with-gradle-metadata -->",
    "  <modelVersion>4.0.0</modelVersion>",
    f"  <groupId>{G}</groupId>",
    f"  <artifactId>{A}</artifactId>",
    f"  <version>{V}</version>",
    "  <packaging>aar</packaging>",
    "  <name>NextLib Media3 Extensions</name>",
    "  <description>Android library providing FFmpeg extensions for Media3</description>",
    "  <url>https://github.com/anilbeesetti/nextlib</url>",
    "  <licenses><license><name>GNU General Public License v3.0</name><url>https://www.gnu.org/licenses/gpl-3.0.html</url><distribution>repo</distribution></license></licenses>",
    "  <developers><developer><id>anilbeesetti</id><name>Anil Kumar Beesetti</name></developer></developers>",
    "  <scm><url>https://github.com/anilbeesetti/nextlib</url></scm>",
    "  <dependencies>",
]
for g, a, v, scope in dep:
    p.extend(["    <dependency>", f"      <groupId>{g}</groupId>", f"      <artifactId>{a}</artifactId>",
              f"      <version>{v}</version>", f"      <scope>{scope}</scope>", "    </dependency>"])
pom.write_text("\n".join(p + ["  </dependencies>", "</project>", ""]))
metadata = {
    "formatVersion": "1.1",
    "component": dict(group=G, module=A, version=V, attributes={"org.gradle.status": "release"}),
    "variants": [variant("Api", "api", aar, dep[:1]), variant("Runtime", "runtime", aar, dep),
                 variant("Source", "runtime", src, [])],
}
module.write_text(json.dumps(metadata, indent=2) + "\n")
for file in (aar, src, pom, module):
    digests = hashes(file)
    for alg, digest in digests.items():
        Path(f"{file}.{alg}").write_text(digest + "\n")
    print(digests["sha256"], "", file)
