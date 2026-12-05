<#
.SYNOPSIS
  Pairs a fake phone with a running Linq desktop app, then calls /me with the new token.

.EXAMPLE
  # 1. Run the desktop app, open Settings and click "Start pairing".
  # 2. Pass the PIN shown there:
  .\scripts\dev-pair.ps1 -Pin 123456

.EXAMPLE
  .\scripts\dev-pair.ps1 -Pin 123456 -BaseUrl http://192.168.1.20:48721 -Unpair
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[0-9]{6}$')]
    [string]$Pin,

    [string]$BaseUrl = 'http://127.0.0.1:48721',

    [string]$DeviceId = 'dev-script',

    [string]$DeviceName = 'Dev script',

    # Revoke the new token again at the end (DELETE /pair).
    [switch]$Unpair
)

$ErrorActionPreference = 'Stop'
$api = "$BaseUrl/api/v1"

Write-Host "GET $api/health"
Invoke-RestMethod -Method Get -Uri "$api/health" | Format-List

Write-Host "POST $api/pair"
$body = @{ pin = $Pin; deviceId = $DeviceId; deviceName = $DeviceName } | ConvertTo-Json
try {
    $paired = Invoke-RestMethod -Method Post -Uri "$api/pair" -ContentType 'application/json' -Body $body
} catch {
    Write-Host "Pairing failed: $($_.ErrorDetails.Message)"
    exit 1
}
Write-Host "Paired with $($paired.serverDeviceName). The token is kept in `$token for this session only."
$token = $paired.token
$headers = @{ Authorization = "Bearer $token" }

Write-Host "GET $api/me"
Invoke-RestMethod -Method Get -Uri "$api/me" -Headers $headers | Format-List

if ($Unpair) {
    Write-Host "DELETE $api/pair"
    Invoke-RestMethod -Method Delete -Uri "$api/pair" -Headers $headers
    Write-Host 'Unpaired.'
}
