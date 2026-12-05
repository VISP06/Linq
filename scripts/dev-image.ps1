<#
.SYNOPSIS
  Sends a small generated PNG to a running Linq desktop app like a phone would, downloads it again and compares
  the SHA-256 hashes.

.DESCRIPTION
  Steps: GET /health, POST /pair (unless -Token is given), POST /items with the IMAGE metadata,
  PUT /items/{id}/file with the bytes, GET /items/{id}/file, compare hashes. The image then appears in the
  desktop feed (and, with "Copy items from my phone" on, on the Windows clipboard).
  The temp files are deleted at the end. The token is never printed.

.EXAMPLE
  # 1. Run the desktop app, open Settings and click "Start pairing".
  # 2. Pass the PIN shown there:
  .\scripts\dev-image.ps1 -Pin 123456

.EXAMPLE
  .\scripts\dev-image.ps1 -Pin 123456 -Width 1920 -Height 1080 -Unpair
#>
param(
    [ValidatePattern('^[0-9]{6}$')]
    [string]$Pin,

    # Reuse a token from an earlier pairing instead of a PIN.
    [string]$Token,

    [string]$BaseUrl = 'http://127.0.0.1:48721',

    [string]$DeviceId = 'dev-image-script',

    [string]$DeviceName = 'Dev image script',

    [ValidateRange(1, 4000)]
    [int]$Width = 64,

    [ValidateRange(1, 4000)]
    [int]$Height = 48,

    # Revoke the token at the end (DELETE /pair).
    [switch]$Unpair
)

$ErrorActionPreference = 'Stop'
$api = "$BaseUrl/api/v1"

if (-not $Pin -and -not $Token) {
    Write-Host 'Pass -Pin <6 digits> (from Settings > Start pairing) or -Token <token>.'
    exit 2
}

Write-Host "GET $api/health"
Invoke-RestMethod -Method Get -Uri "$api/health" | Format-List

if (-not $Token) {
    Write-Host "POST $api/pair"
    $pairBody = @{ pin = $Pin; deviceId = $DeviceId; deviceName = $DeviceName } | ConvertTo-Json
    try {
        $paired = Invoke-RestMethod -Method Post -Uri "$api/pair" -ContentType 'application/json' -Body $pairBody
    } catch {
        Write-Host "Pairing failed: $($_.ErrorDetails.Message)"
        exit 1
    }
    Write-Host "Paired with $($paired.serverDeviceName)."
    $Token = $paired.token
}
$headers = @{ Authorization = "Bearer $Token" }

$work = Join-Path ([System.IO.Path]::GetTempPath()) ("linq-dev-image-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null
$upload = Join-Path $work 'upload.png'
$download = Join-Path $work 'download.png'

try {
    Add-Type -AssemblyName System.Drawing
    $bitmap = New-Object System.Drawing.Bitmap($Width, $Height)
    try {
        for ($x = 0; $x -lt $Width; $x++) {
            for ($y = 0; $y -lt $Height; $y++) {
                $r = [int](255 * $x / [Math]::Max(1, $Width - 1))
                $g = [int](255 * $y / [Math]::Max(1, $Height - 1))
                $bitmap.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $r, $g, 255 - $r))
            }
        }
        $bitmap.Save($upload, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $bitmap.Dispose()
    }
    $size = (Get-Item $upload).Length
    Write-Host "Generated a ${Width}x$Height PNG of $size bytes."

    $id = [guid]::NewGuid().ToString()
    $createdAt = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    $itemBody = @{
        id        = $id
        createdAt = $createdAt
        type      = 'IMAGE'
        fileName  = 'Dev image.png'
        mimeType  = 'image/png'
        sizeBytes = $size
    } | ConvertTo-Json
    Write-Host "POST $api/items (IMAGE metadata, id $id)"
    Invoke-RestMethod -Method Post -Uri "$api/items" -Headers $headers -ContentType 'application/json' -Body $itemBody | Format-List

    Write-Host "PUT $api/items/$id/file ($size bytes)"
    Invoke-RestMethod -Method Put -Uri "$api/items/$id/file" -Headers $headers -ContentType 'image/png' -InFile $upload | Format-List

    Write-Host "GET $api/items/$id/file"
    Invoke-WebRequest -Method Get -Uri "$api/items/$id/file" -Headers $headers -OutFile $download -UseBasicParsing

    $sent = (Get-FileHash -Algorithm SHA256 -Path $upload).Hash
    $received = (Get-FileHash -Algorithm SHA256 -Path $download).Hash
    Write-Host "Sent     SHA-256 $sent"
    Write-Host "Received SHA-256 $received"
    if ($sent -ne $received) {
        Write-Host 'MISMATCH: the downloaded file differs from the upload.'
        exit 1
    }
    Write-Host 'OK: the downloaded file is byte-identical.'
} catch {
    $detail = if ($_.ErrorDetails.Message) { $_.ErrorDetails.Message } else { $_.Exception.Message }
    Write-Host "Request failed: $detail"
    exit 1
} finally {
    Remove-Item -Recurse -Force -LiteralPath $work -ErrorAction SilentlyContinue
    if ($Unpair) {
        Write-Host "DELETE $api/pair"
        Invoke-RestMethod -Method Delete -Uri "$api/pair" -Headers $headers
        Write-Host 'Unpaired.'
    }
}
