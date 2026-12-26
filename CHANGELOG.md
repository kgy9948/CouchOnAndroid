# CouchOn for Android — 변경 내역 / Changelog

이전 버전(0.7.1 까지)의 변경 내역은 [GitHub Releases](https://github.com/kgy9948/PlayNowAndroid/releases) 에 있습니다.
Earlier versions (up to 0.7.1) are described in [GitHub Releases](https://github.com/kgy9948/PlayNowAndroid/releases).

## 0.11.1

### 안내
- 앱을 켜면 Google 의 'Android 개발자 확인' 제도를 알려 주는 안내가 나옵니다. 이번만 닫기 · 다음 업데이트까지 닫기 · 평생 보지 않기 중에서 고르고, 설정에서 다시 볼 수 있습니다. 홈 버튼으로 돌아올 때나 게임 · 스트리밍 중에는 나오지 않습니다

### Notice
- A notice about Google's Android developer verification appears when the app opens. Close it once, until the next update or for good; Settings can bring it back. It never appears for the Home button, in games or while streaming

## 0.11.0

### 새 이름: CouchOn
- **PlayNow 의 새 이름은 CouchOn 입니다.** 설정과 기록은 그대로 이어집니다. 네 가지 판(Compact · AllTimes · Duo · Stream), 페어링한 PC, 라이브러리, 홈 화면 설정도 그대로이고, 옛 이름의 PC 앱과도 계속 연결됩니다.
- PC 앱 PlayNow 는 CouchOn, 스트리밍 서버 PlayNow Host 는 **StreamOn** 으로 이름이 바뀌었습니다.
- **새 아이콘 · 시작 화면 · 색**: 판마다 새 아이콘을 만들고, 기본 테마의 강조 색을 맞췄습니다. 다른 테마는 그대로입니다.
- **업데이트한 뒤 다시 켜기**: 업데이트가 끝나면 앱을 다시 엽니다. 휴대폰이 막으면 알림으로 알려 줍니다. 설정에서 끌 수 있습니다.

### New name: CouchOn
- **PlayNow is now called CouchOn.** Settings and history carry over in all four editions (Compact, AllTimes, Duo, Stream), with paired PCs, your library and home screen setup. It still connects to PCs with the old name.
- On the PC, PlayNow is now CouchOn and the streaming server PlayNow Host is now **StreamOn**.
- **New icons, start animation and colour**: each edition has a new icon, and the default theme's highlights match it. The other themes are unchanged.
- **Reopen after updating**: the app opens again when an update is finished, or shows a notification if the phone blocks that. You can turn it off in settings.

## 0.10.0

### 새 앱: PlayNow Stream
스트리밍만 하는 네 번째 판입니다. 게임 라이브러리나 런처 없이 Moonlight · Artemis · Parsec처럼 PC를 골라 바로 연결합니다. 패키지가 `com.namulabs.playnow.stream`이라 다른 판과 함께 설치할 수 있습니다.

- **내 PC**: PC가 카드로 보입니다. 켜짐 · 꺼짐, 페어링 여부, 같은 네트워크인지 외부 연결인지, PlayNow Host인지 바로 알 수 있습니다.
- **연결** 한 번이면 PC의 데스크톱이 열립니다. 실행 중인 게임이 있으면 이어하거나 끝낼 수 있고, '앱 · 게임'에서 원하는 것을 골라 시작할 수도 있습니다.
- 같은 네트워크의 PC는 저절로 찾습니다. 주소로 추가하거나, 외부에서 **연결 코드 · QR 코드**만으로 PC를 추가하고 페어링할 수도 있습니다.
- PC 깨우기, 연결 속도 시험, 스트리밍 소리, PC 호스트 설정, 가상 디스플레이, 외부 디스플레이(TV)로 스트리밍을 지원합니다.
- 터치, 컨트롤러, 키보드로 모두 쓸 수 있고 세로 · 가로 · 태블릿 화면에 맞춰집니다. 다크 · 라이트 · 자동, 한국어 · 영어를 지원합니다.
- 처음 켜면 세 단계(언어와 테마, PC 추가, 화질)만 고르면 됩니다. 전용 시작 애니메이션이 있고 설정에서 끌 수 있습니다.
- 설치한 앱 목록, 다른 앱 위에 표시, 시스템 설정 변경 같은 런처용 권한은 요청하지 않습니다.

### 모든 판
- 외부에서 연결할 때 신호 서버 두 곳에 동시에 물어보도록 바꿔서, 한 곳에 문제가 있어도 연결 코드로 PC를 찾습니다.

### 업데이트
- 앱 안의 업데이트는 지금처럼 자기 판의 APK만 받습니다 (`PlayNow-Stream-…`). Compact · AllTimes · Duo는 그대로 업데이트됩니다.

---

### New app: PlayNow Stream
A fourth edition that only streams. No game library and no launcher: pick a PC and connect, like Moonlight, Artemis or Parsec. Its package is `com.namulabs.playnow.stream`, so it installs next to the other editions.

- **My PCs**: every PC is a card that shows whether it is on, paired, on the same network or reached from outside, and whether it runs PlayNow Host.
- **Connect** opens the PC's desktop in one tap. A running game can be resumed or ended, and "Apps · games" starts anything else.
- PCs on the same network appear by themselves. You can also add one by address, or from outside with just its **connection code or QR code**, pairing included.
- Wake a PC, test the connection speed, choose where the sound plays, change host settings, use a virtual display, or stream on an external display (TV).
- Works with touch, a controller or a keyboard, in portrait, landscape and on tablets. Dark, light or automatic; Korean and English.
- The first start asks three things: language and theme, your PC, and the picture quality. It has its own start-up animation, which can be turned off.
- It does not ask for the launcher's permissions, such as seeing installed apps, drawing over other apps or changing system settings.

### All editions
- Connecting from outside now asks both signalling servers at once, so a connection code still finds the PC when one of them has a problem.

### Updating
- The in-app updater still only takes its own edition's APK (`PlayNow-Stream-…`). Compact, AllTimes and Duo update as before.

## 0.9.0

### 새 소식: PlayNow 가 세 가지 판으로 나뉩니다
같은 코드에서 만든 세 앱이고, 패키지가 달라서 **함께 설치할 수 있습니다**. 필요한 만큼만 고르세요.

| 판 | 패키지 | 들어 있는 것 |
|---|---|---|
| **PlayNow Compact** | `com.namulabs.playnow.compact` | 보통 앱: 게임 라이브러리 · PC 스트리밍 (P2P 포함) · 컨트롤러 화면 · 설정. 홈 앱(런처)이 아니고 두 번째 화면 / TV 도 없음 |
| **PlayNow AllTimes** | `com.namulabs.playnow.alltimes` | Compact + **홈 런처**: 홈 앱으로 쓰기 · 홈 버튼 빠른 메뉴 · 잠금 화면 · 켤 때 열기 · Play ↔ Droid 모드 · 다른 앱에서 빠른 메뉴(접근성). 두 번째 화면 / TV 없음 |
| **PlayNow Duo** | `com.namulabs.playnow` | 전부: AllTimes + **두 번째 화면 · TV · 외부 디스플레이** (지금까지의 PlayNow 그대로) |

- 각 판은 아이콘이 다르고 (Compact: 패드 · AllTimes: 지붕 아래 패드 · Duo: TV 와 패드) 이름이 'PlayNow Compact / AllTimes / Duo' 로 보입니다.
- 없는 기능은 설정 · 처음 설정(마법사) · 빠른 메뉴 · 홈 타일에서 모두 숨겼고 코드도 돌지 않습니다.
  - Compact 에는 '홈 앱으로 설정' · 홈 버튼 · 잠금 화면 · 켤 때 열기 · Droid 모드 · 다른 앱에서 빠른 메뉴 · 'PlayNow 종료 (일반 홈으로)' 가 없고, 'Launcher settings' 는 '홈 화면 설정' 이 됩니다.
  - Compact · AllTimes 에는 설정 › 두 번째 화면 · TV, 처음 설정의 '두 번째 화면 · TV' 단계, 앱을 다른 화면에서 열기, 스트리밍 고급 설정의 '외부 디스플레이에서 스트리밍' 이 없습니다.
- 설정 › 업데이트 › 버전에 어떤 판인지 같이 보입니다.

### 업데이트
- **지금 PlayNow (0.8.0 이하) 를 쓰고 있다면 그대로 PlayNow Duo 로 업데이트됩니다** — 같은 패키지라 설정 · 짝지은 PC 가 그대로 남습니다.
- 앱 안의 업데이트는 **자기 판의 APK 만** 받습니다 (`PlayNow-Compact-…` / `PlayNow-AllTimes-…` / `PlayNow-Duo-…`). 다른 판으로 바꾸려면 그 판을 새로 설치하세요 (설정은 옮겨지지 않습니다).
- 릴리스에는 0.8.0 이하의 업데이트 기능을 위해 Duo APK 를 옛 이름 (`PlayNow-0.9.0-<CPU>.apk`) 으로도 함께 올립니다.

---

### New: PlayNow now comes in three editions
Three apps from one codebase, each with its own package, so they **can be installed side by side**. Pick what you need.

| Edition | Package | What's in it |
|---|---|---|
| **PlayNow Compact** | `com.namulabs.playnow.compact` | A normal app: game library, PC streaming (incl. P2P), controller UI and settings. Not a home app (launcher), no second screen / TV |
| **PlayNow AllTimes** | `com.namulabs.playnow.alltimes` | Compact + the **home launcher**: use as the Home app, Home-button quick menu, lock screen, open on boot, Play ↔ Droid mode, quick menu from other apps (accessibility). No second screen / TV |
| **PlayNow Duo** | `com.namulabs.playnow` | Everything: AllTimes + **second screen, TV and external display** (PlayNow as it was) |

- Each edition has its own icon (Compact: a pad · AllTimes: a pad under a roof · Duo: a TV over a pad) and shows as "PlayNow Compact / AllTimes / Duo".
- Features an edition lacks are hidden everywhere — settings, the first-run setup, the quick menu, home tiles — and their code never runs.
  - Compact has no "Make PlayNow the home app", Home button, lock screen, open on boot, Droid mode, quick menu from other apps or "Exit PlayNow (normal home)"; "Launcher settings" becomes "Home screen settings".
  - Compact and AllTimes have no Settings › Second screen · TV, no "Second screen · TV" setup step, no "open on the other screen", and no "stream on the external display" in the advanced streaming settings.
- Settings › Updates › Version also shows the edition.

### Updating
- **If you use PlayNow 0.8.0 or older, it updates to PlayNow Duo** — same package, so settings and paired PCs stay.
- The in-app updater only takes **its own edition's APK** (`PlayNow-Compact-…` / `PlayNow-AllTimes-…` / `PlayNow-Duo-…`). To change edition, install the other one (settings are not carried over).
- For the updater in 0.8.0 and older, each release also carries the Duo APK under the old name (`PlayNow-0.9.0-<abi>.apk`).

## 0.8.0

### 새 기능
- **밖에서 연결 (자체 VPN · P2P)**: 집 밖에서도 PlayNow Host 가 있는 PC 로 스트리밍합니다. PC 의 평소 주소가 답하지 않으면 이 순서로 자동 시도합니다: **PC 의 Tailscale 주소 → UPnP 가 켜져 있으면 공유기 바깥 주소 → 자체 P2P 터널**.
  - P2P 터널: 포트 열기 · 계정 · 중계 서버 없이 양쪽 공유기에 구멍을 뚫어 (STUN · 같은 망 · IPv6 후보) 직접 연결하고, 짝짓기 · 정보 (HTTPS · HTTP) · RTSP 는 다시 보내기가 있는 믿을 수 있는 흐름으로, 영상 · 소리 · 조작 (UDP) 은 다시 보내지 않고 그대로 (지연 최소) AES-256-GCM 으로 암호화해 나릅니다. Moonlight 는 폰 안의 터널 주소(127.80.0.x)에 그대로 연결합니다 — 스트리밍 코드는 그대로.
  - 연결 신호는 공개 MQTT 서버(broker.emqx.io, 안 되면 broker.hivemq.com)로 주고받지만 연결 코드에서 만든 키로 봉해서 서버는 내용을 볼 수 없습니다.
  - **내 PC 찾기**: PC 의 PlayNow 가 이름 · Tailscale 주소 · (UPnP 가 켜져 있으면) 바깥 주소 · NAT 종류를 봉해서 남겨 둡니다. CGNAT · 이중 NAT 로 UPnP 직접 연결이 불가능하면 그렇게 알려 줍니다.
- **설정**: PC 길게 누르기 › '밖에서 연결 (P2P)…' 또는 스트리밍 설정 › 밖에서 연결. PC 마다 연결 코드 입력 · 켜기/끄기 (켤 때 경고) · 내 PC 찾기 · 지금 경로 · **터널 시험 · 속도 측정**.
  - PC 화면의 QR 코드를 폰 카메라로 찍으면 PlayNow 가 열려 코드를 해당 PC 에 연결합니다 (playnow://p2p).
- **경로 표시**: PC 목록에 '연결 가능 · P2P 터널 / Tailscale / 인터넷 (UPnP)' 처럼 집 밖 경로를 보여 주고, 스트리밍을 시작할 때 어떤 경로로 연결됐는지 알려 줍니다. 터널로 연결하면 인터넷용 설정 (작은 패킷) 으로 스트리밍합니다.

### 알아 둘 것
- PC 쪽 PlayNow 1.13.0 이상에서 '밖에서 연결 (P2P)' 을 켜야 합니다 (기본 꺼짐). PC 는 먼저 같은 Wi-Fi 에서 짝지어 두세요 — 터널 너머에서도 PIN 짝짓기 · 기기 권한은 그대로입니다.
- 중계(TURN) 서버가 없어 **양쪽 모두 대칭 NAT** (일부 LTE · 회사 · 학교망) 이면 연결되지 않습니다. 그럴 땐 Tailscale 이나 RemoteNow 를 쓰세요.
- 연결 코드를 가진 사람은 누구나 Host 에 접속을 시도할 수 있습니다. 코드는 나만 갖고, 샜다면 PC 에서 새 코드를 만드세요.

---

### New
- **Connect from outside (built-in VPN · P2P)**: stream from your PlayNow Host PC away from home. When the PC's usual address does not answer, PlayNow tries in order: **the PC's Tailscale address → the router's outside address when UPnP is on → its own P2P tunnel**.
  - P2P tunnel: no port forwarding, account or relay server — it punches through both routers (STUN, same-network and IPv6 candidates) and carries pairing, info (HTTPS/HTTP) and RTSP as reliable streams with resends, and video, sound and controls (UDP) as they are, never resent (lowest latency), all encrypted with AES-256-GCM. Moonlight simply connects to the tunnel address on the phone (127.80.0.x); the streaming code is unchanged.
  - Signalling goes through a public MQTT server (broker.emqx.io, falling back to broker.hivemq.com), sealed with a key from the connection code, so the server cannot read it.
  - **Find my PC**: PlayNow on the PC leaves a sealed note with its name, Tailscale address, outside address (when UPnP is on) and NAT type, and says so when CGNAT / double NAT makes a direct UPnP connection impossible.
- **Settings**: long-press the PC › "Connect from outside (P2P)…", or Streaming settings › Away from home. Per PC: connection code, on/off (with a warning), find my PC, the way in use, and **tunnel test & speed measurement**.
  - Scanning the QR code on the PC with the phone camera opens PlayNow and links the code to that PC (playnow://p2p).
- **Way shown**: the PC list shows away-from-home ways ("Online · P2P tunnel / Tailscale / Internet (UPnP)"), and stream start tells which way was used. Through the tunnel the stream uses internet settings (smaller packets).

### Good to know
- Needs PlayNow 1.13.0+ on the PC with "Connect from outside (P2P)" turned on (off by default). Pair the PC on the same Wi-Fi first — pairing (PIN) and device permissions still apply through the tunnel.
- There is no relay (TURN) server: when **both sides are behind a symmetric NAT** (some mobile, office and school networks) it cannot connect. Use Tailscale or RemoteNow there.
- Anyone with the connection code can try to reach the Host. Keep it to yourself; if it leaks, make a new one on the PC.

## 0.7.2

### 고친 것
- **잠금 화면이 먼저 나옵니다**: PlayNow 를 홈 앱(런처)으로 쓸 때, 기기를 잠갔다가 화면을 켜면 잠금 화면 대신 PlayNow 홈이 떠 있고 홈 버튼을 눌러야 잠금 해제 창이 나오던 문제를 고쳤습니다. 이제 잠금 화면이 먼저 나오고, 잠금을 풀면 PlayNow 로 돌아옵니다.
  - 원인은 설정 › 런처의 '잠금 화면에서도 PlayNow 보이기' 가 기본으로 켜져 있던 것입니다. 이 설정은 이제 **기본 꺼짐**이며, 업데이트하면 한 번 꺼진 상태로 바뀝니다. 잠금 화면 위에 PlayNow 홈을 보고 싶으면 다시 켜면 됩니다.
  - 스트리밍 중 화면 켜짐 유지 등 다른 동작은 그대로입니다.

### 바뀐 것
- **'Terminate' 바로가기 → 메뉴의 '실행 중인 게임 종료'**: PC(Apollo · PlayNow Host)가 게임 실행 중에 보내던 'Terminate' 항목을 더 이상 앱 타일 · 바로가기로 보여 주지 않습니다. 대신
  - 홈에서 **PC 또는 게임 타일을 길게 누르기 › '실행 중인 게임 종료 (Terminate)…'**
  - 스트리밍 중 **메뉴 › '원격 환경 종료'** (원래 있던 버튼)
  - (고급) Artemis 앱 목록에서 길게 누르기 › 세션 종료
  
  로 끝낼 수 있고, 모두 **확인 창**을 거칩니다 ("○○ 에서 △△ 을(를) 종료할까요?" — 저장하지 않은 내용은 사라질 수 있음).
- 예전 버전이 만든 Terminate 바로가기(홈 화면에 고정한 것 포함)는 사용 중지되고, 눌러도 바로 끝내지 않고 확인을 먼저 묻습니다.

---

### Fixed
- **The lock screen comes first again**: with PlayNow as the Home app, turning the screen back on showed the PlayNow home instead of the lock screen, and you had to press Home to get the unlock prompt. Now the lock screen shows first and you return to PlayNow after unlocking.
  - Cause: Settings › Launcher › "Show PlayNow on the lock screen" was on by default. It is now **off by default** (switched off once on update); turn it back on if you want the home over the lock screen.
  - Keeping the screen on while streaming and other behaviour are unchanged.

### Changed
- **"Terminate" shortcut → "End the running game" in the menus**: the "Terminate" entry that Apollo / PlayNow Host lists while a game runs is no longer shown as an app tile or shortcut. End a game from
  - the home: **long-press the PC or game tile › "End the running game (Terminate)…"**
  - while streaming: **menu › "End remote session"** (already there)
  - (advanced) the Artemis app list: long-press › Quit session
  
  each with a **confirmation** first (unsaved progress may be lost).
- Terminate shortcuts made by older versions (including ones pinned to a home screen) are disabled; opening one asks for confirmation instead of ending the game right away.
