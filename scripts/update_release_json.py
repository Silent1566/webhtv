"""更新 Release 目录下的双端更新 JSON：版本号、下载地址、体积、sha256、变更说明。

用法：python scripts/update_release_json.py --version 5.6.54 --code 614 --date 2026-12-01
依赖：Release/apk 下已存在对应 APK（先编译再执行）。
"""
import argparse
import hashlib
import json
import os
from collections import OrderedDict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RELEASE = os.path.join(ROOT, "Release")
APK_DIR = os.path.join(RELEASE, "apk")

TARGETS = [
    ("leanback-armeabi_v7a.json", "leanback-armeabi_v7a.apk", "leanback", "armeabi-v7a",
     "电视 / 盒子端（armeabi-v7a）"),
    ("mobile-arm64_v8a.json", "mobile-arm64_v8a.apk", "mobile", "arm64-v8a",
     "手机 / 盒子端（arm64-v8a）"),
]


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True)
    ap.add_argument("--code", required=True, type=int)
    ap.add_argument("--date", required=True)
    ap.add_argument("--desc", required=True)
    ap.add_argument("--note", action="append", required=True,
                    help="本次变更说明，可重复，按传入顺序置于最前")
    args = ap.parse_args()

    tag = "v" + args.version
    base_url = "https://github.com/AZHUZHITAN/webhtv/releases/download/" + tag

    for json_name, apk_name, channel, abi, label in TARGETS:
        apk_path = os.path.join(APK_DIR, apk_name)
        if not os.path.isfile(apk_path):
            raise SystemExit("缺少 APK：%s" % apk_path)
        size = os.path.getsize(apk_path)
        digest = sha256(apk_path)
        url = base_url + "/" + apk_name

        path = os.path.join(RELEASE, json_name)
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f, object_pairs_hook=OrderedDict)

        data["name"] = tag
        data["versionName"] = args.version
        data["code"] = args.code
        data["desc"] = "%s %s：%s" % (label, args.version, args.desc)
        data["notes"] = "\n".join(args.note)
        data["apk"] = apk_name
        data["size"] = size
        data["sha256"] = digest
        data["downloads"]["github"]["url"] = url
        data["publishDate"] = args.date

        packages = data.get("packages") or []
        if packages:
            packages[0]["name"] = apk_name
            packages[0]["url"] = url
            packages[0]["size"] = size
            packages[0]["sha256"] = digest
            packages[0]["channel"] = channel
            packages[0]["abi"] = abi

        changelog = data.get("changelog") or []
        data["changelog"] = list(args.note) + changelog

        with open(path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
            f.write("\n")
        print("updated %s  size=%d  sha256=%s" % (json_name, size, digest))


if __name__ == "__main__":
    main()
