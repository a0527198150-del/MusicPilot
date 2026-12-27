# יוצר במחשב שלך את מפתח החתימה של MusicPilot. המפתח והסיסמה נשארים אצלך ולא נשלחים לשום מקום.
# הרצה: קליק ימני על הקובץ > Run with PowerShell
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:USERPROFILE 'MusicPilot-key'
$jks = Join-Path $dir 'musicpilot.jks'
if (Test-Path $jks) { Write-Host "A key already exists: $jks  (not replaced)"; Read-Host 'Enter to close'; exit }

$cand = @()
if ($env:JAVA_HOME) { $cand += Join-Path $env:JAVA_HOME 'bin\keytool.exe' }
$cmd = Get-Command keytool.exe -ErrorAction SilentlyContinue
if ($cmd) { $cand += $cmd.Source }
$cand += 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
foreach ($p in 'C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Microsoft') {
  if (Test-Path $p) { $cand += Get-ChildItem $p -Recurse -Filter keytool.exe -ErrorAction SilentlyContinue | ForEach-Object FullName }
}
$keytool = $cand | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $keytool) { Write-Host 'keytool.exe was not found. It comes with any JDK or with Android Studio.'; Read-Host 'Enter to close'; exit 1 }

New-Item -ItemType Directory -Force $dir | Out-Null
$bytes = New-Object byte[] 24
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$pass = [Convert]::ToBase64String($bytes) -replace '[+/=]', 'x'
& $keytool -genkeypair -keystore $jks -storetype PKCS12 -storepass $pass -keypass $pass -alias musicpilot -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=MusicPilot'
if ($LASTEXITCODE -ne 0) { Read-Host 'Failed. Enter to close'; exit 1 }

[IO.File]::WriteAllText((Join-Path $dir 'MP_KEYSTORE_BASE64.txt'), [Convert]::ToBase64String([IO.File]::ReadAllBytes($jks)))
[IO.File]::WriteAllText((Join-Path $dir 'MP_KEYSTORE_PASSWORD.txt'), $pass)
Write-Host "Done. The folder that opens holds the key and the two values for GitHub."
Start-Process explorer.exe $dir
Read-Host 'Enter to close'
