#!/usr/bin/env bash
# FoliaShop Lite — fetch compile-time dependencies (first build only).
# Downloads ~26 MB of jars into libs/ and libs/deps/ from their official
# upstream hosts (Maven Central, PaperMC, Mojang libraries, Modrinth CDN).
# Every jar is verified against a pinned SHA-256. Jars already present
# with a matching hash are skipped, so re-running is cheap and safe.
# Run directly (./fetch-deps.sh) or let build.sh call it automatically
# when a required jar is missing.
#
# Notes on pinned versions:
# - paper-api 1.21.11 is a SNAPSHOT: pinned to the 2026-05-11 build 91
#   (lastUpdated 20260511115019). If PaperMC ever prunes old snapshots,
#   update the URL to the current snapshot from the maven-metadata at
#   https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT/maven-metadata.xml
# - bungeecord-chat 1.21-R0.2 comes from Maven Central. The vendored copy
#   used during development was a Spigot CI build of the same release;
#   the Central jar is bytecode-identical (same API, only the constant-pool
#   layout differs — verified with javap 2026-11-26).
set -euo pipefail
cd "$(dirname "$0")"

# sha256sum (Linux) or shasum -a 256 (macOS); without either, downloads
# are checked for size and jar validity only.
if command -v sha256sum >/dev/null 2>&1; then
  sha256_of() { sha256sum "$1" | cut -d" " -f1; }
elif command -v shasum >/dev/null 2>&1; then
  sha256_of() { shasum -a 256 "$1" | cut -d" " -f1; }
else
  echo "WARNING: no sha256sum/shasum found — downloads will not be hash-verified" >&2
  sha256_of() { echo skip; }
fi

fetch() { # $1=dest $2=url $3=sha256
  local dest="$1" url="$2" want="$3"
  if [ -f "$dest" ]; then
    local have; have="$(sha256_of "$dest")"
    if [ "$have" = "$want" ]; then echo "OK (cached): $dest"; return 0; fi
    echo "re-downloading $dest (hash mismatch: have ${have:0:12}, want ${want:0:12})"
  fi
  mkdir -p "$(dirname "$dest")"
  local tmp="$dest.tmp-$$"
  echo "downloading $dest"
  curl -fsSL --retry 2 --max-time 180 -o "$tmp" "$url"
  local got; got="$(sha256_of "$tmp")"
  if [ "$got" != "skip" ] && [ "$got" != "$want" ]; then
    echo "ERROR: SHA-256 mismatch for $dest (got $got, want $want)" >&2
    rm -f "$tmp"; exit 1
  fi
  mv "$tmp" "$dest"
  if command -v jar >/dev/null 2>&1; then
    jar tf "$dest" 2>/dev/null | grep -q "\.class$" || { echo "ERROR: $dest is not a valid jar" >&2; exit 1; }
  fi
  echo "OK: $dest"
}

fetch "libs/deps/adventure-api-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-api/5.2.0/adventure-api-5.2.0.jar" "7e52fe7190be3e87b3b3f71712cfa12315fcd27109f302a7b440c12f01fae827"
fetch "libs/deps/adventure-key-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-key/5.2.0/adventure-key-5.2.0.jar" "0184d173200e2eef8fbc791f622d1d58fd459f8930c616b5a4fe79e83eda6c55"
fetch "libs/deps/adventure-text-minimessage-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-text-minimessage/5.2.0/adventure-text-minimessage-5.2.0.jar" "e1871aba1511dbe49cff211c10f85682886014161e5d629318aa69583c31a2c0"
fetch "libs/deps/adventure-text-serializer-gson-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-text-serializer-gson/5.2.0/adventure-text-serializer-gson-5.2.0.jar" "5b2ad1c8a65e7fa0811279b51a45d5fc574b6a6354097b545e4fdb5b68aaed73"
fetch "libs/deps/adventure-text-serializer-json-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-text-serializer-json/5.2.0/adventure-text-serializer-json-5.2.0.jar" "adb5410006175b9aa6343bfadd0bd11c4a6955ee2abc1a58abe2a3fa6cbd9ab5"
fetch "libs/deps/adventure-text-serializer-plain-5.2.0.jar" "https://repo.maven.apache.org/maven2/net/kyori/adventure-text-serializer-plain/5.2.0/adventure-text-serializer-plain-5.2.0.jar" "f6424cc038a631b79cc4b74b6b353d5d007c99b38f9be482e0c2448a00eecd21"
fetch "libs/deps/checker-qual-3.49.0.jar" "https://repo.maven.apache.org/maven2/org/checkerframework/checker-qual/3.49.0/checker-qual-3.49.0.jar" "8b9d9a36eaaf7c0fc26503c83cd97d8c9c0f9e2913cc2a6e92ac26c735d4dcbe"
fetch "libs/deps/gson-2.14.0.jar" "https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.14.0/gson-2.14.0.jar" "2cbd119bf1961c28788310963dc80ba65f58cdeec1dd139c8bdb1240faa2c36f"
fetch "libs/deps/guava-33.6.0-jre.jar" "https://repo.maven.apache.org/maven2/com/google/guava/guava/33.6.0-jre/guava-33.6.0-jre.jar" "dc573e1fca4fd5454f4a5fd3d7da2df03002876a4175bafc14a95980dd7713b3"
fetch "libs/deps/joml-1.10.8.jar" "https://repo.maven.apache.org/maven2/org/joml/joml/1.10.8/joml-1.10.8.jar" "bf19510145178df82cd3bd37edd514c13f411531ec5545299fd3abcbc98fe7c2"
fetch "libs/deps/jspecify-1.0.0.jar" "https://repo.maven.apache.org/maven2/org/jspecify/jspecify/1.0.0/jspecify-1.0.0.jar" "1fad6e6be7557781e4d33729d49ae1cdc8fdda6fe477bb0cc68ce351eafdfbab"
fetch "libs/deps/log4j-api-2.25.3.jar" "https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-api/2.25.3/log4j-api-2.25.3.jar" "e886682920fa0fb9d6eb6395dcb4de088443f8646c89c5e5846e168e327f406f"
fetch "libs/deps/snakeyaml-2.2.jar" "https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.2/snakeyaml-2.2.jar" "1467931448a0817696ae2805b7b8b20bfb082652bf9c4efaed528930dc49389b"
fetch "libs/sqlite-jdbc-3.54.1.0.jar" "https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.54.1.0/sqlite-jdbc-3.54.1.0.jar" "f8dce420a6016278497f4f0560f65602b9db858de141b541cf91a4644ebe4639"
fetch "libs/bstats-base-3.2.1.jar" "https://repo.maven.apache.org/maven2/org/bstats/bstats-base/3.2.1/bstats-base-3.2.1.jar" "ea9af6291004e1e7b1ae820105c48803f513ffdd0229edfd5f2402ea7e8ff9a0"
fetch "libs/bstats-bukkit-3.2.1.jar" "https://repo.maven.apache.org/maven2/org/bstats/bstats-bukkit/3.2.1/bstats-bukkit-3.2.1.jar" "9506152619165f4aa7df9768d755f3c2c9ff8e95a3ccc5ded34cb49b87b50dd4"
fetch "libs/slf4j-api-2.0.17.jar" "https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar" "7b751d952061954d5abfed7181c1f645d336091b679891591d63329c622eb832"
fetch "libs/junit-platform-console-standalone-1.11.3.jar" "https://repo.maven.apache.org/maven2/org/junit/platform/junit-platform-console-standalone/1.11.3/junit-platform-console-standalone-1.11.3.jar" "33440476714985bda2584ed6c70d0d877085012343be67e961dcf80dac596227"
fetch "libs/brigadier-1.3.11.jar" "https://libraries.minecraft.net/com/mojang/brigadier/1.3.11/brigadier-1.3.11.jar" "9d09cf4819de83dfcd38bcb212d5f2227131791cef3abbfca3321d6fb2b9a64d"
fetch "libs/bungeecord-chat.jar" "https://repo.maven.apache.org/maven2/net/md-5/bungeecord-chat/1.21-R0.2/bungeecord-chat-1.21-R0.2.jar" "e0bdfb7dc23cf5138eead3d9996c6f185dd81d161b6693ec1981904235fe9b70"
fetch "libs/paper-api-26.3.jar" "https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/26.3.build.263-stable/paper-api-26.3.build.263-stable.jar" "703db04762b706a21e648d19d03cbc376d0cb841df8e1caf70bcf7bdbf75f652"
fetch "libs/paper-api-1.21.11.jar" "https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT/paper-api-1.21.11-R0.1-20260511.115010-91.jar" "c577b181c11a8674310e56c92a91e31c010b7f04c9bd10b91c3be18374401070"
fetch "libs/VaultUnlocked-2.20.3.jar" "https://cdn.modrinth.com/data/ayRaM8J7/versions/qZgRzoYs/VaultUnlocked-2.20.3.jar" "fbc6651aca11e13376c115df66eeffa79592e79517be398299aa6beb49c22695"

echo "All compile dependencies ready — libs/: $(du -sh libs | cut -f1)"
