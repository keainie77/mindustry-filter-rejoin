#!/usr/bin/env bash
# Build NetClean (formerly futa-java): javac -> d8 -> universal jar/zip.
#
# Usage:
#   MINDUSTRY_JAR=/path/to/Mindustry-160.7.jar R8_JAR=/path/to/r8.jar ./build.sh
#
# Output:
#   build/filter-rejoin.jar   GitHub release asset. The mod browser only accepts a .jar for
#                        Java mods; it contains mod.hjson + classes.dex + netclean/*.class
#                        + bundles, so the same file works on desktop and Android.
#   build/filter-rejoin.zip   same content with a .zip extension, for manual installation.
#   build/dex/classes.dex / build/merge/  for merging into an existing extracted mod.
#
# AI note: keep BOTH the .class files and classes.dex in the release archive.
# Desktop loads .class via URLClassLoader, Android loads classes.dex via DexClassLoader.
# Removing either breaks one platform.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
MINDUSTRY_JAR="${MINDUSTRY_JAR:-$ROOT/Mindustry.jar}"
R8_JAR="${R8_JAR:-}"

if [ ! -f "$MINDUSTRY_JAR" ]; then
  echo "缺少 Mindustry.jar：$MINDUSTRY_JAR" >&2
  echo "请设置 MINDUSTRY_JAR=/路径/Mindustry.jar（160.7 的官方 release jar）" >&2
  exit 1
fi

if [ -n "$R8_JAR" ]; then
  D8_CMD=(java -cp "$R8_JAR" com.android.tools.r8.D8)
else
  D8_CMD=("${D8:-d8}")
fi

rm -rf "$ROOT/build"
mkdir -p "$ROOT/build/classes" "$ROOT/build/dex" "$ROOT/build/stage" "$ROOT/build/merge"

echo "[1/4] javac"
find "$ROOT/src" -name '*.java' -print > "$ROOT/build/sources.txt"
javac --release 8 -encoding UTF-8 \
  -cp "$MINDUSTRY_JAR" \
  -d "$ROOT/build/classes" \
  @"$ROOT/build/sources.txt"

echo "[2/4] jar -> d8"
(cd "$ROOT/build/classes" && jar cf "$ROOT/build/mod.jar" .)
"${D8_CMD[@]}" --min-api 21 --no-desugaring \
  --output "$ROOT/build/dex" "$ROOT/build/mod.jar"

if [ ! -f "$ROOT/build/dex/classes.dex" ]; then
  echo "d8 没有生成 classes.dex" >&2
  exit 1
fi

echo "[3/4] 打包通用包（桌面 .class + Android classes.dex）"
cp "$ROOT/mod.hjson" "$ROOT/build/stage/mod.hjson"
cp "$ROOT/build/dex/classes.dex" "$ROOT/build/stage/classes.dex"
cp -r "$ROOT/build/classes/." "$ROOT/build/stage/"
if [ -f "$ROOT/icon.png" ]; then cp "$ROOT/icon.png" "$ROOT/build/stage/icon.png"; fi
if [ -d "$ROOT/bundles" ]; then cp -r "$ROOT/bundles" "$ROOT/build/stage/bundles"; fi
(cd "$ROOT/build/stage" && jar cfM "$ROOT/build/filter-rejoin.jar" .)
cp "$ROOT/build/filter-rejoin.jar" "$ROOT/build/filter-rejoin.zip"

echo "[4/4] 生成合并进已有目录 mod 的文件"
cp "$ROOT/build/dex/classes.dex" "$ROOT/build/merge/classes.dex"
cat > "$ROOT/build/merge/README.txt" <<'EOF'
把 classes.dex 复制到已有 mod 目录（例如 .../files/mods/netclean/），
并在该目录的 mod.hjson 里加一行：

    main: "netclean.NetCleanMod"

重新启动游戏即可。原 mod.hjson 里已经有 minGameVersion 的话不用改。
EOF

echo "完成："
echo "  $ROOT/build/filter-rejoin.jar   <- GitHub Release 资产（桌面 + Android 通用）"
echo "  $ROOT/build/filter-rejoin.zip   <- 手动导入用（内容相同）"
echo "  $ROOT/build/dex/classes.dex"
ls -lh "$ROOT/build/filter-rejoin.jar" "$ROOT/build/filter-rejoin.zip" "$ROOT/build/dex/classes.dex"
