# ChargeCue PRD

> 메뉴바/시스템 트레이에 상주하면서 연결된 블루투스 기기의 배터리 잔량을 주기적으로 확인하고, 사용자가 정한 하한값 아래로 떨어지거나 상한값 위로 올라가면 알림을 보내는 데스크톱 앱.

| 항목 | 내용 |
| --- | --- |
| 제품명 | ChargeCue |
| 패키지 | `io.teipub.chargecue` |
| 플랫폼 | macOS 13+ (Apple Silicon 전용), Windows 10 21H2+ / 11, Ubuntu 22.04+ 및 동급 배포판 |
| 기술 스택 | Kotlin Multiplatform(`jvm()` 타깃) + Compose Multiplatform Desktop |
| 배포 | `main` 푸시 시 GitHub Actions에서 OS별로 빌드하고 GitHub Release에 업로드 |
| 참고 문서 | [`docs/research.md`](./research.md) |

---

## 1. 배경과 목표

### 1.1 문제
- 무선 이어폰, 마우스, 키보드, 헤드셋은 배터리가 떨어진 걸 사용 중에야(통화 중이나 회의 중에) 알게 되는 경우가 많다.
- OS 기본 UI(macOS 제어 센터, Windows 설정, GNOME 설정)에 잔량이 나오긴 하지만 **직접 열어 봐야** 하고, **기기별 임계치 알림**은 없다.
- 리튬 배터리 수명을 위해 80% 정도에서 충전을 멈추고 싶어도, 언제 다 찼는지 알려 주는 기능이 없다.

### 1.2 목표
1. 연결된 블루투스 기기의 배터리 잔량을 트레이/메뉴바에서 바로 확인한다.
2. 기기마다 **하한 임계치(Low)** 와 **상한 임계치(High)** 를 따로 설정하고, 넘어가면 OS 알림을 받는다.
3. 경계값 진동, 연결 끊김·재연결 때문에 **같은 알림이 반복되지 않게** 한다.
4. 세 OS에서 같은 기능을 제공하고, `main` 푸시만으로 설치 파일이 Release에 올라가게 한다.

### 1.3 비목표 (MVP 범위 밖)
- 블루투스 기기 페어링·연결·해제 같은 제어 기능
- 노트북 내장 배터리 모니터링 (추후 고려)
- 모바일(Android/iOS) 앱
- Intel Mac 지원 (Apple Silicon용 빌드만 배포)
- 코드 서명과 공증 (macOS notarization, Windows Authenticode): MVP 배포물은 서명하지 않는다 (§9.5 참고)
- Logitech Unifying/Bolt처럼 블루투스가 아닌 전용 리시버 기기 (upower로 자연스럽게 잡히면 보여 주되 보장하지 않음)
- 배터리 이력 그래프, 통계

---

## 2. 사용자 시나리오

| # | 시나리오 | 기대 동작 |
| --- | --- | --- |
| S1 | 회의 전에 AirPods 잔량이 궁금하다 | 메뉴바 아이콘을 누르면 기기 목록과 L/R/케이스 잔량이 보인다 |
| S2 | 마우스가 10% 아래로 떨어졌다 | 제목 "MX Master 3 10% 이하", 본문 "현재 9%" 알림이 **1회** 뜬다 |
| S3 | 잔량이 10% ↔ 9%를 오간다 | 알림이 반복되지 않는다 (히스테리시스) |
| S4 | 헤드셋을 충전 중이고 80%에 이르렀다 | 제목 "WH-1000XM5 80% 이상", 본문 "현재 80%" 알림이 1회 뜬다 |
| S5 | 낮은 잔량 알림을 받은 이어폰을 케이스에 넣었다 빼서 재연결했다 | 쿨다운 안이면 다시 알리지 않는다 |
| S6 | 키보드는 알림이 필요 없다 | 기기별로 알림을 끌 수 있다 |
| S7 | PC를 켰다 | 로그인하면 ChargeCue가 자동으로 실행되어 트레이에 상주한다 |

---

## 3. 기능 요구사항

우선순위: **P0** = MVP 필수, **P1** = MVP 직후, **P2** = 추후

### 3.1 트레이/메뉴바 상주
| ID | 요구사항 | 우선순위 |
| --- | --- | --- |
| F-TRAY-1 | 앱은 창 없이 트레이(Windows/Linux)나 메뉴바(macOS)에만 상주한다. Compose `Tray` API를 쓴다 | P0 |
| F-TRAY-2 | macOS에서는 Dock 아이콘을 숨긴다 (`Info.plist`에 `LSUIElement = true`. `desktopApp/build.gradle.kts`의 주석을 해제) | P0 |
| F-TRAY-3 | 트레이 메뉴 구성: 연결된 기기 목록(`이름 — 45%`, AirPods 계열은 `L 80% · R 75% · 케이스 50%`), 구분선, `지금 새로고침`, `설정…`, `종료` | P0 |
| F-TRAY-4 | 임계치 아래 기기가 하나라도 있으면 트레이 아이콘을 경고 상태 아이콘으로 바꾼다 | P1 |
| F-TRAY-5 | 툴팁에 가장 낮은 잔량 기기를 표시한다 (예: `ChargeCue — MX Master 3 9%`) | P1 |
| F-TRAY-6 | 메뉴바 텍스트로 최저 잔량 % 표시 (macOS 전용, 옵션) | P2 |

### 3.2 배터리 수집
| ID | 요구사항 | 우선순위 |
| --- | --- | --- |
| F-COL-1 | 설정한 주기(기본 60초, 최소 30초)마다 OS별 Provider로 기기 목록과 잔량을 가져온다 | P0 |
| F-COL-2 | 트레이 메뉴에는 **현재 연결된 기기만** 보여 준다. 연결이 끊긴 기기와 마지막으로 본 잔량은 **설정 화면에만** "연결 끊김 · 마지막 45% (10분 전)"처럼 표시한다 | P0 |
| F-COL-3 | 기기 하나가 여러 배터리 구성요소(L/R/케이스)를 가질 수 있다 | P0 |
| F-COL-4 | 외부 명령은 타임아웃(기본 10초)을 두고, 실패하면 이전 값을 유지하고 오류를 로그에 남긴다. 앱은 죽지 않는다 | P0 |
| F-COL-5 | 수동 새로고침 시 즉시 수집한다 | P0 |
| F-COL-6 | 잔량을 얻을 수 없는 기기도 "잔량 미지원"으로 목록에 표시한다 | P1 |
| F-COL-7 | 절전 해제나 네트워크 변경 이후 즉시 한 번 수집한다 | P2 |

### 3.3 알림
| ID | 요구사항 | 우선순위 |
| --- | --- | --- |
| F-NOTI-1 | 잔량이 **Low 임계치 이하**로 떨어지면 알림을 보낸다 | P0 |
| F-NOTI-2 | 잔량이 **High 임계치 이상**으로 올라가면 알림을 보낸다 (충전 완료·충전 중단 안내) | P0 |
| F-NOTI-3 | Low와 High는 각각 켜고 끌 수 있다. 기본값: Low 20% 이하 켬, High 80% 이상 켬 | P0 |
| F-NOTI-4 | 히스테리시스(기본 5%p)로 경계값 진동 알림을 막는다 (§5) | P0 |
| F-NOTI-5 | 같은 기기·같은 종류의 알림에는 쿨다운(기본 60분)을 둔다. 재연결해도 쿨다운은 유지된다 | P0 |
| F-NOTI-6 | 알림 문구: 제목 `기기명 10% 이하` / `기기명 80% 이상` (AirPods 계열 개별 적용 시 `기기명 (왼쪽) 20% 이하`), 본문 `현재 9%` | P0 |
| F-NOTI-7 | 옵션: 임계치 아래에 머무는 동안 N분마다 다시 알림 (기본 끔) | P1 |
| F-NOTI-8 | 방해 금지 시간대 설정 | P2 |

### 3.4 설정
| ID | 요구사항 | 우선순위 |
| --- | --- | --- |
| F-SET-1 | 설정 창(Compose `Window`): 기기 목록. 기기마다 알림 켜기/끄기, Low 임계치, High 임계치, AirPods 계열은 적용 구성요소(L/R 각각 또는 최소값, 케이스 포함 여부) | P0 |
| F-SET-2 | 전역 기본값: Low/High 임계치, 히스테리시스, 쿨다운, 폴링 주기. 새 기기는 전역 기본값을 따른다 | P0 |
| F-SET-3 | 로그인 시 자동 실행 토글 (§3.5) | P0 |
| F-SET-4 | 설정은 기기 `id` 기준으로 JSON 파일에 저장한다 (§6.3) | P0 |
| F-SET-5 | 테스트 알림 버튼 (OS 알림 권한과 표시 여부 확인용) | P1 |
| F-SET-6 | 한 번도 연결되지 않은 지 오래된 기기를 목록에서 지우기 | P1 |
| F-SET-7 | UI 언어: 한국어/영어 (OS 로캘 따름) | P1 |

### 3.5 로그인 시 자동 실행
| OS | 방식 |
| --- | --- |
| macOS | `~/Library/LaunchAgents/io.teipub.chargecue.plist` 생성·삭제 (`RunAtLoad = true`). 추후 `SMAppService`로 이전 검토 |
| Windows | `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`에 실행 파일 경로 등록 (`reg add`/`reg delete`) |
| Linux | `~/.config/autostart/charge-cue.desktop` 생성·삭제 (XDG Autostart) |

---

## 4. 데이터 모델

`research.md`의 단일 `batteryLevel: Int`로는 AirPods처럼 좌·우·케이스 잔량을 따로 보고하는 기기를 표현할 수 없다. 그래서 구성요소 목록으로 확장한다. 모델과 알림 규칙은 `shared/src/commonMain`(순수 Kotlin, 테스트 가능)에 둔다.

```kotlin
package io.teipub.chargecue.model

enum class BatteryComponent { MAIN, LEFT, RIGHT, CASE }

data class BatteryReading(
    val component: BatteryComponent,
    val level: Int,                 // 0..100
)

data class BluetoothDeviceBattery(
    val id: String,                 // 정규화한 MAC 주소 (대문자, 콜론 구분: "AA:BB:CC:DD:EE:FF").
                                    // MAC을 얻을 수 없으면 OS별 고유 ID에 접두사 (예: "win:BTHENUM\\...")
    val name: String,
    val isConnected: Boolean,
    val readings: List<BatteryReading>, // 비어 있으면 "잔량 미지원"
    val source: String,             // "ioreg", "system_profiler", "pnp", "bluez", "upower" (디버깅용)
)

interface BluetoothBatteryProvider {
    /** 실패 시 예외를 던지지 않고 Result로 감싼다. */
    suspend fun fetch(): Result<List<BluetoothDeviceBattery>>
}
```

- 여러 소스에서 같은 기기를 찾으면 `id`(MAC)로 병합한다. 구성요소별로 더 구체적인 값(L/R 분리값)을 우선한다.
- `isConnected = false`인 기기도 Provider가 알면 반환한다. 마지막으로 본 잔량은 앱 상태에 따로 보관한다.

---

## 5. 알림 규칙 (상태 머신)

알림 판정은 **(기기 id, 구성요소, 방향 Low/High)** 단위로 한다. 판정 함수는 순수 함수로 만들어 `commonTest`에서 검증한다.

### 5.1 상태
```
            level <= low                     level >= low + hysteresis
 ARMED ────────────────────► LOW_FIRED ──────────────────────────────► ARMED
 (알림 가능)   [알림 발송]      (알림 완료)        [플래그 해제]

            level >= high && 상승 중          level <= high - hysteresis
 ARMED ────────────────────► HIGH_FIRED ─────────────────────────────► ARMED
```

### 5.2 규칙
1. **Low**: 상태가 `ARMED`이고 `level <= lowThreshold`이며 쿨다운이 지났으면 알림을 보내고 `LOW_FIRED`로 바꾼다.
2. **Low 해제**: `level >= lowThreshold + hysteresis`(기본 5%p)이면 `ARMED`로 되돌린다. 19% ↔ 20% 진동이 생겨도 알림은 1회뿐이다.
3. **High**: 상태가 `ARMED`이고 `level >= highThreshold`이며 **이전 관측값보다 상승**했으면(충전 중으로 추정) 알림을 보내고 `HIGH_FIRED`로 바꾼다. 상승 조건을 두는 이유: 이미 100%인 기기를 연결할 때마다 알림이 뜨지 않게 하려는 것이다.
4. **High 해제**: `level <= highThreshold - hysteresis`이면 `ARMED`로 되돌린다.
5. **충전 중 Low 억제**: `current > previous`(상승 중)이면 Low 알림을 보내지 않는다. 블루투스 기기는 OS가 충전 상태를 알려 주지 않는 경우가 많아서 잔량 변화로 추정한다.
6. **연결 끊김·재연결**: 연결이 끊겨도 상태(`*_FIRED`)와 마지막 알림 시각을 유지한다. 재연결 후에도 쿨다운(기본 60분) 안이면 다시 알리지 않는다. 쿨다운이 지났고 여전히 임계치 이하이면 한 번 더 알린다.
7. **AirPods 계열**: 기본은 L/R 중 **최소값**에 Low 규칙을 적용하고, 케이스는 제외한다. 설정에서 구성요소별 적용으로 바꿀 수 있다.
8. **첫 관측**: 앱을 시작한 뒤 처음 관측한 값이 이미 Low 이하이면 알린다. 처음 관측한 값이 High 이상이면 이전 값이 없으므로 알리지 않는다.
9. 상태와 마지막 알림 시각은 디스크에 저장한다. 앱을 재시작해도 쿨다운 안에서는 같은 알림이 반복되지 않는다. 직전 관측값은 저장하지 않으므로, 재시작은 재연결과 같게 처리된다 (쿨다운이 지났고 여전히 Low 이하이면 1회 재알림, High는 첫 관측이라 알리지 않음).
10. 연결이 끊기면 직전 관측값을 지운다. 그래서 끊긴 채 충전하고 다시 연결한 기기에는 High 알림을 보내지 않는다.

### 5.3 기본값
| 항목 | 기본값 | 범위 |
| --- | --- | --- |
| Low 임계치 | 20% (켬) | 1–99 |
| High 임계치 | 80% (켬) | 1–100, Low보다 커야 함 |
| 히스테리시스 | 5%p | 1–20 |
| 쿨다운 | 60분 | 0–1440 |
| 폴링 주기 | 60초 | 30–3600 |

---

## 6. 아키텍처

### 6.1 모듈 구조
현재 저장소의 KMP 구조(`shared` + `desktopApp`)를 유지한다. 추후 Android나 iOS로 확장할 때 모델과 규칙을 재사용할 수 있다.

```
shared/
  src/commonMain/kotlin/io/teipub/chargecue/
    model/        BluetoothDeviceBattery, BatteryReading, Settings
    alert/        AlertEngine (상태 머신, 순수 함수), AlertState
    App.kt        설정 화면 Compose UI
  src/commonTest/ AlertEngine 단위 테스트
  src/jvmMain/kotlin/io/teipub/chargecue/
    provider/     MacBatteryProvider, WindowsBatteryProvider, LinuxBatteryProvider,
                  ProviderFactory (os.name 분기), CommandRunner (ProcessBuilder + 타임아웃)
    parser/       IoregParser, SystemProfilerParser, PnpJsonParser, BluezParser, UpowerParser
    platform/     Notifier, AutoStart, ConfigStore (OS별 경로)
  src/jvmTest/    파서 테스트 (실제 명령 출력을 fixture로 저장)
desktopApp/
  main.kt         application { Tray(...); 설정 Window }, 폴링 코루틴
```

### 6.2 동작 흐름
```
[Poller (coroutine, 주기 N초)]
      │ fetch()
      ▼
[OS Provider] ──ProcessBuilder──► ioreg / system_profiler / powershell / busctl / upower
      │ List<BluetoothDeviceBattery>
      ▼
[DeviceRepository] 병합, 마지막 값 보관 ──► StateFlow ──► Tray 메뉴 / 설정 UI
      │
      ▼
[AlertEngine] (이전값, 현재값, 설정, 상태) → (새 상태, 알림 목록)
      │
      ▼
[Notifier] OS 알림
```

### 6.3 설정·상태 저장 위치
| OS | 경로 |
| --- | --- |
| macOS | `~/Library/Application Support/ChargeCue/` |
| Windows | `%APPDATA%\ChargeCue\` |
| Linux | `$XDG_CONFIG_HOME/charge-cue/` (기본 `~/.config/charge-cue/`) |

- `settings.json`: 전역 기본값과 기기별 설정. `kotlinx.serialization`으로 직렬화한다.
- `state.json`: 알림 상태, 마지막 알림 시각, 마지막 관측 잔량.
- `logs/charge-cue.log`: 최근 수집 오류. 크기 제한을 두고 순환한다.

---

## 7. OS별 배터리 수집 전략

원칙: 별도 C/Swift 네이티브 라이브러리를 빌드하지 않는다. **OS 기본 도구를 `ProcessBuilder`로 실행하고, 가능하면 JSON 출력을 파싱한다.** 이 방식에는 OS 권한 요청이 따로 필요 없다는 장점도 있다. macOS에서 CoreBluetooth를 직접 쓰면 블루투스 TCC 권한 팝업이 뜬다.

`research.md`와 비교해 바꾼 점은 아래 표에 정리했다.

| OS | 1차 소스 | 2차 소스 / 보완 | research.md 대비 변경 |
| --- | --- | --- | --- |
| macOS | `system_profiler SPBluetoothDataType -json` | `ioreg -r -l -k BatteryPercent` | 둘 중 하나가 아니라 **둘 다 쓰고 MAC으로 병합** |
| Windows | PowerShell 스크립트 1회 실행으로 PnP 배터리 속성 일괄 조회 (JSON 출력) | (P2) JNA로 `CfgMgr32`/`SetupAPI` 직접 호출 | 기기마다 따로 실행하지 않고 **스크립트 1회 일괄 조회** |
| Linux | BlueZ D-Bus `busctl --json` `GetManagedObjects` | `upower --dump` | **BlueZ를 1차로** 쓴다 (연결 상태·MAC·잔량을 한 번에 얻음) |

### 7.1 macOS
- **`system_profiler SPBluetoothDataType -json`**
  - `device_connected` / `device_not_connected` 아래에 기기명, `device_address`(MAC), `device_batteryLevelMain`, `device_batteryLevelLeft`, `device_batteryLevelRight`, `device_batteryLevelCase` 같은 필드가 `"85%"` 형태의 문자열로 나온다.
  - AirPods/Beats 계열의 L/R/케이스 값을 얻는 사실상 유일한 CLI 소스다.
  - 실행에 1–3초가 걸린다. 폴링 주기 하한(30초)을 두는 이유다.
- **`ioreg -r -l -k BatteryPercent`**
  - Magic Mouse/Keyboard/Trackpad 같은 Apple HID 기기의 `BatteryPercent`, `Product`, `DeviceAddress`를 빠르게(<100ms) 얻는다.
  - `-a` 옵션으로 plist XML을 출력하면 파싱이 안정적이다.
- 두 결과를 MAC 주소로 병합한다. 같은 값이면 하나만 남긴다.
- **실기기 확인 (M1, macOS 27.2, Apple Silicon)**: Magic Keyboard/Mouse는 `system_profiler`에 잔량 필드가 **없고** `ioreg`에만 `BatteryPercent`가 있다. `ioreg`의 `Product`는 텍스트 출력에서 한글이 깨지므로 `-a`(plist XML)로 읽는다. 병합 결과 기기명과 잔량이 모두 채워졌다. 두 명령을 병렬로 실행했을 때 수집 시간은 약 0.12초였다.
- **검증 항목**: (1) macOS 버전(13/14/15/26)별 JSON 키 이름. (2) 서드파티 BLE 기기(Logitech, Sony 등)가 `system_profiler`에 잔량을 노출하는지.

### 7.2 Windows
- 한 번의 `powershell -NoProfile -NonInteractive -Command <script>` 실행에서 다음을 처리한다.
  1. `Get-PnpDevice -PresentOnly`로 블루투스 관련 장치(`BTHENUM\*`, `BTHLE\*`, `BTHLEDevice\*`)를 열거한다.
  2. 각 장치에서 `Get-PnpDeviceProperty -KeyName '{104EA319-6EE2-4701-BD47-8DDBF425BBE5} 2'`(배터리 %)를 읽는다.
  3. InstanceId에서 MAC을 추출하고, 연결 상태 속성(`DEVPKEY_Device_IsConnected` 계열 또는 `{83DA6326-97A6-4088-9453-A1923F573B29} 15`)을 함께 읽는다.
  4. `ConvertTo-Json -Compress`로 출력한다.
- PowerShell은 시작에만 0.5–1.5초가 걸리므로 폴링 1회당 프로세스 1개로 제한한다.
- 같은 기기가 여러 PnP 노드(HFP, A2DP, LE 서비스 등)로 나타나므로 MAC 기준으로 묶는다.
- **알려진 한계**: 이 속성은 주로 클래식 블루투스의 HFP 배터리 보고 기기에서 채워진다. 일부 BLE HID 기기(마우스·키보드)는 Windows 설정 화면에는 잔량이 보여도 이 속성이 비어 있을 수 있다.
- **검증 항목**: (1) BLE 마우스·키보드에서 값이 나오는지. (2) 나오지 않으면 P2로 WinRT `GattDeviceService`(Battery Service `0x180F` / `0x2A19`)를 읽는 방안을 검토. (3) Windows 10과 11 차이.
- **개선 후보 (P2)**: JNA(순수 Java 라이브러리)로 `CM_Get_DevNode_PropertyW`를 직접 호출해 PowerShell 실행 비용을 없앤다.

### 7.3 Linux
- **1차: BlueZ D-Bus**
  ```
  busctl --system --json=short call org.bluez / \
    org.freedesktop.DBus.ObjectManager GetManagedObjects
  ```
  - 한 번 호출하면 `org.bluez.Device1`(Name/Alias, Address, Connected)과 `org.bluez.Battery1`(Percentage)을 모두 얻는다. 연결 상태와 MAC이 함께 오므로 `id`와 `isConnected`를 정확히 채울 수 있다.
  - `busctl --json`은 systemd 240 이상(대부분의 현행 배포판)에서 쓸 수 있다.
- **2차: `upower --dump`**
  - `busctl`이 없거나(비-systemd 배포판) BlueZ에 `Battery1`이 없을 때 쓴다. `native-path`에서 MAC을 추출하고 `percentage`와 `model`을 파싱한다.
- **알려진 한계**: 헤드셋(HFP/HSP) 배터리 보고는 BlueZ 버전에 따라 `bluetoothd --experimental`(또는 `/etc/bluetooth/main.conf`의 `Experimental = true`)이 필요할 수 있다. 앱의 도움말과 설정 화면 안내에 적는다.
- **검증 항목**: Ubuntu LTS, Fedora, Arch에서 `Battery1` 노출 여부와 `busctl` JSON 포맷.

### 7.4 공통 구현 규칙
- `CommandRunner`: 표준출력과 표준에러를 수집하고, 타임아웃을 넘기면 `destroyForcibly()`한다. 반환 코드가 0이 아니면 실패로 처리한다.
- 파서는 외부 프로세스와 분리한 순수 함수(`String -> List<BluetoothDeviceBattery>`)로 만든다. 실제 출력 샘플을 `jvmTest/resources/fixtures/<os>/`에 저장해 테스트한다.
- MAC 주소는 대문자와 콜론 구분으로 정규화한다 (`aa-bb-…`, `AABB…`, `dev_AA_BB_…` → `AA:BB:…`).

---

## 8. OS 알림 전략

| OS | 1차 | 폴백 |
| --- | --- | --- |
| Windows | Compose `TrayState.sendNotification` (AWT `TrayIcon.displayMessage`, 토스트로 표시) | — |
| macOS | 네이티브 알림(`nucleus.notification-macos`, UNUserNotificationCenter: 앱 이름·아이콘으로 표시, 클릭 시 설정 창) | 권한 거부·개발 실행이면 `osascript`, 그것도 실패하면 Compose `TrayState.sendNotification` |
| Linux | `notify-send` (libnotify) | Compose `TrayState.sendNotification` |

- macOS에서는 AWT 알림이 구식 API를 써서 최신 OS에서 표시되지 않을 수 있다. 설정의 "테스트 알림"(F-SET-5)으로 확인하고, 사용자가 방식을 고를 수 있게 한다.
- 알림을 클릭하면 설정 창을 연다 (지원되는 OS에서만, P1).

---

## 9. 빌드·배포 (GitHub Actions)

### 9.1 트리거
- `push` to `main` → 빌드, 테스트, Release 생성.
- `pull_request` → 빌드와 테스트만 실행 (Release 없음).
- `workflow_dispatch` 수동 실행 지원.

### 9.2 빌드 매트릭스
| Runner | Gradle 태스크 | 산출물 | 비고 |
| --- | --- | --- | --- |
| `macos-latest` | `:desktopApp:packageDmg` | `ChargeCue-<ver>-arm64.dmg` | Apple Silicon |
| `windows-latest` | `:desktopApp:packageMsi` | `ChargeCue-<ver>-x64.msi` | |
| `ubuntu-latest` | `:desktopApp:packageDeb` | `charge-cue_<ver>_amd64.deb` | P1: `packageRpm`, AppImage |

- 각 job은 `actions/checkout` → `actions/setup-java`(Temurin JDK 17 이상, jpackage 포함) → `gradle/actions/setup-gradle` → `./gradlew :shared:jvmTest` → 패키징 → `actions/upload-artifact` 순서로 실행한다.
- jpackage는 크로스 빌드를 지원하지 않으므로 반드시 해당 OS 러너에서 빌드한다.

### 9.3 버전 정책
- 현재 `packageVersion = "1.0.0"`이 하드코딩되어 있다. `main` 푸시마다 Release를 만들려면 **푸시마다 고유한 버전**이 필요하다.
- jpackage 제약: macOS는 `MAJOR > 0`이어야 하고, MSI는 `MAJOR ≤ 255`, `MINOR ≤ 255`, `PATCH ≤ 65535`이며 숫자 `MAJOR.MINOR.PATCH`만 허용한다.
- 정책: `gradle.properties`의 `appVersionBase=1.0`과 `github.run_number`로 `1.0.<run_number>`를 만든다. CI가 `-PappVersion=1.0.123`처럼 Gradle에 넘기고, `packageVersion`은 이 값을 읽는다 (로컬 기본값 `1.0.0`).
- 태그: `v1.0.<run_number>`. 사용자에게 의미 있는 버전 올림(MINOR, MAJOR)은 `appVersionBase`를 고쳐서 한다.

### 9.4 Release job
- 매트릭스 job이 모두 성공하면 `release` job이 산출물을 `actions/download-artifact`로 모아 `softprops/action-gh-release`(또는 `gh release create`)로 태그와 Release를 만들고 파일을 첨부한다.
- 릴리스 노트는 직전 태그 이후 커밋 목록을 자동으로 생성한다 (`generate_release_notes: true`).
- 권한: `permissions: contents: write`.
- 하나라도 실패하면 Release를 만들지 않는다 (부분 릴리스 금지).
- `main` 푸시마다 **정식 Release**(prerelease 아님, `make_latest: true`)로 게시한다. 별도의 태그 푸시 기반 릴리스 흐름은 두지 않는다.

### 9.5 서명 (MVP 비목표, 위험으로 관리)
- macOS: 서명하지 않은 DMG는 Gatekeeper에 막힌다. README에 "우클릭 → 열기" 또는 `xattr -dr com.apple.quarantine /Applications/ChargeCue.app` 안내를 넣는다. P2에서 Developer ID 서명과 notarization을 도입한다 (Secrets: 인증서, Apple ID, 팀 ID).
- Windows: SmartScreen 경고가 뜬다. P2에서 코드 서명 인증서를 검토한다.

---

## 10. 비기능 요구사항

| 항목 | 목표 |
| --- | --- |
| 자원 사용 | 유휴 시 CPU 평균 1% 미만, 메모리(RSS) 250MB 이하 (JVM 포함) |
| 수집 지연 | 폴링 1회 기준 macOS 5초, Windows 3초, Linux 1초 이내 |
| 안정성 | 외부 명령 실패나 파싱 실패가 앱을 종료시키지 않는다. 연속 실패는 로그로만 남긴다 |
| 권한 | 관리자/root 권한 없이 동작. macOS 블루투스 TCC 권한 불필요 |
| 프라이버시 | 네트워크 통신 없음. 모든 데이터는 로컬에만 저장 |
| 접근성 | 설정 UI의 키보드 탐색과 OS 다크 모드 대응 |

---

## 11. 테스트 전략

| 범위 | 위치 | 내용 |
| --- | --- | --- |
| 알림 규칙 | `shared/src/commonTest` | 상태 머신 시나리오: 임계치 진입, 경계 진동, 히스테리시스 해제, 상승 중 Low 억제, High 상승 조건, 재연결과 쿨다운, 첫 관측, AirPods 최소값 |
| 파서 | `shared/src/jvmTest` | OS별 실제 명령 출력 fixture(정상, 기기 없음, 필드 누락, 깨진 출력) → 기대 모델 |
| MAC 정규화·병합 | `shared/src/jvmTest` | 소스 간 병합 우선순위 |
| CI | GitHub Actions | 3개 OS 러너에서 `:shared:jvmTest` 실행 |
| 수동 QA | 실기기 | 릴리스 전 OS별 체크리스트: 트레이 표시, 알림 표시, 자동 실행, 실제 기기 잔량 일치 |

---

## 12. 위험과 대응

| 위험 | 영향 | 대응 |
| --- | --- | --- |
| OS 업데이트로 명령 출력 포맷이 바뀜 | 잔량 수집 실패 | 파서 fixture 테스트와 관대한 파싱(모르는 키 무시), 실패 시 "잔량 미지원"으로 표시 |
| Windows BLE 기기 잔량 미노출 | 일부 마우스·키보드 미지원 | 알려진 한계로 문서화, P2 WinRT GATT/JNA 검토 |
| Linux GNOME의 트레이 미지원 (AWT SystemTray) | 트레이 아이콘이 안 보임 | README에 AppIndicator 확장 설치 안내. P2로 `libayatana-appindicator` 연동 또는 dorkbox SystemTray 검토 |
| BlueZ 헤드셋 배터리에 실험 모드 필요 | 헤드셋 잔량 미표시 | 설정 화면 도움말에 `Experimental = true` 안내 |
| macOS AWT 알림 미표시 | 알림 누락 | `osascript` 폴백과 테스트 알림 버튼 |
| 미서명 배포물 | 설치 장벽 | README 안내, P2에서 서명 도입 |
| `system_profiler` 실행 비용 | 배터리·CPU 소모 | 폴링 하한 30초, 기본 60초 |

---

## 13. 마일스톤

| 단계 | 범위 |
| --- | --- |
| M1. 수집 PoC | 3개 OS Provider와 파서, fixture 테스트, 콘솔 출력으로 실기기 검증 (§7 검증 항목 해소) |
| M2. 알림 엔진 | `AlertEngine` 상태 머신, `commonTest`, 상태 저장 |
| M3. 트레이와 설정 UI | Tray 메뉴, 설정 창, 설정 저장, 자동 실행, OS 알림 |
| M4. CI/CD | GitHub Actions 매트릭스 빌드, 버전 정책, Release 업로드 |
| M5. MVP 릴리스 | P0 전부 완료 후 `v1.0.x` 배포 |
| 이후 | P1 (경고 아이콘, 재알림, 테스트 알림, 다국어, RPM), P2 (서명, JNA/WinRT, 방해 금지, 내장 배터리) |

---

## 14. 결정 사항

- 알림 기본값: Low 20% 이하, High 80% 이상 모두 기본으로 켠다.
- 연결 끊긴 기기: 트레이 메뉴에는 표시하지 않고 설정 화면에만 마지막 잔량과 시각을 표시한다.
- Intel Mac: 지원하지 않는다. macOS는 Apple Silicon(arm64) 빌드만 배포한다.
- 릴리스: `main` 푸시마다 정식 Release로 게시한다.
- 최소 지원 OS: macOS 13+, Windows 10 21H2+, Ubuntu 22.04+ (및 동급 배포판).
