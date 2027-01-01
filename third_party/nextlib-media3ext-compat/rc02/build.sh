#!/usr/bin/env bash
# RC02 non-AGP build. Review AV3A/HPM rights in README.md before use.
set -euo pipefail
die() { echo "nextlib-rc02: $*" >&2; exit 2; }
[[ $# == 3 && $1 == /* && $2 == /* && $3 == /* ]] ||
  die "usage: bash build.sh ROOT PATCHED_NEXTLIB EMPTY_MAVEN_DIR (absolute paths)"
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)
root=$(cd "$1" && pwd -P)
next=$(cd "$2" && pwd -P)
out=$3
[[ ! -e "$out" || ( -d "$out" && -z "$(find "$out" -mindepth 1 -print -quit)" ) ]] ||
  die "refusing to overwrite $out"
[[ $(uname -sm) == "Linux x86_64" ]] || die "requires Linux x86_64"
export ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[[ $ANDROID_HOME == /* && ! $ANDROID_HOME$root =~ [[:space:]] ]] ||
  die "set ANDROID_HOME; SDK and build paths must not contain whitespace"
export ANDROID_NDK_VERSION=28.2.13676358 ANDROID_CMAKE_VERSION=3.22.1
export NDK="$ANDROID_HOME/ndk/$ANDROID_NDK_VERSION"
sdk_cmake="$ANDROID_HOME/cmake/$ANDROID_CMAKE_VERSION/bin"
llvm="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
[[ -x $llvm/clang && -x $sdk_cmake/cmake && -f $ANDROID_HOME/platforms/android-37.0/android.jar ]] ||
  die "install NDK r28c, CMake $ANDROID_CMAKE_VERSION and Android 37.0 first"
export PATH="$sdk_cmake:${JAVA_HOME:+$JAVA_HOME/bin:}$PATH"
for tool in curl tar patch make pkg-config meson ninja nasm python3 gperf java javac javap jar readelf; do
  command -v "$tool" >/dev/null || die "missing $tool"
done
python3 -c 'import sys; sys.exit(sys.version_info < (3, 11))' || die "requires Python 3.11+"
javac -version 2>&1 | grep -Eq '^javac 21([.]|$)' || die "requires JDK 21"
export LC_ALL=C.UTF-8 PYTHONDONTWRITEBYTECODE=1 MAKEFLAGS=-j1 CMAKE_BUILD_PARALLEL_LEVEL=1
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=1
unset PYTHONOPTIMIZE
mkdir -p "$root/.gradle"
# Native code records absolute paths. Avoid random names and refuse stale or concurrent builds.
stage="$root/.gradle/nextlib-rc02.build"
[[ $(realpath -m "$stage") == "$stage" ]] || die "unsafe build path: $stage"
mkdir -m 700 "$stage" || die "building or stale directory: $stage"
trap 'rm -rf -- "${stage:?}"' EXIT
cd "$stage"
python3 "$here/prepare.py" "$root" "$next"

# Build the two decoders through WebHTV’s existing pinned source adapters.
ff="$stage/work/ffmpeg"
abis=(arm64-v8a armeabi-v7a)
for abi in "${abis[@]}"; do
  bash "$root/scripts/build_avs3_native.sh" --abi "$abi" --ndk "$NDK" --jobs 1 \
    --prefix "$ff/build/external/$abi" --work-dir "$ff/build/uavs3d/$abi"
done

# The pinned libunibreak archive has no configure script. Reproduce its static install.
src="$ff/sources/libunibreak-7.0"
for abi in "${abis[@]}"; do (
  case "$abi" in arm64-v8a) target=aarch64-linux-android;; *) target=armv7a-linux-androideabi;; esac
  prefix="$ff/build/external/$abi"
  build="$ff/build/unibreak/$abi"
  mkdir -p "$build" "$prefix/include" "$prefix/lib/pkgconfig"
  cd "$build"
  for name in unibreakbase unibreakdef linebreak linebreakdata linebreakdef \
      eastasianwidthdef emojidef graphemebreak wordbreak; do
    "$llvm/${target}21-clang" -O3 -fPIC -c "$src/src/$name.c" -o "$name.o"
  done
  "$llvm/llvm-ar" rcs "$prefix/lib/libunibreak.a" ./*.o
  cp "$src/src/"*.h "$prefix/include/"
  sed -e "s|@prefix@|$prefix|;s|@libdir@|$prefix/lib|;s|@exec_prefix@|$prefix|" \
      -e "s|@includedir@|$prefix/include|;s|@VERSION@|7.0|" \
      "$src/libunibreak.pc.in" >"$prefix/lib/pkgconfig/libunibreak.pc"
); done
touch "$ff/build/.unibreak.done"
bash "$ff/setup.sh"

for abi in "${abis[@]}"; do
  d="$stage/native/$abi"
  cmake -S work/media3ext/src/main/cpp -B "$d" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$abi" \
    -DANDROID_PLATFORM=23 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_SHARED_LINKER_FLAGS="-Wl,--exclude-libs,ALL -Wl,--no-undefined"
  cmake --build "$d" -j 1
  mkdir -p "package/jni/$abi"
  for so in "$d/libmedia3ext.so" "$ff/output/lib/$abi/"*.so; do
    "$llvm/llvm-strip" --strip-unneeded "$so" -o "package/jni/$abi/${so##*/}"
  done
done

# Compile against official Media3 APIs; metadata references the patched runtime.
mkdir classes
jars=(cp/{media3-*,kotlin-stdlib-*,checker-*,annotation*,jspecify*,guava*,error_prone*}.jar)
classpath="$ANDROID_HOME/platforms/android-37.0/android.jar:$(IFS=:; echo "${jars[*]}")"
src=work/media3ext/src/main/java
java -Xmx960m -cp 'cp/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -jvm-target 17 -module-name media3ext_release -cp "$classpath" -d classes "$src"
find "$src" -name "*.java" > java-sources
javac -J-Xmx512m --release 17 -proc:none -classpath "classes:$classpath" -d classes @java-sources
jar --create --date=1980-02-01T00:00:00Z --file classes.jar -C classes .
python3 "$here/package.py" "$root/third_party/media-lock.json"
python3 "$here/verify.py" "$root/third_party/media-lock.json"
mkdir -p "$out"
cp -R maven/io "$out/"
