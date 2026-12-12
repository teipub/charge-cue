# 파서 테스트 fixture

| 파일 | 출처 |
| --- | --- |
| `macos/system_profiler_magic.json` | 실기기 출력 (macOS 27.2, Magic Keyboard/Mouse). 기기명·MAC 주소 익명화 |
| `macos/ioreg_magic.plist` | 실기기 `ioreg -r -a -l -k BatteryPercent` 출력에서 필요한 키만 남기고 익명화 |
| `macos/system_profiler_airpods.json` | **합성**: AirPods L/R/케이스 필드 형식 가정. 실기기 출력으로 교체 필요 |
| `windows/pnp.json` | **합성**: `windows-battery.ps1` 출력 형식. 실기기 출력으로 교체 필요 |
| `linux/busctl.json` | **합성**: `busctl --json=short` 출력 형식. 실기기 출력으로 교체 필요 |
| `linux/upower.txt` | **합성**: `upower --dump` 출력 형식. 실기기 출력으로 교체 필요 |

실기기 출력은 `./gradlew :shared:probe -PprobeArgs="--dump <디렉터리>"`로 저장할 수 있다.
커밋 전에 기기명과 MAC 주소를 익명화한다.
