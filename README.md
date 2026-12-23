# EmberDepth

An idle dungeon RPG for Android: a party of elemental heroes fights down through
floors and bosses, with active skills, gear forging, rebirths and offline
earnings. Ads are optional rewarded videos, with a one-time "Remove ads" purchase.
Package `com.mikmy.emberdepth`, min SDK 26, target SDK 36.

## Stack

Kotlin, Jetpack Compose for the UI, a `SurfaceView` renderer for battles, Room,
Hilt, coroutines, Google Mobile Ads with User Messaging Platform consent, and
Play Billing.

## CI builds

There is no Gradle wrapper in the repo; GitHub Actions uses Gradle 9.9.1 and JDK 17.

| Workflow | Runs | Does |
| --- | --- | --- |
| `android.yml` | push to `dev`/`master`, pull request, manual | unit tests, lint, debug and release APK, AAB |
| `emulator.yml` | push to `dev`/`master`, manual | smoke test on an emulator, screenshots and logs |
| `release.yml` | manual | signed release bundle |
| `publish.yml` | manual | upload to a Play testing track |
| `play-status.yml` | manual | Play status check |
| `sync-store-listing.yml` | manual | update the Play store listing |

Signing keys and AdMob ids come from repository secrets; without them, builds use
the debug key and Google's test ad ids.

## Layout

```
app/src/main/java/com/mikmy/emberdepth/
  core/      game model, content, economy and battle engine
  data/      Room database and repositories
  render/    battle view, renderer and effects
  ui/        view model, Compose panels and theme
  audio/     synthesised sound effects
  monetize/  ads and billing
  ai/        provider interface (no-op in this version)
  di/        Hilt modules
app/src/test/   unit tests
store/          store graphics and helper scripts
distribution/, PLAYSTORE.md, PRIVACY.md, CHANGELOG.md
```
