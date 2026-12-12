# ChargeCue

**한국어** | [English](README.en.md)

블루투스 기기(헤드셋, 마우스, 키보드 등)의 배터리 잔량을 트레이/메뉴바에서 보여주고, 충전이 필요하거나 충전이 끝났을 때 알려주는 데스크톱 앱입니다. (Kotlin Multiplatform + Compose Desktop)

<img src="docs/images/settings-ko.png" alt="ChargeCue 설정 창" width="400">

- 메뉴바/트레이에서 기기별 배터리 잔량을 한눈에 확인합니다.
- 잔량이 낮거나 충전이 끝나면 알림을 보냅니다. 낮은 상태가 계속되면 원하는 간격으로 다시 알려줄 수도 있습니다.
- 기기별로 알림 기준을 따로 정할 수 있고, 이어버드는 L/R/케이스를 각각 다룹니다.
- 절전에서 깨어나면 블루투스가 재연결된 뒤 바로 잔량을 다시 확인합니다.
- UI는 시스템 언어에 따라 한국어/영어로 표시됩니다.

## 설치

[Releases](../../releases/latest)에서 OS에 맞는 파일을 받아 설치합니다.

| OS | 파일 |
| --- | --- |
| macOS (Apple Silicon만 지원) | `ChargeCue-<버전>-arm64.dmg` |
| Windows | `ChargeCue-<버전>-x64.msi` |
| Linux (Debian/Ubuntu) | `charge-cue_<버전>_amd64.deb` |

### macOS: 서명되지 않은 앱 안내
앱이 서명/공증되어 있지 않아 처음 실행할 때 Gatekeeper가 막을 수 있습니다.
`/Applications`의 ChargeCue를 우클릭 후 **열기**를 선택하거나, 터미널에서 아래 명령을 실행하세요.

```sh
xattr -dr com.apple.quarantine /Applications/ChargeCue.app
```

### Windows: 서명되지 않은 설치 파일 안내
설치 파일에 코드 서명이 없어 다운로드와 설치 때 경고가 뜰 수 있습니다. 파일에는 문제가 없습니다.

1. **다운로드 차단** (Edge: "…은(는) 일반적으로 다운로드되지 않습니다")
   - 경고 오른쪽의 **`…` → 유지**를 선택합니다.
   - 다시 경고가 나오면 **자세히 표시 → 그래도 유지**를 선택합니다.
2. **설치 차단** ("Windows의 PC 보호" 파란 창)
   - **추가 정보 → 실행**을 선택합니다.

처음 설치할 때 한 번만 거치면 됩니다.

### Linux: 트레이와 배터리 안내
- GNOME은 기본적으로 트레이 아이콘을 표시하지 않습니다. AppIndicator 확장(예: `gnome-shell-extension-appindicator`)이 필요합니다.
- BlueZ에서 헤드셋 등의 배터리 잔량을 읽으려면 `/etc/bluetooth/main.conf`에 `Experimental = true`가 필요할 수 있습니다(설정 후 `bluetooth` 서비스 재시작).

## 개발

```sh
./gradlew :desktopApp:run        # 앱 실행
./gradlew :shared:jvmTest        # 테스트
./gradlew :shared:probe          # 배터리 수집 PoC 1회 실행
./gradlew :shared:probe -PprobeArgs="--watch"        # 변화 감시
./gradlew :shared:probe -PprobeArgs="--dump <dir>"   # 원시 데이터 덤프
```

`CHARGECUE_DEMO=1 ./gradlew :desktopApp:run`으로 실제 기기·설정 파일과 무관한 데모 데이터(가짜 기기, 임시 저장소, 알림 없음)로 실행할 수 있습니다(스크린샷용; `CHARGECUE_OPEN_SETTINGS=1`이면 설정 창을 바로 엽니다).

패키징은 해당 OS에서만 가능합니다: `./gradlew :desktopApp:packageDmg|packageMsi|packageDeb` (`-PappVersion=1.0.7`로 버전 지정, 기본값 `<appVersionBase>.0`).

## 릴리스

`main`에 푸시하면 GitHub Actions가 3개 OS에서 테스트와 빌드를 수행하고, 모두 성공하면 `v<appVersionBase>.<run_number>` 태그로 정식 Release를 자동 생성합니다. 하나라도 실패하면 릴리스는 만들어지지 않습니다. 문서만 바뀐 푸시는 건너뜁니다. 메이저/마이너 버전을 올리려면 `gradle.properties`의 `appVersionBase`를 수정하세요. 자세한 내용은 [docs/PRD.md](docs/PRD.md) 9장을 참고하세요.

## 라이선스

[MIT](LICENSE)
