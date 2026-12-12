## 블루투스 기기 배터리 수집

1. 전체 아키텍처 설계

```
Compose Multiplatform(desktopMain)에서 OS를 판별해 각 OS 전용 조회기(BluetoothBatteryProvider)를 호출하고, 주기적으로 기기 목록과 배터리 잔량을 갱신하는 구조로 만듭니다.
kotlin
data class BluetoothDeviceBattery(
val id: String,          // MAC 주소 또는 기기 고유 식별자
val name: String,        // 기기 이름 (예: AirPods Pro, MX Master 3)
val batteryLevel: Int,   // 0 ~ 100
val isConnected: Boolean
)

interface BluetoothBatteryProvider {
suspend fun getConnectedDevices(): List<BluetoothDeviceBattery>
}
```

2. OS별 블루투스 배터리 수집 구현 방식

별도의 C/Swift 네이티브 라이브러리를 컴파일하지 않고도, JVM의 ProcessBuilder로 각 OS의 기본 시스템 도구를 실행해 파싱하는 방법이 가장 현실적이고 안정적입니다.

운영체제	사용 명령어 / API	특징 및 주의사항
macOS	ioreg -r -l -k BatteryPercent 또는 system_profiler SPBluetoothDataType -json	JSON 출력을 지원하는 system_profiler가 파싱하기 가장 깔끔합니다. (단, 실행 속도는 ioreg가 더 빠름)
Windows	PowerShell Get-PnpDeviceProperty ({104EA319-6EE2-4701-BD47-8DDBF425BBE5} 2)	Windows 10/11에서 Bluetooth LE/클래식 HFP 배터리 프로파일을 지원하는 기기의 잔량을 표준으로 반환합니다.
Linux	upower -d 또는 busctl (BlueZ D-Bus)	upower가 대부분 배포판에 기본 탑재되어 있으며, 연결된 마우스·키보드·헤드셋의 percentage를 일관된 포맷으로 보여줍니다.


3. 알림 로직 설계 시 꼭 챙겨야 할 디테일

블루투스 기기는 노트북 내장 배터리와 달리 수시로 연결이 끊어지거나 재연결되므로, 아래 예외 처리를 넣어야 알림이 오작동하지 않습니다.
• 기기별 개별 임계치 설정: 이어폰은 20% 이하일 때, 무선 마우스는 10% 이하일 때 알림을 받도록 기기 ID(id) 단위로 설정값을 저장하는 것이 좋습니다.
• 재연결 및 충전 후 알림 초기화:
• 기기가 연결 해제(isConnected == false)되었다가 다시 연결될 때, 잔량이 여전히 임계치 이하라면 알림을 다시 띄울지(쿨다운 적용) 아니면 1회만 띄울지 정책을 정해야 합니다.
• 충전 후 배터리가 임계치 + 5% 이상 회복되었을 때 알림 완료 플래그(notified)를 해제해야 경계값(예: 19% ↔ 20% 진동)에서 알림이 반복 발송되는 현상을 막을 수 있습니다.
• 충전 여부 판별 한계: 블루투스 기기는 유선 충전 중인지 OS 레벨에서 정확히 알 수 없는 경우가 많으므로, 이전 폴링 시점보다 잔량이 상승했는지(current > previous)로 충전 중임을 추정해 알림을 억제하는 방식이 유용합니다.

4. KMP 적용 여부 판단

• 데스크톱 3대 OS만 지원할 계획이라면 KMP의 복잡한 expect/actual 소스셋을 나눌 필요 없이 단일 jvm 타겟(Compose Desktop) 프로젝트 하나로 구성하고, 런타임에 System.getProperty("os.name")으로 OS별 구현체를 분기하는 것이 훨씬 간단합니다.
• 추후 Android나 iOS 앱과 데이터 모델·알림 규칙 로직을 공유할 계획이 있다면 KMP 구조(commonMain + desktopMain)를 유지하는 것이 유리합니다.
