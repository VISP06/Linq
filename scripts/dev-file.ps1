<#
.SYNOPSIS
  Sends generated files to a running Linq desktop app like a phone would, downloads them again and compares the
  SHA-256 hashes. Also shows the download headers (Content-Type, Content-Disposition, nosniff).

.DESCRIPTION
  Steps: GET /health, POST /pair (unless -Token is given), then for each file: POST /items with the FILE metadata,
  PUT /items/{id}/file, GET /items/{id}/file, compare hashes. The files are a ~1 MB pseudo-PDF ("Dev report.pdf")
  and a tiny file with a risky name ("x.pdf.exe"), which must transfer normally (only the UI hides Open for it).
  The temp files are deleted at the end. The token is never printed.

.EXAMPLE
  # 1. Run the desktop app, open Settings and click "Start pairing".
  # 2. Pass the PIN shown there:
  .\scripts\dev-file.ps1 -Pin 123456
#>
param(
    [ValidatePattern('^[0-9]{6}$')]
    [string]$Pin,

    # Reuse a token from an earlier pairing instead of a PIN.
    [string]$Token,

    [string]$BaseUrl = 'http://127.0.0.1:48721',

    [string]$DeviceId = 'dev-file-script',

    [string]$DeviceName = 'Dev file script',

    [ValidateRange(1, 26214400)]
    [int]$SizeBytes = 1048576,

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

$work = Join-Path ([System.IO.Path]::GetTempPath()) ("linq-dev-file-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null

function Send-File([string]$Name, [string]$Mime, [byte[]]$Bytes) {
    $upload = Join-Path $work ('up-' + [guid]::NewGuid().ToString('N'))
    $download = Join-Path $work ('down-' + [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllBytes($upload, $Bytes)
    $id = [guid]::NewGuid().ToString()
    $itemBody = @{
        id        = $id
        createdAt = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
        type      = 'FILE'
        fileName  = $Name
        mimeType  = $Mime
        sizeBytes = $Bytes.Length
    } | ConvertTo-Json
    Write-Host "POST $api/items (FILE '$Name', $($Bytes.Length) bytes, id $id)"
    Invoke-RestMethod -Method Post -Uri "$api/items" -Headers $headers -ContentType 'application/json' -Body $itemBody | Format-List | Out-Host
    Write-Host "PUT $api/items/$id/file"
    Invoke-RestMethod -Method Put -Uri "$api/items/$id/file" -Headers $headers -ContentType 'application/octet-stream' -InFile $upload | Format-List | Out-Host
    Write-Host "GET $api/items/$id/file"
    $response = Invoke-WebRequest -Method Get -Uri "$api/items/$id/file" -Headers $headers -OutFile $download -PassThru -UseBasicParsing
    Write-Host "  Content-Type:           $($response.Headers['Content-Type'])"
    Write-Host "  Content-Disposition:    $($response.Headers['Content-Disposition'])"
    Write-Host "  X-Content-Type-Options: $($response.Headers['X-Content-Type-Options'])"
    $sent = (Get-FileHash -Algorithm SHA256 -Path $upload).Hash
    $received = (Get-FileHash -Algorithm SHA256 -Path $download).Hash
    Write-Host "  Sent     SHA-256 $sent"
    Write-Host "  Received SHA-256 $received"
    if ($sent -ne $received) {
        Write-Host "MISMATCH for '$Name'."
        return $false
    }
    Write-Host "OK: '$Name' is byte-identical."
    return $true
}

$allOk = $true
try {
    $pdf = New-Object byte[] $SizeBytes
    (New-Object System.Random 42).NextBytes($pdf)
    $header = [System.Text.Encoding]::ASCII.GetBytes("%PDF-1.7`n")
    [Array]::Copy($header, $pdf, [Math]::Min($header.Length, $pdf.Length))
    if (-not (Send-File 'Dev report.pdf' 'application/pdf' $pdf)) { $allOk = $false }

    $exe = [byte[]](0x4D, 0x5A, 0x90, 0x00, 0x03, 0x00, 0x00, 0x00)
    if (-not (Send-File 'x.pdf.exe' 'application/x-msdownload' $exe)) { $allOk = $false }
} catch {
    $detail = if ($_.ErrorDetails.Message) { $_.ErrorDetails.Message } else { $_.Exception.Message }
    Write-Host "Request failed: $detail"
    $allOk = $false
} finally {
    Remove-Item -Recurse -Force -LiteralPath $work -ErrorAction SilentlyContinue
    if ($Unpair) {
        Write-Host "DELETE $api/pair"
        Invoke-RestMethod -Method Delete -Uri "$api/pair" -Headers $headers
        Write-Host 'Unpaired.'
    }
}
if (-not $allOk) { exit 1 }
Write-Host 'All files OK.'
