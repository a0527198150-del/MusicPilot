# Creates the permanent MusicPilot signing key on this computer. Nothing is sent anywhere.
# To run: right click the file, then "Run with PowerShell". Needs only Windows 10 or later.
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:USERPROFILE 'MusicPilot-key'
$jks = Join-Path $dir 'musicpilot.jks'
if (Test-Path $jks) { Write-Host "A key already exists: $jks  (not replaced)"; Read-Host 'Enter to close'; exit }

try {
  New-Item -ItemType Directory -Force $dir | Out-Null
  $bytes = New-Object byte[] 24
  [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
  $pass = [Convert]::ToBase64String($bytes) -replace '[+/=]', 'x'

  $cert = New-SelfSignedCertificate -Subject 'CN=MusicPilot' -FriendlyName 'musicpilot' -Type Custom `
    -KeyAlgorithm RSA -KeyLength 3072 -HashAlgorithm SHA256 -KeyUsage DigitalSignature `
    -KeyExportPolicy Exportable -NotAfter (Get-Date).AddYears(33) -CertStoreLocation 'Cert:\CurrentUser\My'
  try {
    Export-PfxCertificate -Cert $cert -FilePath $jks -Password (ConvertTo-SecureString $pass -AsPlainText -Force) | Out-Null
  } finally {
    # the key lives only in the file, not in the Windows certificate store
    Remove-Item ('Cert:\CurrentUser\My\' + $cert.Thumbprint) -DeleteKey
  }

  [IO.File]::WriteAllText((Join-Path $dir 'MP_KEYSTORE_BASE64.txt'), [Convert]::ToBase64String([IO.File]::ReadAllBytes($jks)))
  [IO.File]::WriteAllText((Join-Path $dir 'MP_KEYSTORE_PASSWORD.txt'), $pass)
} catch { Write-Host "Failed: $_"; Read-Host 'Enter to close'; exit 1 }

Write-Host 'Done. The folder that opens holds the key and the two values for GitHub.'
Start-Process explorer.exe $dir
Read-Host 'Enter to close'
