# Starts the built game on Windows for the check on GitHub: is it still running after a while, and what does it look like?
# The jar and its data lie in a folder with a space in its name, and the game is started from somewhere else.
$ErrorActionPreference = "Stop"
$here = (Get-Location).Path
$out = New-Item -ItemType Directory -Force "$here/windows"
$folder = New-Item -ItemType Directory -Force "$env:RUNNER_TEMP/Spider Ludo"
Copy-Item "$here/spider_ludo.jar" $folder
Copy-Item -Recurse "$here/data" $folder
$game = Start-Process java -ArgumentList "-jar", "`"$folder/spider_ludo.jar`"" -WorkingDirectory $env:RUNNER_TEMP -PassThru `
    -RedirectStandardOutput "$out/out.txt" -RedirectStandardError "$out/err.txt"
Start-Sleep 20

Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$screen = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$picture = New-Object System.Drawing.Bitmap $screen.Width, $screen.Height
[System.Drawing.Graphics]::FromImage($picture).CopyFromScreen($screen.Location, [System.Drawing.Point]::Empty, $screen.Size)
$picture.Save("$out/menu.png")

# The jar starts the game a second time with a memory limit and ends, so any Java with a window counts.
$windows = Get-Process java* -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle }
Get-Process java* -ErrorAction SilentlyContinue | Format-Table Id, MainWindowTitle, @{n = "MB"; e = { [int]($_.PrivateMemorySize64 / 1MB) } }
Get-Content "$out/out.txt", "$out/err.txt"
$found = $windows | Where-Object { $_.MainWindowTitle -like "*Spider Ludo*" }
Get-Process java* -ErrorAction SilentlyContinue | Stop-Process -Force
if (-not $found) { Write-Error "The window of the game did not open" }
Write-Host "The game runs on Windows"
