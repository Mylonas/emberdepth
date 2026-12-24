# Changelog

## [Unreleased]

### Fixed
- A "Remove ads" purchase that was never acknowledged is now acknowledged on the next start, so Play does not refund it.
- Sound stops when the app goes to the background and resumes with it.
- A race between the battle render thread and restarting a battle (rebirth, formation swap).
- Ads now start after the game screen is up, with the ads SDK initialising in the background, to reduce startup stalls.

## [1.0.5] - 2026-11-11

### Added
- "Privacy choices" in the settings panel reopens the consent form, shown only where consent applies.

### Changed
- Build tools and libraries brought up to date (Android Gradle Plugin 9.5, Kotlin 2.4, Compose 2026.09, Room 2.8, Hilt 2.60, Play Billing 9.1, Google Mobile Ads 25.5).

### Fixed
- Ad consent: the app now asks EEA, UK and Swiss players for consent (Google's User Messaging Platform) before any ad is requested, as the privacy policy describes. The ads SDK no longer starts before that check.

## [1.0.3] - 2026-08-04

### Added
- Active skills: each hero has a role/element-specific ability (Shield Wall, Flame Burst, Gale Strike, Shadow Fang, Healing Wave, Radiant Blessing) with cooldown-based tap-to-cast UI
- Tap-to-target: tap any enemy to redirect hero attacks, with a pulsing gold target indicator
- Speed toggle: cycle battle speed between 1x, 2x, and 3x
- Formation drag: long-press and drag heroes in the tray to swap formation slots

### Fixed
- Enemy kill tracking when using player targeting or AoE skills

## [1.0.2] - 2026-08-04

### Fixed
- ConcurrentModificationException crash during battle rendering
- NaN crash from division by zero in damage calculations

## [1.0.1] - 2026-08-03

### Fixed
- Color(Int) usage for ARGB hex values instead of Color(ULong)
- NPE from goFullscreen() called before setContent
- Three compile errors caught by CI

### Added
- Emulator smoke test CI workflow
- Play Store release infrastructure and publish workflow

## [1.0.0] - 2026-08-02

### Added
- Rewarded ads: optional "Watch Ad" for 2x offline earnings, daily bonus, and boss loot
- Remove-ads IAP: one-time purchase gives ad-free experience with all bonuses unlocked
- Boss reward popup every 100 floors with bonus loot offer
- CHANGELOG.md

### Changed
- Version bump to 1.0.0 for Play Store release
- SettingsButton now shows version from BuildConfig
- OfflinePopup and DailyRewardPopup support ad-powered bonus options

## [0.4.0] - 2026-08-01

### Added
- Achievement system with 5 tiered achievements and stat bonuses
- Achievement panel (trophy button) with progress bars
- Stats panel showing lifetime stats (enemies, bosses, floors, rebirths, gear, play time)
- Daily login rewards cycling through 7-day rewards
- Tutorial tooltips for hero leveling, forge, and rebirth
- Reset progress option with double-confirm in settings

### Fixed
- Achievement stat key mismatch (bosses_slain -> bosses_killed)
- heroes_unlocked stat now tracked on hero unlock

## [0.3.0] - 2026-07-31

### Added
- Prestige/Rebirth system: rebirth at floor 50+ for Ember currency
- Ember upgrade shop with tier-gated upgrades
- Ember multipliers for gold, damage, HP, offline efficiency, starting floor, hero slots
- Rebirth visual effects (screen flash, particles, floating text)

## [0.2.0] - 2026-07-30

### Added
- Forge system: craft gear from gold and materials
- Gear inventory with salvage
- Equip/unequip gear on heroes with stat bonuses
- 5 rarity tiers (Common through Legendary)
- Material drops from enemies

## [0.1.0] - 2026-07-29

### Added
- Initial release: auto-battle idle dungeon RPG
- 6 elemental heroes with unique roles (tank, DPS, support, healer)
- Procedural enemy scaling with boss encounters every 10 floors
- Hero leveling with gold economy
- Offline earnings simulation
- SurfaceView canvas renderer with procedural audio
- Compose overlay UI (hero tray, level-up panel, settings)
- Room database persistence
- GitHub Actions CI (unit tests, lint, APK, AAB)
