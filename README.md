# FoliaShop Lite

![Paper 26.3](https://img.shields.io/badge/Paper-26.3-0288d1)
![Folia](https://img.shields.io/badge/Folia-supported-7c5cff)
![Java 21 / 25](https://img.shields.io/badge/Java-21%20%7C%2025-f89820)
![License: MIT](https://img.shields.io/badge/License-MIT-green)

**A genuinely useful GUI shop plugin — free, not a demo.** The ShopGUI+ replacement that actually runs on Paper 26.x and Folia.

ShopGUIPlus 1.113.0 crashes on enable on Paper 26.2, and the original Vault is dead on Folia. FoliaShop Lite gives your survival server working buy/sell GUI shops on modern Paper and Folia, today, for free.

## What Lite is

- **2 shops** with unlimited items each, configured in plain YAML (`shops.yml`)
- **Buy & sell GUI** — left-click buy 1, shift-click buy 64, right-click sell, shift-right sell 64
- **Vault / VaultUnlocked economy** — works with either bridge; VaultUnlocked recommended on Folia
- **Same transactional anti-dupe engine as Pro** — every buy/sell runs on a single-threaded executor with a unique idempotency key, so double-clicks and lag can't duplicate items or money; stock updates and transaction records are atomic in SQLite
- **Stock limits** — shops can run out; selling to a shop restocks it
- **MiniMessage localization** — every message in `messages.yml`
- **Async SQLite** — no shop work on the main/region threads; database loads at runtime via Paper's native library loader, so the jar is ~44 KB with zero shaded dependencies
- **Native Folia support** — `folia-supported: true`, region-aware scheduling only, zero legacy `BukkitScheduler` calls (verified by an automated source scan in the test suite)
- **ShopGUI+ compatibility checker** — `/shopadmin check [path]` dry-runs your old ShopGUI+ config and reports exactly what would import, free, before you buy anything
- **bStats toggle** (off by default)

## What Lite is NOT

| Feature | Lite (this repo) | Pro ($14.99) |
|---|---|---|
| Shops | 2 | Unlimited |
| Dynamic pricing (supply/demand drift, ±25% swing) | ❌ | ✅ |
| 1-click ShopGUI+ importer (`/shopadmin import`) | ❌ | ✅ |
| ShopGUI+ compatibility checker (`/shopadmin check`) | ✅ | ✅ |
| Anti-dupe engine, stock limits, MiniMessage, async SQLite, Folia support | ✅ | ✅ |

If Lite is earning its keep on your server, Pro is the upgrade path — same config format, same commands, nothing to relearn.

## Quick-start — 2 minutes

1. Download **VaultUnlocked** (recommended) or classic **Vault**, and drop it in `plugins/` — plus your economy plugin.
2. Drop `FoliaShopLite-1.0.0.jar` (or the `-1.21.11` build) in `plugins/` and restart.
3. Edit `plugins/FoliaShopLite/shops.yml` — two example shops are ready to go.
4. Players run `/shop`. Done.

> **Requires:** Paper 26.3 (Java 25) or Paper 1.21.11 (Java 21), or Folia 26.3. Not supported: Spigot without the Paper API, CraftBukkit. On Folia, VaultUnlocked is required (classic Vault does not run on Folia).

## Commands & permissions

| Command | Description | Permission |
|---|---|---|
| `/shop` | Open the first shop | `foliashop.use` (default: true) |
| `/shop <name>` | Open a named shop | `foliashop.shop.<name>` |
| `/shopadmin reload` | Reload config, shops and messages without a restart | `foliashop.admin` (default: op) |
| `/shopadmin check [path]` | Dry-run ShopGUI+ compatibility report | `foliashop.admin` (default: op) |
| `/shopadmin import [path]` | Import shops from a ShopGUI+ config (Pro only) | `foliashop.admin` (default: op) |

## Migrating from ShopGUI+?

Run `/shopadmin check` in console (or in-game as an admin) with your old ShopGUI+ folder in place. It reads `plugins/ShopGUIPlus/config.yml` + `shops/*.yml` (or a single `shops.yml`) and prints how many shops and items would import cleanly — and exactly which entries would be skipped and why. Your old config is never modified. In Pro, `/shopadmin import [path]` performs the actual migration in one command.

## Building from source

```sh
./build.sh   # compiles vs Paper 26.3 (Java 25) and 1.21.11 (Java 21),
             # runs the 27-test JUnit suite, packages the two Lite jars in dist/
```

Requires JDK 25 and JDK 21 (Temurin or any distribution). `build.sh` finds them via `JAVA_25_HOME` / `JAVA_21_HOME`, or `javac` on your `PATH` with a matching major version. On first run it downloads the ~26 MB of pinned compile-time dependencies into `libs/` via `fetch-deps.sh` (Maven Central, PaperMC, Mojang libraries, Modrinth CDN — every jar verified against a pinned SHA-256; run `./fetch-deps.sh` directly if you prefer). At runtime, sqlite-jdbc and bStats are loaded by Paper's library loader, not shaded into the jar.

## Testing status (honest)

- Compiled clean against Paper API 26.3 (Java 25) and Paper API 1.21.11 (Java 21)
- **27 JUnit 5 tests green**, including a 20-way concurrent-buy dupe simulation (exactly 5 sold against stock of 5) and a 10× same-transaction-ID replay (charged once)
- Scheduler compliance is enforced by a test that scans the source for forbidden legacy scheduler calls
- **Live smoke-tested 2026-11-26 on Paper 26.3 build 263 and Folia 26.3 build 28** — 0 ERROR lines across 4 runs (Pro + Lite, with VaultUnlocked + economy, without Vault, and on Folia). Plugin enable ~1s, jar 45,032 B, server RSS 822–896 MB on a `-Xmx1536m` heap. `/shopadmin check` verified live against a real ShopGUI+ config (2 shops, 3 items import cleanly, 2 skipped with reasons); `/shopadmin import` correctly refused in Lite as a Pro feature.

## Upgrade to FoliaShop Pro — $14.99

**[Buy FoliaShop Pro ($14.99)](https://buy.polar.sh/polar_cl_IKNWNH8uyzQWC1gkJqlFKX6W0hdlRssLepmtq3gQqKs)** — instant download, no waiting on marketplace review. Also on the storefront: [games.omnilert.tech](https://games.omnilert.tech/).

- **BuiltByBit:** https://builtbybit.com/resources/foliashop *(URL goes live with the paid listing)*
- **Voxel Shop:** https://voxel.shop/foliashop *(URL goes live with the paid listing)*

Unlimited shops, dynamic pricing, and the 1-click ShopGUI+ importer.

## AI disclosure

This resource was developed with AI assistance (code, documentation, and store graphics). All code and graphics are original to this studio; no unlicensed assets or copyrighted code are bundled.

## License

MIT — see [LICENSE](LICENSE).
