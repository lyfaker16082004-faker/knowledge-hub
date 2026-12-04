# Them du lieu mau (tai khoan, bai viet, binh luan, ~30 tai lieu) bang scripts\seed_demo_data.py. Backend phai dang chay.
$root = $PSScriptRoot
Set-Location $root
$logs = Join-Path $root 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
Remove-Item (Join-Path $logs 'seed-ok.txt'), (Join-Path $logs 'seed-failed.txt') -ErrorAction SilentlyContinue
$py = Get-ChildItem "$env:LOCALAPPDATA\Programs\Python\Python3*\python.exe", 'C:\Program Files\Python3*\python.exe' -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
if (-not $py) { Write-Host 'Khong tim thay Python' -ForegroundColor Red; New-Item -ItemType File -Force (Join-Path $logs 'seed-failed.txt') | Out-Null; Read-Host 'Enter'; exit 1 }
if (-not (Test-NetConnection localhost -Port 8080 -WarningAction SilentlyContinue).TcpTestSucceeded) {
  Write-Host 'Backend chua chay o cong 8080 - hay chay chay-du-an.bat truoc' -ForegroundColor Red
  New-Item -ItemType File -Force (Join-Path $logs 'seed-failed.txt') | Out-Null; Read-Host 'Enter'; exit 1
}
$env:PYTHONIOENCODING = 'utf-8'; $env:PYTHONUTF8 = '1'
Write-Host "Dang them du lieu mau bang $py ..." -ForegroundColor Cyan
$p = Start-Process -FilePath $py -ArgumentList '-X', 'utf8', 'scripts\seed_demo_data.py' -WorkingDirectory $root `
  -RedirectStandardOutput (Join-Path $logs 'seed.log') -RedirectStandardError (Join-Path $logs 'seed-err.log') -NoNewWindow -Wait -PassThru
Get-Content (Join-Path $logs 'seed.log') -Tail 25 -Encoding UTF8 | Out-Host
Get-Content (Join-Path $logs 'seed-err.log') -Tail 15 -Encoding UTF8 | Out-Host
if ($p.ExitCode -eq 0) { New-Item -ItemType File -Force (Join-Path $logs 'seed-ok.txt') | Out-Null; Write-Host 'XONG - mo lai http://localhost:5173' -ForegroundColor Green }
else { New-Item -ItemType File -Force (Join-Path $logs 'seed-failed.txt') | Out-Null; Write-Host 'Co loi - xem logs\seed-err.log' -ForegroundColor Red }
Read-Host 'Nhan Enter de dong cua so nay'
