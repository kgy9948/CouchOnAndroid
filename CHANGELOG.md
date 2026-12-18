# PlayNow for Android — 변경 내역 / Changelog

이전 버전(0.7.1 까지)의 변경 내역은 [GitHub Releases](https://github.com/kgy9948/PlayNowAndroid/releases) 에 있습니다.
Earlier versions (up to 0.7.1) are described in [GitHub Releases](https://github.com/kgy9948/PlayNowAndroid/releases).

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
