# ติดตั้ง KnightonNatashaYT ลงมือถือของคุณผ่านสาย USB
#   .\tools\install.ps1 -Apk KnightonNatashaYT-car.apk
#   .\tools\install.ps1 -Apk KnightonNatashaYT-parked.apk
# รุ่น car: Android Auto แสดงแอพ Car App Library เฉพาะที่ระบบบันทึกผู้ติดตั้งเป็น Play Store
# สคริปต์จึงระบุค่านั้นตอนติดตั้ง (-i com.android.vending) มีผลกับแอพนี้บนเครื่องคุณเท่านั้น
param([Parameter(Mandatory = $true)][string]$Apk)

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Error 'ไม่พบ adb: ดาวน์โหลด Android SDK Platform-Tools จาก developer.android.com/tools/releases/platform-tools แล้วเพิ่มลงใน PATH'
    exit 1
}
if (-not (Test-Path $Apk)) { Write-Error "ไม่พบไฟล์ $Apk"; exit 1 }

$pkg = if ($Apk -like '*parked*') { 'com.knightonnatasha.yt.parked' } else { 'com.knightonnatasha.yt' }
if ($Apk -like '*parked*') { adb install -r $Apk } else { adb install -r -i com.android.vending $Apk }
if ($LASTEXITCODE -ne 0) { Write-Error 'ติดตั้งไม่สำเร็จ ดูข้อความจาก adb ด้านบน'; exit 1 }

adb shell pm list packages -i $pkg
Write-Host 'เสร็จแล้ว ถอดสาย แล้วเชื่อมต่อรถใหม่'
