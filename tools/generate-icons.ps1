# Generates Linq's raster icons from one simple design: a blue rounded square with a white "L".
# Output: Android legacy launcher PNGs (API 24-25), the Windows .ico and the desktop window/tray PNGs.
# The Android adaptive icon (API 26+) is a vector drawable and is not generated here.
# Run from the repository root: powershell -ExecutionPolicy Bypass -File tools\generate-icons.ps1
# Uses only System.Drawing from Windows; writes only inside this repository.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$blue = [System.Drawing.Color]::FromArgb(255, 0x2F, 0x5B, 0xEA)
$white = [System.Drawing.Color]::White

# Draws the icon at $size px. The design uses a 32-unit grid: rounded square (radius 7),
# L stem x 10..14.5 / y 7..25, L foot x 10..23 / y 20.5..25. $round draws a circle instead of the square.
function New-IconBitmap([int]$size, [bool]$round = $false) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.Clear([System.Drawing.Color]::Transparent)
    $u = $size / 32.0
    $bg = New-Object System.Drawing.SolidBrush $blue
    if ($round) {
        $g.FillEllipse($bg, 0, 0, $size, $size)
    } else {
        $r = 7 * $u
        $path = New-Object System.Drawing.Drawing2D.GraphicsPath
        $d = 2 * $r
        $path.AddArc(0, 0, $d, $d, 180, 90)
        $path.AddArc($size - $d, 0, $d, $d, 270, 90)
        $path.AddArc($size - $d, $size - $d, $d, $d, 0, 90)
        $path.AddArc(0, $size - $d, $d, $d, 90, 90)
        $path.CloseFigure()
        $g.FillPath($bg, $path)
    }
    $fg = New-Object System.Drawing.SolidBrush $white
    $g.FillRectangle($fg, [single](10 * $u), [single](7 * $u), [single](4.5 * $u), [single](18 * $u))
    $g.FillRectangle($fg, [single](10 * $u), [single](20.5 * $u), [single](13 * $u), [single](4.5 * $u))
    $g.Dispose()
    return $bmp
}

function Get-PngBytes([System.Drawing.Bitmap]$bmp) {
    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    return , $ms.ToArray()
}

function Save-Png([int]$size, [string]$path, [bool]$round = $false) {
    New-Item -ItemType Directory -Force (Split-Path -Parent $path) | Out-Null
    $bmp = New-IconBitmap $size $round
    [System.IO.File]::WriteAllBytes($path, (Get-PngBytes $bmp))
    $bmp.Dispose()
}

# Android legacy launcher icons (adaptive icons cover API 26+).
$densities = @{ 'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192 }
foreach ($density in $densities.Keys) {
    $dir = Join-Path $root "androidApp\src\main\res\mipmap-$density"
    Save-Png $densities[$density] (Join-Path $dir 'ic_launcher.png')
    Save-Png $densities[$density] (Join-Path $dir 'ic_launcher_round.png') $true
}

# Desktop window and tray icons.
$resources = Join-Path $root 'desktopApp\src\main\resources'
Save-Png 32 (Join-Path $resources 'linq-32.png')
Save-Png 256 (Join-Path $resources 'linq-256.png')

# Windows .ico with PNG-compressed entries (supported since Windows Vista).
$sizes = @(16, 24, 32, 48, 64, 128, 256)
$images = foreach ($s in $sizes) { $b = New-IconBitmap $s; , (Get-PngBytes $b); $b.Dispose() }
$ico = New-Object System.IO.MemoryStream
$w = New-Object System.IO.BinaryWriter $ico
$w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $s = $sizes[$i]
    $dim = if ($s -ge 256) { 0 } else { $s }
    $w.Write([byte]$dim); $w.Write([byte]$dim); $w.Write([byte]0); $w.Write([byte]0)
    $w.Write([uint16]1); $w.Write([uint16]32)
    $w.Write([uint32]$images[$i].Length); $w.Write([uint32]$offset)
    $offset += $images[$i].Length
}
foreach ($img in $images) { $w.Write($img) }
$w.Flush()
$icoDir = Join-Path $root 'desktopApp\icons'
New-Item -ItemType Directory -Force $icoDir | Out-Null
[System.IO.File]::WriteAllBytes((Join-Path $icoDir 'linq.ico'), $ico.ToArray())
Write-Output "Icons written."
