# Build va chay Knowledge Hub (ThucTap4): kiem tra phan mem, cau hinh MySQL, build backend + frontend, chay 2 cua so.
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
Set-Location $root
$logs = Join-Path $root 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
Remove-Item (Join-Path $logs 'build-ok.txt'), (Join-Path $logs 'build-failed.txt') -ErrorAction SilentlyContinue
Start-Transcript -Path (Join-Path $logs 'setup.log') -Force | Out-Null
$utf8 = New-Object System.Text.UTF8Encoding $false
$DB_NAME = 'knowledge_hub_tt4'   # database rieng, khong dung chung voi ban ThucTap3
function StopPort($port) {
  foreach ($c in (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)) {
    if ($c.OwningProcess -gt 0) { try { Stop-Process -Id $c.OwningProcess -Force; Write-Host "Da dung tien trinh $($c.OwningProcess) o cong $port" } catch { } }
  }
}
try {
  Write-Host '=== 1. Kiem tra phan mem ===' -ForegroundColor Cyan
  $env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User') + ';C:\Program Files\nodejs'
  $jdks = @(Get-ChildItem 'C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Microsoft' -Directory -Filter 'jdk-*' -ErrorAction SilentlyContinue |
    ForEach-Object { $m = [regex]::Match($_.Name, 'jdk-(\d+)'); if ($m.Success) { [pscustomobject]@{ Dir = $_.FullName; Major = [int]$m.Groups[1].Value } } } |
    Sort-Object Major -Descending)
  if (-not $jdks) { throw 'Khong tim thay JDK (C:\Program Files\Java\jdk-*). Hay cai JDK 17 hoac 21.' }
  $jdk = $jdks[0]
  $env:JAVA_HOME = $jdk.Dir; $env:Path = "$($jdk.Dir)\bin;$env:Path"
  Write-Host "JDK: $($jdk.Dir)"
  $pom = Join-Path $root 'backend\pom.xml'
  $pomText = [IO.File]::ReadAllText($pom, [Text.Encoding]::UTF8)
  $want = [regex]::Match($pomText, '<java.version>(\d+)</java.version>').Groups[1].Value
  if ([int]$want -gt $jdk.Major) {
    Copy-Item $pom "$pom.bak" -Force
    $pomText = $pomText.Replace("<java.version>$want</java.version>", "<java.version>$($jdk.Major)</java.version>")
    [IO.File]::WriteAllText($pom, $pomText, $utf8)
    Write-Host "Du an yeu cau Java $want, may co Java $($jdk.Major) -> da doi pom.xml sang Java $($jdk.Major) (ban goc: pom.xml.bak)" -ForegroundColor Yellow
  }
  try { Write-Host ('node ' + (node -v)) } catch { throw 'THIEU Node.js 22+' }
  $mysqlBin = Get-ChildItem 'C:\Program Files\MySQL' -Directory -Filter 'MySQL Server*' -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
  if (-not $mysqlBin) { throw 'Khong tim thay MySQL Server 8' }
  $mysql = Join-Path $mysqlBin.FullName 'bin\mysql.exe'
  foreach ($s in (Get-Service -Name 'MySQL*' -ErrorAction SilentlyContinue)) {
    if ($s.Status -ne 'Running') { try { Start-Service $s.Name; Write-Host "Da bat dich vu $($s.Name)" } catch { Write-Host "Khong bat duoc $($s.Name)" -ForegroundColor Yellow } }
  }

  Write-Host '=== 2. Cau hinh MySQL (backend\config\application-dev.properties) ===' -ForegroundColor Cyan
  $configDir = Join-Path $root 'backend\config'
  $config = Join-Path $configDir 'application-dev.properties'
  if (-not (Test-Path $config)) {
    New-Item -ItemType Directory -Force $configDir | Out-Null
    $u = $null; $p = $null
    # Dung lai tai khoan MySQL da cau hinh o ban ThucTap3 (neu co)
    $old = 'D:\mayCuaTui\ThucTap3\knowledge-hub-full-20261126\knowledge-hub\backend\config\application-dev.properties'
    if (Test-Path $old) {
      foreach ($line in [IO.File]::ReadAllLines($old)) {
        if ($line -match '^spring\.datasource\.username=(.*)$') { $u = $Matches[1] }
        if ($line -match '^spring\.datasource\.password=(.*)$') { $p = $Matches[1] }
      }
      if ($u) { Write-Host "Dung lai tai khoan MySQL '$u' tu ban ThucTap3" }
    }
    if (-not $u) {
      $u = Read-Host 'Ten dang nhap MySQL (Enter = root)'; if (-not $u) { $u = 'root' }
      $sec = Read-Host 'Mat khau MySQL' -AsSecureString
      $p = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec))
    }
    $env:MYSQL_PWD = $p
    & $mysql "-u$u" '--host=127.0.0.1' -e 'SELECT VERSION();' | Out-Host
    $code = $LASTEXITCODE; $env:MYSQL_PWD = $null
    if ($code -ne 0) { throw 'Khong ket noi duoc MySQL (sai tai khoan/mat khau hoac MySQL chua chay).' }
    $url = "jdbc:mysql://localhost:3306/$DB_NAME" + '?createDatabaseIfNotExist=true&serverTimezone=Asia/Bangkok&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci'
    [IO.File]::WriteAllLines($config, @("spring.datasource.url=$url", "spring.datasource.username=$u", "spring.datasource.password=$p"))
    Write-Host "Da tao $config (database: $DB_NAME)"
  } else { Write-Host "Da co $config - dung cau hinh nay." }
  $cfg = @{}
  foreach ($line in [IO.File]::ReadAllLines($config)) { if ($line -match '^([\w\.\-]+)=(.*)$') { $cfg[$Matches[1]] = $Matches[2] } }
  $dbName = if ($cfg['spring.datasource.url'] -match '3306/([^?]+)') { $Matches[1] } else { 'knowledge_hub' }

  Write-Host '=== 3. Dung ban dang chay o cong 8080 / 5173 / 8001 ===' -ForegroundColor Cyan
  StopPort 8080; StopPort 5173; StopPort 8001
  Start-Sleep 2

  Write-Host '=== 4. Build backend (mvnw package, lan dau tai thu vien hoi lau) ===' -ForegroundColor Cyan
  Push-Location (Join-Path $root 'backend')
  cmd /c ".\mvnw.cmd -q -DskipTests package > `"$logs\build-backend.log`" 2>&1"
  $code = $LASTEXITCODE
  Pop-Location
  Get-Content (Join-Path $logs 'build-backend.log') -Tail 30 | Out-Host
  if ($code -ne 0) { throw 'Build backend loi - xem logs\build-backend.log' }
  Write-Host '  Backend build OK' -ForegroundColor Green

  Write-Host '=== 5. Cai thu vien frontend (npm ci) ===' -ForegroundColor Cyan
  Push-Location (Join-Path $root 'frontend')
  cmd /c "npm.cmd ci > `"$logs\build-frontend.log`" 2>&1"
  $code = $LASTEXITCODE
  Pop-Location
  Get-Content (Join-Path $logs 'build-frontend.log') -Tail 10 | Out-Host
  if ($code -ne 0) { throw 'npm ci loi - xem logs\build-frontend.log' }
  Write-Host '  Frontend OK' -ForegroundColor Green
  New-Item -ItemType File -Force (Join-Path $logs 'build-ok.txt') | Out-Null

  Write-Host '=== 6. Chay backend + frontend (2 cua so moi) ===' -ForegroundColor Cyan
  $be = "Set-Location '$root\backend'; `$env:JAVA_HOME='$($jdk.Dir)'; `$env:Path='$($jdk.Dir)\bin;' + `$env:Path; `$host.UI.RawUI.WindowTitle='Knowledge Hub TT4 - BACKEND 8080'; .\mvnw.cmd spring-boot:run 2>&1 | Tee-Object -FilePath '$logs\backend.log'"
  Start-Process powershell -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command', $be
  $fe = "Set-Location '$root\frontend'; `$host.UI.RawUI.WindowTitle='Knowledge Hub TT4 - FRONTEND 5173'; npm.cmd run dev 2>&1 | Tee-Object -FilePath '$logs\frontend.log'"
  Start-Process powershell -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command', $fe

  Write-Host 'Doi backend khoi dong (toi da 5 phut)...'
  $up = $false
  for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep 5
    if ((Test-NetConnection localhost -Port 8080 -WarningAction SilentlyContinue).TcpTestSucceeded) { $up = $true; break }
  }
  if (-not $up) { throw 'Backend chua len sau 5 phut - xem cua so BACKEND / logs\backend.log' }
  Write-Host 'Backend da chay o cong 8080.' -ForegroundColor Green

  Write-Host '=== 7. Tao tai khoan quan tri quantri / 12345678 ===' -ForegroundColor Cyan
  $env:MYSQL_PWD = $cfg['spring.datasource.password']
  $sql = Join-Path $root 'scripts\create-demo-admin.sql'
  cmd /c "`"$mysql`" -u$($cfg['spring.datasource.username']) --host=127.0.0.1 --default-character-set=utf8mb4 $dbName < `"$sql`"" | Out-Host
  $env:MYSQL_PWD = $null
  Start-Process 'http://localhost:5173'
  Write-Host "Xong! Mo http://localhost:5173 - dang nhap quantri / 12345678 (database: $dbName)" -ForegroundColor Green
} catch {
  Write-Host ('LOI: ' + $_) -ForegroundColor Red
  New-Item -ItemType File -Force (Join-Path $logs 'build-failed.txt') | Out-Null
} finally {
  Stop-Transcript | Out-Null
}
Read-Host 'Nhan Enter de dong cua so nay'
