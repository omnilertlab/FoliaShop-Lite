#!/usr/bin/env bash
# FoliaShop Lite build + Adversarial QA Gate (Lite edition only)
# JVM guardrail: capped JVM, sequential steps only, no Gradle daemon.
set -euo pipefail
cd "$(dirname "$0")"

# --- JDK resolution (portable) ---
# Needs JDK 25 (Paper 26.3 target) and JDK 21 (Paper 1.21.11 target).
# Order per version: $JAVA_<N>_HOME, then javac on PATH with a matching major
# version, then the known dev-VM install paths.
find_jdk_bin() { # $1=wanted major $2=env home $3=fallback dir -> prints bin dir
  local want="$1" home="$2" fallback="$3"
  if [ -n "$home" ] && [ -x "$home/bin/javac" ]; then
    if "$home/bin/javac" -version 2>&1 | grep -q "javac $want"; then echo "$home/bin"; return 0; fi
  fi
  if command -v javac >/dev/null 2>&1; then
    if javac -version 2>&1 | grep -q "javac $want"; then
      echo "$(dirname "$(command -v javac)")"; return 0
    fi
  fi
  if [ -x "$fallback/bin/javac" ]; then
    if "$fallback/bin/javac" -version 2>&1 | grep -q "javac $want"; then echo "$fallback/bin"; return 0; fi
  fi
  return 1
}
BIN25="$(find_jdk_bin 25 "${JAVA_25_HOME:-}" /home/hatch/tools/jdk-25.0.5.1+2)" \
  || { echo "ERROR: JDK 25 not found. Set JAVA_25_HOME or put a JDK 25 javac on PATH." >&2; exit 1; }
BIN21="$(find_jdk_bin 21 "${JAVA_21_HOME:-}" /home/hatch/tools/jdk-21)" \
  || { echo "ERROR: JDK 21 not found. Set JAVA_21_HOME or put a JDK 21 javac on PATH." >&2; exit 1; }
JAVA25="$BIN25/java"
JAVAC25="$BIN25/javac"
JAVAC21="$BIN21/javac"
JAR="$BIN25/jar"
echo "Using JDK 25: $BIN25 ($("$JAVAC25" -version 2>&1))"
echo "Using JDK 21: $BIN21 ($("$JAVAC21" -version 2>&1))"
export JAVA_TOOL_OPTIONS="-Xmx1g -XX:MaxMetaspaceSize=256m"

# --- Compile dependencies ---
# The public repo does not vendor jars (libs/ is gitignored): if any required
# jar is missing, fetch-deps.sh downloads the pinned ~26 MB from the official
# upstream hosts (Maven Central, PaperMC, Mojang libraries, Modrinth CDN)
# with SHA-256 verification.
LIB=libs
REQUIRED_JARS=(
  "$LIB/paper-api-26.3.jar" "$LIB/paper-api-1.21.11.jar"
  "$LIB/VaultUnlocked-2.20.3.jar" "$LIB/sqlite-jdbc-3.54.1.0.jar"
  "$LIB/bstats-bukkit-3.2.1.jar" "$LIB/bstats-base-3.2.1.jar"
  "$LIB/slf4j-api-2.0.17.jar" "$LIB/bungeecord-chat.jar"
  "$LIB/brigadier-1.3.11.jar" "$LIB/junit-platform-console-standalone-1.11.3.jar"
  "$LIB/deps/adventure-api-5.2.0.jar" "$LIB/deps/adventure-key-5.2.0.jar"
  "$LIB/deps/adventure-text-minimessage-5.2.0.jar"
  "$LIB/deps/adventure-text-serializer-gson-5.2.0.jar"
  "$LIB/deps/adventure-text-serializer-json-5.2.0.jar"
  "$LIB/deps/adventure-text-serializer-plain-5.2.0.jar"
  "$LIB/deps/checker-qual-3.49.0.jar" "$LIB/deps/gson-2.14.0.jar"
  "$LIB/deps/guava-33.6.0-jre.jar" "$LIB/deps/joml-1.10.8.jar"
  "$LIB/deps/jspecify-1.0.0.jar" "$LIB/deps/log4j-api-2.25.3.jar"
  "$LIB/deps/snakeyaml-2.2.jar"
)
MISSING_DEPS=0
for j in "${REQUIRED_JARS[@]}"; do
  [ -f "$j" ] || { echo "missing: $j"; MISSING_DEPS=1; }
done
if [ "$MISSING_DEPS" -eq 1 ]; then
  echo "== Fetching compile dependencies (first build only, ~26 MB) =="
  ./fetch-deps.sh
fi

ADVENTURE_CP=$(ls libs/deps/*.jar | tr '\n' ':')
CP26="$LIB/paper-api-26.3.jar:$LIB/VaultUnlocked-2.20.3.jar:$LIB/sqlite-jdbc-3.54.1.0.jar:$LIB/bstats-bukkit-3.2.1.jar:$LIB/bstats-base-3.2.1.jar:$LIB/slf4j-api-2.0.17.jar:$LIB/bungeecord-chat.jar:$LIB/brigadier-1.3.11.jar:$ADVENTURE_CP"
CP21="$LIB/paper-api-1.21.11.jar:$LIB/VaultUnlocked-2.20.3.jar:$LIB/sqlite-jdbc-3.54.1.0.jar:$LIB/bstats-bukkit-3.2.1.jar:$LIB/bstats-base-3.2.1.jar:$LIB/slf4j-api-2.0.17.jar:$LIB/bungeecord-chat.jar:$LIB/brigadier-1.3.11.jar:$ADVENTURE_CP"
JUNIT_JAR="$LIB/junit-platform-console-standalone-1.11.3.jar"

echo "== [1/6] Clean =="
rm -rf build dist
mkdir -p build/classes26 build/classes21 build/test-classes dist

echo "== [2/6] Compile main vs Paper 26.3 (Java 25) =="
find src/main/java -name '*.java' > build/sources.txt
"$JAVAC25" --release 25 -cp "$CP26" -d build/classes26 @build/sources.txt
echo "OK: Paper 26.3 compile clean"

echo "== [3/6] Compile main vs Paper 1.21.11 (Java 21) =="
"$JAVAC21" --release 21 -cp "$CP21" -d build/classes21 @build/sources.txt
echo "OK: Paper 1.21.11 compile clean"

echo "== [4/6] Compile + run JUnit 5 tests =="
find src/test/java -name '*.java' > build/test-sources.txt
"$JAVAC25" --release 25 -cp "build/classes26:$CP26:$JUNIT_JAR" -d build/test-classes @build/test-sources.txt
"$JAVA25" -jar "$JUNIT_JAR" \
  --class-path "build/test-classes:build/classes26:$CP26:$JUNIT_JAR" \
  --scan-class-path --disable-banner 2>&1 | tee build/test-output.txt
if grep -qE '\[ +[1-9][0-9]* tests failed' build/test-output.txt; then echo "QA GATE FAILED: tests failed"; exit 1; fi
grep -q "tests found" build/test-output.txt || { echo "QA GATE FAILED: no tests ran"; exit 1; }
echo "OK: JUnit suite green"

echo "== [5/6] Validate plugin.yml =="
python3 - <<'PY'
import yaml, sys
for path in ["src/main/resources/plugin.yml"]:
    d = yaml.safe_load(open(path))
    assert d["name"] and d["main"] and d["version"], "plugin.yml missing keys"
    assert d.get("folia-supported") is True, "folia-supported must be true"
    assert "shop" in d["commands"] and "shopadmin" in d["commands"], "commands missing"
    print("OK: plugin.yml valid:", d["name"], d["version"])
PY

echo "== [6/6] Package 2 lightweight Lite jars (Paper 26.3 / 1.21.11) =="
# Lightweight by design: sqlite-jdbc + bStats load at runtime via Paper's native
# library loader (plugin.yml `libraries:`) — NOT shaded into the jar, so
# there are zero classpath collisions and the jar stays under 500 KB.

package_jar() { # $1=classes dir $2=edition $3=name $4=outfile $5=api-label
  local stage="build/stage-$3-$5"
  rm -rf "$stage" && mkdir -p "$stage"
  cp -r "$1"/. "$stage"/
  cp src/main/resources/config.yml src/main/resources/shops.yml src/main/resources/messages.yml "$stage"/
  if [ "$2" = "lite" ]; then
    # NOTE: plugin.yml in this repo is already the Lite variant; copy as-is.
    # (Do NOT sed 'description:' here — it would also rewrite the command
    # and permission descriptions below it.)
    cp src/main/resources/plugin.yml "$stage/plugin.yml"
    echo "lite" > "$stage/edition.txt"
  else
    cp src/main/resources/plugin.yml "$stage/plugin.yml"
    echo "pro" > "$stage/edition.txt"
  fi
  (cd "$stage" && "$JAR" --create --file "../../dist/$4" .)
  echo "built dist/$4 ($(du -h "dist/$4" | cut -f1))"
}

package_jar build/classes26 lite FoliaShopLite FoliaShopLite-1.0.0.jar 26
package_jar build/classes21 lite FoliaShopLite FoliaShopLite-1.0.0-1.21.11.jar 121

echo "== QA GATE: jar contents + size =="
"$JAR" tf dist/FoliaShopLite-1.0.0.jar | grep -E "FoliaShopPlugin.class|plugin.yml|edition.txt" | head -6
if "$JAR" tf dist/FoliaShopLite-1.0.0.jar | grep -q "org/sqlite/"; then
  echo "QA GATE FAILED: sqlite classes shaded into jar — must load via library loader"
  exit 1
fi
for jar in dist/*.jar; do
  size=$(stat -c%s "$jar")
  if [ "$size" -gt 512000 ]; then
    echo "QA GATE FAILED: $jar is ${size} bytes (limit 512000)"
    exit 1
  fi
  echo "OK: $jar = ${size} bytes"
done
python3 - <<'PY'
import yaml
d = yaml.safe_load(open("src/main/resources/plugin.yml"))
libs = d.get("libraries", [])
assert "org.xerial:sqlite-jdbc:3.54.1.0" in libs, "sqlite-jdbc missing from libraries"
assert any("bstats-bukkit" in lib for lib in libs), "bstats-bukkit missing from libraries"
assert d.get("depend") == ["Vault"], "depend must be exactly [Vault] (satisfied by classic Vault or VaultUnlocked, which both name themselves 'Vault')"
assert "softdepend" not in d, "softdepend must not be present — Paper only exposes a soft dependency's classes to a hard depend"
print("OK: plugin.yml libraries + depend [Vault] verified")
PY

echo "== ALL GREEN =="
ls -lh dist/
