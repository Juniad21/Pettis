# Pettis: start the public tunnel and update FRONTEND_URL and BACKEND_URL automatically.
# Run from the repo root:   powershell -ExecutionPolicy Bypass -File .\start-tunnel.ps1
# Needs: the frontend already running on port 3000 (npm run dev) and cloudflared installed.
# Afterwards RESTART THE BACKEND once so QR codes and photo links use the new address.
# To stop the tunnel later:  Stop-Process -Name cloudflared

$ErrorActionPreference = 'Continue'
$root    = Split-Path -Parent $MyInvocation.MyCommand.Path
$envFile = Join-Path $root 'backend\.env'
$log     = Join-Path $env:TEMP 'pettis-tunnel.log'
$out     = Join-Path $env:TEMP 'pettis-tunnel.out.log'

function Read-SharedText($path) {
    # reads a file even while another process is still writing to it
    try {
        $fs = [System.IO.File]::Open($path, 'Open', 'Read', 'ReadWrite')
        $sr = New-Object System.IO.StreamReader($fs)
        $t = $sr.ReadToEnd()
        $sr.Close(); $fs.Close()
        return $t
    } catch { return '' }
}

function Set-EnvValue($file, $key, $value) {
    $lines = New-Object System.Collections.Generic.List[string]
    foreach ($l in [System.IO.File]::ReadAllLines($file)) { $lines.Add($l) }
    $found = $false
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match ('^\s*' + [regex]::Escape($key) + '=')) {
            $lines[$i] = "$key=$value"
            $found = $true
            break
        }
    }
    if (-not $found) { $lines.Add("$key=$value") }
    # UTF-8 WITHOUT BOM (a BOM would break the first key in the file)
    [System.IO.File]::WriteAllLines($file, $lines, (New-Object System.Text.UTF8Encoding($false)))
}

# 1. checks
if (-not (Test-Path $envFile)) {
    Write-Host "backend\.env not found at $envFile. Run setup first." -ForegroundColor Red
    exit 1
}
$cf = $null
$cmd = Get-Command cloudflared -ErrorAction SilentlyContinue
if ($cmd) { $cf = $cmd.Source }
if (-not $cf) {
    foreach ($p in @("C:\Program Files (x86)\cloudflared\cloudflared.exe", "C:\Program Files\cloudflared\cloudflared.exe")) {
        if (Test-Path $p) { $cf = $p; break }
    }
}
if (-not $cf) {
    Write-Host "cloudflared not found. Install it:  winget install Cloudflare.cloudflared   then reopen VS Code." -ForegroundColor Red
    exit 1
}
$frontendUp = Test-NetConnection -ComputerName localhost -Port 3000 -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $frontendUp) {
    Write-Host "Warning: nothing is listening on port 3000. Start the frontend (cd frontend; npm run dev) first." -ForegroundColor Yellow
}

# 2. stop any old tunnel, start a new one in the background
Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
Remove-Item $log, $out -ErrorAction SilentlyContinue
Write-Host "Starting tunnel..." -ForegroundColor Cyan
$proc = Start-Process -FilePath $cf -ArgumentList 'tunnel', '--url', 'http://localhost:3000' `
    -RedirectStandardError $log -RedirectStandardOutput $out -WindowStyle Hidden -PassThru

# 3. wait for the address (up to 60 s)
$url = $null
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 1
    $text = (Read-SharedText $log) + (Read-SharedText $out)
    $m = [regex]::Match($text, 'https://[a-z0-9-]+\.trycloudflare\.com')
    if ($m.Success) { $url = $m.Value; break }
    if ($proc.HasExited) { break }
}
if (-not $url) {
    Write-Host "Could not read the tunnel address. See $log" -ForegroundColor Red
    exit 1
}
Write-Host "Tunnel address: $url" -ForegroundColor Green

# 4. write it into backend\.env (BOTH urls: the site and the API/photos share one public address)
Set-EnvValue $envFile 'FRONTEND_URL' $url
Set-EnvValue $envFile 'BACKEND_URL'  $url
Write-Host "Updated FRONTEND_URL and BACKEND_URL in backend\.env" -ForegroundColor Green

# 5. check that the address answers (new tunnels can take a little while)
$reachable = $false
for ($i = 0; $i -lt 20; $i++) {
    try {
        $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 8
        if ($r.StatusCode -lt 500) { $reachable = $true; break }
    } catch { }
    Start-Sleep -Seconds 2
}
if ($reachable) {
    Write-Host "The public address is reachable." -ForegroundColor Green
} else {
    Write-Host "The address did not answer yet. Make sure the frontend is running, wait a minute and try it in a browser." -ForegroundColor Yellow
}

Write-Host @"

NEXT:
  1. RESTART THE BACKEND (stop it, then Run PettisApplication.java). QR codes and photo links are built from these addresses at startup.
  2. Reload the dashboard (Ctrl+Shift+R) and scan the NEW QR.
  3. Keep this PC awake. To stop the tunnel:  Stop-Process -Name cloudflared
"@