# ChargeCue: 블루투스 PnP 장치의 배터리 잔량과 연결 상태를 JSON 배열로 출력한다.
# 출력 형식: [{"InstanceId": "...", "Name": "...", "Battery": 85 | null, "Connected": true | false | null}, ...]
$ErrorActionPreference = 'SilentlyContinue'
$ProgressPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# DEVPKEY_Bluetooth_Battery (HFP 배터리 보고 등)
$batteryKey = '{104EA319-6EE2-4701-BD47-8DDBF425BBE5} 2'
# DEVPKEY_Device_IsConnected (검증 필요)
$connectedKey = '{83DA6326-97A6-4088-9453-A1923F573B29} 15'

$devices = Get-PnpDevice -PresentOnly | Where-Object { $_.InstanceId -match '^(BTHENUM|BTHLE|BTHLEDEVICE)\\' }

$result = foreach ($d in $devices) {
    $battery = (Get-PnpDeviceProperty -InstanceId $d.InstanceId -KeyName $batteryKey).Data
    $connected = (Get-PnpDeviceProperty -InstanceId $d.InstanceId -KeyName $connectedKey).Data
    [PSCustomObject]@{
        InstanceId = $d.InstanceId
        Name       = $d.FriendlyName
        Battery    = $battery
        Connected  = $connected
    }
}

ConvertTo-Json -InputObject @($result) -Compress
