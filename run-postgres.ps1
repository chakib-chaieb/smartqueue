# Runs SmartQueue against a real PostgreSQL database (database "smartqueue", user "smartqueue" by default).
# Passwords are asked once and kept only in this process.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

function Ask($name, $prompt) {
    if (-not [Environment]::GetEnvironmentVariable($name)) {
        $s = Read-Host $prompt -AsSecureString
        $plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
        [Environment]::SetEnvironmentVariable($name, $plain)
    }
}

Ask 'SMARTQUEUE_DB_PASSWORD'    'PostgreSQL password for user "smartqueue"'
Ask 'SMARTQUEUE_ADMIN_PASSWORD' 'Password for the admin account (admin@smartqueue.local, created on first start)'
if (-not $env:SMARTQUEUE_JWT_SECRET) {
    # random secret for this run (tokens become invalid on restart); set SMARTQUEUE_JWT_SECRET to keep sessions across restarts
    $bytes = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:SMARTQUEUE_JWT_SECRET = [Convert]::ToBase64String($bytes)
}
if (-not $env:SMARTQUEUE_PORT) { $env:SMARTQUEUE_PORT = '8090' }

Start-Job { Start-Sleep 15; Start-Process "http://localhost:$using:env:SMARTQUEUE_PORT/" } | Out-Null
mvn spring-boot:run
