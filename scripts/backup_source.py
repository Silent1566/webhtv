"""打包源码备份（排除构建产物与缓存），输出到 Release/webhtv-<版本>-plus-source.zip。

用法：python scripts/backup_source.py --version 5.6.54
排除：各模块 build 目录、.gradle、.cxx、node_modules、.idea、.git、Release 目录本身，
      *.apk / *.aab；保留源码、配置、文档与 .codex/.workbuddy 记录。
"""
import argparse
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

EXCLUDE_DIRS = {
    "build", ".gradle", ".cxx", ".externalNativeBuild", "node_modules",
    ".idea", ".git", "Release", ".venv", "__pycache__",
}
EXCLUDE_SUFFIX = (".apk", ".aab")


def should_skip_dir(name):
    return name in EXCLUDE_DIRS


def should_skip_file(name):
    return name.endswith(EXCLUDE_SUFFIX)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True)
    args = ap.parse_args()

    prefix = "webhtv-%s-plus-source" % args.version
    out_path = os.path.join(ROOT, "Release", prefix + ".zip")
    if os.path.isfile(out_path):
        os.remove(out_path)

    count = 0
    with zipfile.ZipFile(out_path, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for cur, dirs, files in os.walk(ROOT):
            rel = os.path.relpath(cur, ROOT)
            if rel == ".":
                dirs[:] = [d for d in dirs if not should_skip_dir(d)]
            else:
                parts = rel.replace("\\", "/").split("/")
                if any(should_skip_dir(p) for p in parts):
                    dirs[:] = []
                    continue
                dirs[:] = [d for d in dirs if not should_skip_dir(d)]
            for name in files:
                if should_skip_file(name):
                    continue
                full = os.path.join(cur, name)
                arc = prefix + "/" + os.path.relpath(full, ROOT).replace("\\", "/")
                z.write(full, arc)
                count += 1

    print("备份完成：%s" % out_path)
    print("条目数：%d" % count)
    print("大小：%.2f MB" % (os.path.getsize(out_path) / 1024 / 1024))


if __name__ == "__main__":
    main()
