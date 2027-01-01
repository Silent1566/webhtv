#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'USAGE'
Usage:
  scripts/build_media_deps.sh [--clean] [--with-nextlib|--nextlib-only] [--use-aliyun-mirrors]

Builds the locked WebHTV Media3 artifacts into third_party/maven so the app can
depend on normal Maven coordinates instead of embedding external source trees.

Options:
  --clean          Replace only the selected versions after validation.
  --with-nextlib   Also build and publish the locked nextlib FFmpeg extension.
                  This rebuilds FFmpeg/libarcdav3a for both Android ARM ABIs.
  --nextlib-only   Build and publish only nextlib-media3ext.
  --use-aliyun-mirrors
                  Add temporary Aliyun Gradle/Google/Maven mirrors to the generated
                  Media3 checkout. Useful when Plugin Portal or Google Maven is
                  unavailable; the mirror changes are never included in the AARs.
USAGE
}

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
LOCK_FILE="$ROOT_DIR/third_party/media-lock.json"
THIRD_PARTY_DIR="$ROOT_DIR/third_party"
SOURCE_DIR="$THIRD_PARTY_DIR/sources"
LOCAL_MAVEN="$THIRD_PARTY_DIR/maven"

CLEAN=0
WITH_NEXTLIB=0
BUILD_MEDIA=1
USE_ALIYUN_MIRRORS=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --clean)
      CLEAN=1
      ;;
    --with-nextlib)
      WITH_NEXTLIB=1
      ;;
    --nextlib-only)
      WITH_NEXTLIB=1
      BUILD_MEDIA=0
      ;;
    --use-aliyun-mirrors)
      USE_ALIYUN_MIRRORS=1
      ;;
    --help|-h)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
  shift
done

json_get() {
  python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))[sys.argv[2]][sys.argv[3]])' "$LOCK_FILE" "$1" "$2"
}

require_value() {
  local name="$1"
  local value="$2"
  if [[ -z "$value" ]]; then
    echo "Missing $name in $LOCK_FILE" >&2
    exit 1
  fi
}

read_local_property() {
  local key="$1"
  local file="$ROOT_DIR/local.properties"
  [[ -f "$file" ]] || return 0
  awk -F= -v key="$key" '$1 == key { print substr($0, length(key) + 2); exit }' "$file"
}

resolve_android_sdk() {
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -z "$sdk" ]]; then
    sdk="$(read_local_property sdk.dir)"
  fi
  if [[ -z "$sdk" || ! -d "$sdk/platforms" ]]; then
    echo "Android SDK not found. Set ANDROID_HOME/ANDROID_SDK_ROOT or sdk.dir in local.properties." >&2
    exit 1
  fi
  printf '%s\n' "$sdk"
}

version_catalog_value() {
  local key="$1"
  awk -F'"' -v key="$key" '$1 ~ "^" key " *= *" { print $2; exit }' "$ROOT_DIR/gradle/libs.versions.toml"
}

prepare_android_env() {
  ANDROID_HOME="$(resolve_android_sdk)"
  export ANDROID_HOME
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
  export ANDROID_USER_HOME="$ROOT_DIR/.gradle/android-user-home"
  unset ANDROID_SDK_HOME
  export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$ROOT_DIR/.gradle/media-deps}"
  mkdir -p "$ANDROID_USER_HOME" "$GRADLE_USER_HOME"
}

publish_media() {
  local media_repo media_branch media_commit media_version
  media_repo="$(json_get fongmi_media repo)"
  media_branch="$(json_get fongmi_media branch)"
  media_commit="$(json_get fongmi_media commit)"
  media_version="$(json_get fongmi_media version)"
  require_value fongmi_media.repo "$media_repo"
  require_value fongmi_media.branch "$media_branch"
  require_value fongmi_media.commit "$media_commit"
  require_value fongmi_media.version "$media_version"

  [[ "$media_version" == "$(version_catalog_value media3)" ]] || { echo "Media3 version mismatch" >&2; return 1; }
  mkdir -p "$SOURCE_DIR"
  local MEDIA_DIR
  MEDIA_DIR="$(mktemp -d "$SOURCE_DIR/media.XXXXXX")"
  git clone --depth 1 --single-branch --branch "$media_branch" "$media_repo" "$MEDIA_DIR"
  [[ "$(git -C "$MEDIA_DIR" rev-parse HEAD)" == "$media_commit" ]] || { echo "Media3 commit mismatch" >&2; return 1; }
  python3 "$ROOT_DIR/scripts/verify_stable_media.py" --apply "$MEDIA_DIR"

  local modules=(
    lib-common
    lib-container
    lib-database
    lib-datasource
    lib-datasource-okhttp
    lib-datasource-rtmp
    lib-decoder
    lib-effect
    lib-exoplayer
    lib-exoplayer-dash
    lib-exoplayer-hls
    lib-exoplayer-rtsp
    lib-exoplayer-smoothstreaming
    lib-extractor
    lib-session
    lib-ui
    lib-ui-danmaku
  )
  local tasks=()
  local module
  for module in "${modules[@]}"; do
    tasks+=(":$module:publishReleasePublicationToMavenRepository")
  done

  local publish_repo
  publish_repo="$(mktemp -d "$ROOT_DIR/.gradle/media-maven-publish.XXXXXX")"
  local args=(--max-workers=1 --no-daemon --no-parallel --console=plain
      -Pkotlin.compiler.execution.strategy=in-process -Pandroid.builder.sdkDownload=false
      "-PmavenRepo=$publish_repo" "-PreleaseVersion=$media_version")
  if [[ "$USE_ALIYUN_MIRRORS" == 1 ]]; then
    cat > "$publish_repo/mirrors.gradle" <<'MIRRORS'
def mirrors = { r ->
    for (name in ["gradle-plugin", "google", "public"]) {
        r.maven { url = uri("https://maven.aliyun.com/repository/" + name) }
    }
}
beforeSettings { s ->
    mirrors(s.pluginManagement.repositories)
    s.pluginManagement.repositories.gradlePluginPortal()
}
beforeProject { p ->
    mirrors(p.buildscript.repositories)
    mirrors(p.repositories)
}
MIRRORS
    args+=(-I "$publish_repo/mirrors.gradle")
  fi
  echo "Publishing Media3 $media_version from $MEDIA_DIR to $publish_repo"
  (cd "$MEDIA_DIR" && CMAKE_BUILD_PARALLEL_LEVEL=1 bash ./gradlew "${args[@]}" "${tasks[@]}")
  python3 "$ROOT_DIR/scripts/verify_stable_media.py" --maven "$publish_repo"
  for module in "${modules[@]}"; do
    clean_version "$LOCAL_MAVEN/androidx/media3/media3-${module#lib-}" "$media_version"
  done
  mkdir -p "$LOCAL_MAVEN/androidx"
  cp -R "$publish_repo/androidx/media3" "$LOCAL_MAVEN/androidx/"
  echo "Installed verified Media3 $media_version into $LOCAL_MAVEN"
}

clean_version() {
  [[ "$CLEAN" == 1 ]] || return 0
  local target="$1/$2"
  [[ "$2" =~ ^[0-9][a-zA-Z0-9._-]+$ && "$(realpath -m "$target")" == "$target" && "$target" == "$LOCAL_MAVEN/"* ]] || return 1
  rm -rf -- "$target"
}

verify_nextlib_aar() {
  local aar="$1"
  local temp_dir
  local abi
  [[ -f "$aar" ]] || {
    echo "Missing nextlib AAR: $aar" >&2
    return 1
  }
  temp_dir="$(mktemp -d "$ROOT_DIR/.gradle/nextlib-aar-verify.XXXXXX")"
  unzip -q "$aar" -d "$temp_dir"
  for abi in arm64-v8a armeabi-v7a; do
    [[ -f "$temp_dir/jni/$abi/libmedia3ext.so" ]] || {
      echo "Missing $abi libmedia3ext.so in $aar" >&2
      return 1
    }
    [[ -f "$temp_dir/jni/$abi/libavcodec.so" ]] || {
      echo "Missing $abi libavcodec.so in $aar" >&2
      return 1
    }
    if ! grep -aFq "libarcdav3a AV3A" "$temp_dir/jni/$abi/libavcodec.so"; then
      echo "Missing $abi libarcdav3a decoder marker in $aar" >&2
      return 1
    fi
    if ! grep -aFq "AV3A Audio Vivid" "$temp_dir/jni/$abi/libavcodec.so"; then
      echo "Missing $abi AV3A Audio Vivid marker in $aar" >&2
      return 1
    fi
    if ! grep -aFq "libuavs3d" "$temp_dir/jni/$abi/libavcodec.so"; then
      echo "Missing $abi AVS3 video decoder in $aar" >&2
      return 1
    fi
    if ! grep -aFq "WebHTV HPM 15.0" "$temp_dir/jni/$abi/libavcodec.so"; then
      echo "Missing $abi AVS3 High 10-bit decoder in $aar" >&2
      return 1
    fi
  done
  [[ -s "$temp_dir/assets/licenses/uavs3d.txt" ]] || {
    echo "Missing uavs3d license in $aar" >&2
    return 1
  }
  [[ -s "$temp_dir/assets/licenses/hpm-avs3.txt" && -s "$temp_dir/assets/licenses/sse2neon.txt" ]] || {
    echo "Missing HPM/sse2neon notices in $aar" >&2
    return 1
  }
  rm -rf "$temp_dir"
}

publish_nextlib() {
  local version repo branch commit source publish_repo aar
  local recipe="$THIRD_PARTY_DIR/nextlib-media3ext-compat/rc02"
  version="$(json_get nextlib version)"
  repo="$(json_get nextlib repo)"
  branch="$(json_get nextlib branch)"
  commit="$(json_get nextlib commit)"
  [[ "$version" == "$(version_catalog_value nextlib)" ]] || { echo "nextlib version mismatch" >&2; return 1; }
  mkdir -p "$SOURCE_DIR" "$ROOT_DIR/.gradle"
  source="$(mktemp -d "$SOURCE_DIR/nextlib.XXXXXX")"
  publish_repo="$(mktemp -d "$ROOT_DIR/.gradle/nextlib-maven-publish.XXXXXX")"
  git clone --depth 1 --single-branch --branch "$branch" "$repo" "$source"
  [[ "$(git -C "$source" rev-parse HEAD)" == "$commit" ]] || { echo "nextlib commit mismatch" >&2; return 1; }
  python3 - "$ROOT_DIR" "$source" <<'PYTHON'
import hashlib, json, subprocess, sys
from pathlib import Path
root, source = map(Path, sys.argv[1:])
lock = json.loads((root / "third_party/media-lock.json").read_text())["nextlib"]
for item in lock["patches"]:
    path = root / item["path"]
    if path.resolve().parent != (root / "third_party/patches").resolve():
        raise SystemExit("Invalid nextlib patch path: " + str(path))
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != item["sha256"]:
        raise SystemExit("Invalid nextlib patch digest: " + str(path))
    subprocess.run(["git", "apply", "--index", "-"], cwd=source, input=data, check=True)
PYTHON
  bash "$recipe/build.sh" "$ROOT_DIR" "$source" "$publish_repo"
  aar="$publish_repo/io/github/anilbeesetti/nextlib-media3ext/$version/nextlib-media3ext-$version.aar"
  verify_nextlib_aar "$aar"
  python3 - "$LOCK_FILE" "$aar" <<'PYTHON'
import hashlib, json, sys
from pathlib import Path
aar = Path(sys.argv[2])
entries = json.loads(Path(sys.argv[1]).read_text())["nextlib"]["avs3_artifact"]
for name, file in {"aar": aar, "sources": aar.with_name(aar.stem + "-sources.jar"),
                   "pom": aar.with_suffix(".pom"), "module": aar.with_suffix(".module")}.items():
    if hashlib.sha256(file.read_bytes()).hexdigest() != entries[name + "_sha256"]:
        raise SystemExit("nextlib publication lock mismatch: " + str(file))
PYTHON
  clean_version "$LOCAL_MAVEN/io/github/anilbeesetti/nextlib-media3ext" "$version"
  mkdir -p "$LOCAL_MAVEN/io/github/anilbeesetti"
  cp -R "$publish_repo/io/github/anilbeesetti/nextlib-media3ext" "$LOCAL_MAVEN/io/github/anilbeesetti/"
  echo "Installed verified nextlib-media3ext $version into $LOCAL_MAVEN"
}

prepare_android_env
mkdir -p "$THIRD_PARTY_DIR"
mkdir -p "$LOCAL_MAVEN"

if [[ "$BUILD_MEDIA" == "1" ]]; then
  publish_media
fi
if [[ "$WITH_NEXTLIB" == "1" ]]; then
  publish_nextlib
fi

echo "Done. Local media dependencies are available under $LOCAL_MAVEN"
