#!/usr/bin/env python3
"""Verify complete Media3 publications, including post-patch source blob identities."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CHECKSUMS = ("md5", "sha1", "sha256", "sha512")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def verify_patch(root, entry):
    path = root / entry["path"]
    require(path.resolve().parent == (root / "third_party/patches").resolve(), f"Invalid patch: {path}")
    patch = path.read_bytes()
    require(hashlib.sha256(patch).hexdigest() == entry["sha256"], f"Patch identity mismatch: {path}")
    return patch


def source_blobs(root, media):
    """Read final Git blob IDs in patch order. Check against sources.jar, not the working tree."""
    blobs = {}
    for entry in media["patches"]:
        for diff in verify_patch(root, entry).split(b"diff --git ")[1:]:
            name = re.match(rb"a/(libraries/([^/]+)/src/main/(?:java|kotlin)/(.+?\.(?:java|kt))) b/\1\n", diff)
            if not name:
                continue
            index = re.search(rb"^index [a-f0-9]{40}\.\.([a-f0-9]{40})", diff, re.M)
            require(index, f"Expected --full-index: {name[1]}")
            module = "media3-" + name[2].decode().replace("_", "-")
            blobs.setdefault(module, {})[name[3].decode()] = index[1].decode()
    return blobs


def check_source(source_jar, blobs):
    with zipfile.ZipFile(source_jar) as sources:
        names = set(sources.namelist())
        for name, expected in blobs.items():
            if expected == "0" * 40:
                require(name not in names, f"Deleted source still published: {name}")
                continue
            require(name in names, f"Missing patched source: {name}")
            data = sources.read(name)
            obj = f"blob {len(data)}".encode() + bytes(1) + data
            require(hashlib.sha1(obj).hexdigest() == expected, f"Patched source mismatch: {name}")


def checksums(path):
    data = path.read_bytes()
    sums = {key: hashlib.new(key, data).hexdigest() for key in CHECKSUMS}
    for key, digest in sums.items():
        sidecar = path.with_name(path.name + "." + key)
        require(sidecar.read_text().strip() == digest, f"Maven checksum mismatch: {sidecar}")
    return {"size": len(data), **sums}


def verify_module(repository, entry, version, blobs):
    group, module, locked = entry["coordinate"].split(":")
    require(group == "androidx.media3" and locked == version, f"Wrong coordinate: {entry}")
    location = repository / "androidx/media3" / module / version
    name = module + "-" + version
    files = {}
    for kind, suffix in (("aar", ".aar"), ("sources", "-sources.jar"), ("pom", ".pom"), ("module", ".module")):
        path = location / (name + suffix)
        files[kind] = (path, checksums(path))
    pom = ET.parse(files["pom"][0])
    metadata = json.loads(files["module"][0].read_text())
    for tag, key, value in (("groupId", "group", group), ("artifactId", "module", module), ("version", "version", version)):
        require(pom.findtext("{*}" + tag) == metadata["component"][key] == value, f"Coordinate mismatch: {name}")
    for dep in pom.findall("./{*}dependencies/{*}dependency"):
        if dep.findtext("{*}groupId") == group:
            require(dep.findtext("{*}version") == version, f"Mixed Media3 POM dependency: {name}")
    payloads = {path.name: sums for kind, (path, sums) in files.items() if kind in ("aar", "sources")}
    seen = set()
    for variant in metadata["variants"]:
        for dep in variant.get("dependencies", []):
            if dep["group"] == group:
                require(dep["version"]["requires"] == version, f"Mixed Media3 metadata dependency: {name}")
        for file in variant.get("files", []):
            key = file["name"]
            require(key in payloads and file["url"] == key and
                    all(file.get(k) == value for k, value in payloads[key].items()), "Gradle metadata mismatch: " + key)
            seen.add(key)
    require(seen == payloads.keys(), f"Missing Gradle payload: {name}")
    for kind, (path, sums) in files.items():
        require(sums["sha256"] == entry[kind + "_sha256"], f"Media lock mismatch: {path}")
    check_source(files["sources"][0], blobs)
    with zipfile.ZipFile(files["aar"][0]) as aar:
        with zipfile.ZipFile(io.BytesIO(aar.read("classes.jar"))) as jar:
            names = jar.namelist()
            require(any(n.endswith(".class") for n in names), f"Empty classes.jar: {name}")
            if module == "media3-common":
                actual = jar.read("androidx/media3/common/MediaLibraryInfo.class")
                require(("AndroidXMedia3/" + version.removesuffix("-fongmi")).encode() in actual, "Stale core version")


def verify(root, repository):
    media = json.loads((root / "third_party/media-lock.json").read_text())["fongmi_media"]
    version = media["version"]
    catalog = (root / "gradle/libs.versions.toml").read_text()
    require(f'media3 = "{version}"' in catalog, "Media3 version mismatch")
    names = re.findall(r'group = "androidx.media3", name = "(media3-[^"]+)", version.ref = "media3"', catalog)
    entries = media["artifact_overrides"]
    require(len(set(names)) == 17 and sorted(names) == sorted(e["coordinate"].split(":")[1] for e in entries),
            "Incomplete or unexpected Media3 publication")
    expected = set(names)
    staged = repository / "androidx/media3"
    require({p.name for p in staged.iterdir()} == expected, "Unexpected Media3 modules")
    blobs = source_blobs(root, media)
    require({"media3-common", "media3-exoplayer", "media3-extractor", "media3-ui-danmaku"} <= blobs.keys(),
            "Missing Media3 port sources")
    for item in entries:
        module = item["coordinate"].split(":")[1]
        path = staged / module / "maven-metadata.xml"
        checksums(path)
        listing = ET.parse(path)
        require(listing.findtext("groupId") == "androidx.media3" and listing.findtext("artifactId") == module
                and listing.findtext("versioning/latest") == listing.findtext("versioning/release") == version
                and version in [e.text for e in listing.findall("versioning/versions/version")],
                f"Stale Maven listing: {module}")
        verify_module(repository, item, version, blobs.get(module, {}))
    print(f"Verified {len(entries)} Media3 modules, {sum(len(blobs.get(k, {})) for k in names)} patched sources")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--maven", type=Path, default=ROOT / "third_party/maven")
    mode.add_argument("--apply", type=Path, help="Replay locked patches into a fresh Media3 checkout")
    args = parser.parse_args()
    if args.apply:
        lock = json.loads((ROOT / "third_party/media-lock.json").read_text())["fongmi_media"]
        patches = [verify_patch(ROOT, entry) for entry in lock["patches"]]
        require(patches, "Media3 patch list is empty")
        for patch in patches:
            subprocess.run(["git", "apply", "--index", "-"], cwd=args.apply, input=patch, check=True)
    else:
        verify(ROOT, args.maven)
