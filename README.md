# CouchOn for Android

(옛 이름: PlayNow · formerly PlayNow)

**CouchOn** is a game-first Android **home launcher** with PC game streaming built in.
Made by NAMU.LABS. Free software under **GPL-3.0**.

It is a fork of [Artemis](https://github.com/ClassicOldSong/moonlight-android) (itself a fork of
[Moonlight Android](https://github.com/moonlight-stream/moonlight-android)). The streaming core
is theirs; the launcher, home layouts, quick menu, settings screens and CouchOn integration are new.
The original Artemis README is kept as [README.artemis.md](README.artemis.md).

## Editions

Since 0.10.0 CouchOn is built as four apps from this one codebase (product flavor dimension `edition`,
flags in `BuildConfig.EDITION_HOME` / `EDITION_DUAL` / `EDITION_STREAM`, see `app/src/main/java/com/namulabs/playnow/Edition.java`).
Each has its own package, so they install side by side:

| Edition | Package | Game library | Home launcher | Second screen / TV | Release asset |
|---|---|---|---|---|---|
| **CouchOn Stream** | `com.namulabs.playnow.stream` | – | – | stream on a TV only | `CouchOn-Stream-<ver>-<abi>.apk` |
| **CouchOn Compact** | `com.namulabs.playnow.compact` | ✓ | – | – | `CouchOn-Compact-<ver>-<abi>.apk` |
| **CouchOn AllTimes** | `com.namulabs.playnow.alltimes` | ✓ | ✓ | – | `CouchOn-AllTimes-<ver>-<abi>.apk` |
| **CouchOn Duo** | `com.namulabs.playnow` | ✓ | ✓ | ✓ | `CouchOn-Duo-<ver>-<abi>.apk` |

- **Stream** is only the streaming player, used like Moonlight or Parsec: the PCs as cards (Connect starts the desktop
  right away), each PC's apps and games, pairing, Wake-on-LAN, P2P connection codes, speed test and stream settings.
  It has its own screens in `app/src/stream`; the library, launcher, quick menu and their permissions are not in the app.
- **Compact** is a normal app: game library, PC streaming (incl. the P2P tunnel), controller UI and settings.
- **AllTimes** adds the home launcher: HOME category, Home-button quick menu, lock screen, open on boot,
  Play ↔ Droid mode and the quick-menu accessibility service.
- **Duo** is everything (CouchOn up to 0.8.0): AllTimes plus the second screen, TV and external display.
  It keeps the original package, so older installs update to Duo.

The launcher pieces of the manifest live in `app/src/alltimes` and `app/src/duo`, the display pieces in `app/src/duo`, and `app/src/stream` takes the launcher out;
settings, setup steps and menu items for missing features are hidden and their code paths are compiled out.
The in-app updater only takes its own edition's asset. Releases also attach the Duo APK under the pre-0.9.0 name
`CouchOn-<ver>-<abi>.apk`, because updaters up to 0.8.0 take the first asset ending in `-<abi>.apk` — upload those first.
versionCode: Compact / AllTimes / Duo / Stream = 31 / 32 / 33 / 34 for 0.10.0; add 4 to each per release.

> Status: **preview (0.10.0)**. Built and smoke-tested on the Android emulator only.

## What it does

- **Home launcher** (set it as your Home app) with one library for everything:
  installed games, apps, **PC games over streaming**, **emulators and ROMs**, recents and your own collections.
- **Home layouts**, each an original design (no console assets, logos, fonts or sounds):
  CouchOn · Cross Bar (PSP-like) · Big Row (PS4-like) · Bubbles (Vita-like) · Hub (XB1-like) ·
  Shelf (Switch-like) · Channels (Wii-like) · Claude edition (calm "paper" layout).
- **Controller first**: D-pad / stick everywhere, A open, B back, X favourite, Y details, LB/RB switch section,
  Start quick menu, Select settings.
- **Home button**: from a game, the first Home press opens a **quick menu** (side panel or centred card)
  with Resume, volume, brightness, Wi-Fi, Bluetooth and notifications; the second press goes home.
- **Streaming** to [StreamOn](https://github.com/kgy9948/StreamOn), Apollo or Sunshine:
  pair with a PIN, Wake-on-LAN, start apps, quit, virtual display. PCs running **StreamOn** are marked
  "CouchOn" and get a one-tap **Play on PC**; with auto-connect on, CouchOn offers to start it when the PC appears
  (the host then opens the CouchOn launcher on the PC and matches its resolution).
- **Second screens**: a dual-screen handheld or foldable gets a touch companion screen;
  an external display (HDMI / USB-C / cast) gets the whole home in TV size, driven by your controller,
  while the phone becomes a pad.
- **Settings tab** with toggles and shortcuts straight into Android Settings; own streaming settings with
  presets (advanced Artemis settings still available).
- Dark / light / follow system, Korean / English.

## Build

Requirements: JDK 17+, Android SDK (compileSdk 36), NDK 27.3.

```
git clone --recursive https://github.com/kgy9948/CouchOnAndroid
cd CouchOnAndroid
gradlew assembleNonRoot_gameDuoDebug        (or …CompactDebug / …AlltimesDebug / …StreamDebug, or assembleRelease for all)
```

The APKs land in `app/build/outputs/apk/nonRoot_game<Edition>/debug/`, one per CPU type.

## License and credits

GPL-3.0 (see [LICENSE.txt](LICENSE.txt)). Streaming core © the Moonlight Game Streaming Project and
Artemis contributors (ClassicOldSong). CouchOn additions © NAMU.LABS, under the same license.

Contact: kgy9948@naver.com · X [@daenamu_Labs](https://x.com/daenamu_Labs)

---

## 한국어 요약

**CouchOn**은 게임 중심 안드로이드 **홈 런처**이자 PC 게임 스트리밍 앱입니다 (GPL-3.0, Artemis/Moonlight 포크).
설치한 게임·앱, **PC 게임(스트리밍)**, **에뮬레이터·롬**, 최근 항목, 컬렉션을 한곳에서 컨트롤러로 다룹니다.
홈 화면 레이아웃 8종(모두 독자 디자인), 홈 버튼 퀵메뉴(첫 번째: 퀵메뉴 / 두 번째: 홈),
듀얼 화면·외부 디스플레이(TV) 지원, StreamOn PC 자동 연결, 다크/라이트/자동, 한국어/영어를 지원합니다.
네 가지 판으로 나뉩니다 (같이 설치 가능):
**CouchOn Stream** (`com.namulabs.playnow.stream`, 스트리밍만 — Moonlight · Parsec처럼 PC를 골라 바로 연결, 라이브러리 · 런처 없음),
**CouchOn Compact** (`com.namulabs.playnow.compact`, 보통 앱 — 런처 · 두 번째 화면 없음),
**CouchOn AllTimes** (`com.namulabs.playnow.alltimes`, 홈 런처 기능 포함 · 두 번째 화면 없음),
**CouchOn Duo** (`com.namulabs.playnow`, 전부 — 두 번째 화면 · TV 연결 포함, 0.8.0 이하에서 그대로 업데이트됨).
현재 미리보기(0.10.0)이며 에뮬레이터에서만 확인했습니다.
