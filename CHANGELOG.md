# FoliaShop — Changelog

All notable changes to FoliaShop are documented here. Versioning follows [Semantic Versioning](https://semver.org/).

## [1.0.0] — 2026-11-26

Initial release.

### Added (Pro)
- Buy & sell GUI shops — unlimited shops and items via `shops.yml`
- Vault / VaultUnlocked economy support (either bridge; VaultUnlocked recommended on Folia)
- Dynamic pricing — supply/demand price drift with a ±25% swing cap
- Stock limits
- Transactional anti-dupe engine — atomic, idempotent transactions (double-click / race-condition safe)
- 1-click ShopGUI+ config importer (`/shopadmin import [path]`) — reads the old config, never modifies or deletes it, prints a mapped/unmapped report
- MiniMessage localization (`messages.yml`)
- Async SQLite storage — all economy and stock writes off main/region threads
- bStats toggle (`config.yml`)
- Native Folia support — `folia-supported: true`, region-aware scheduling only, zero legacy `BukkitScheduler` calls

### Added (Lite — free, Modrinth & Hangar)
- 2 shops, full buy/sell, Vault / VaultUnlocked economy, same anti-dupe engine, stock limits, MiniMessage, async SQLite, Folia support, ShopGUI+ compatibility checker (`/shopadmin check`)
- No dynamic pricing, no ShopGUI+ importer (the free `/shopadmin check` compatibility report is included)

### Commands & permissions
- `/shop` (`foliashop.use`), `/shop <name>` (`foliashop.shop.<name>`), `/shopadmin reload` and `/shopadmin import [path]` (`foliashop.admin`)

### Tested versions
- Paper 26.3 (Java 25) — compiled + unit-tested — compiled against Paper API 26.3, 27 JUnit tests green
- Paper 1.21.11 (Java 21) — compiled + unit-tested — compiled against Paper API 1.21.11, same suite green
- Folia 26.3 — Folia-safe schedulers only, verified by automated source scan
- VaultUnlocked 2.20.3 + classic Vault (softdepend, either bridge)
- Live-server load test not yet run (no live server available at build time) — please smoke-test on a test server first

### Notes
- Requires Vault (classic) or VaultUnlocked — either bridge works. On Folia, VaultUnlocked is required.
- No external license server. No phone-home. No bundled unlicensed assets.
- Developed with AI assistance (code, documentation, and store graphics) — see the AI Content Disclosure note in the store listings.
