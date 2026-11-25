$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$python312 = $null
foreach ($candidate in @((Join-Path $PSScriptRoot '..\kokoro_env\python312\python.exe'), 'C:\Python312\python.exe', "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe", 'C:\Program Files\Python312\python.exe')) {
    if (Test-Path -LiteralPath $candidate) { $python312 = $candidate; break }
}
if (-not $python312) {
    throw 'Kokoro 0.9.4 dependencies require Python 3.12 or earlier (3.10–3.12 recommended). Python 3.13 was found, but its dependency metadata rejects Kokoro/Misaki. Install Python 3.12, then rerun scripts\install_kokoro.ps1.'
}
$envDir = Join-Path $projectRoot 'kokoro_env'
$venvPython = Join-Path $envDir '.venv\Scripts\python.exe'
& $python312 -m venv --clear (Join-Path $envDir '.venv')
if ($LASTEXITCODE -ne 0) { throw 'Creating the Python 3.12 virtual environment failed.' }
& $venvPython -m pip install --upgrade pip
if ($LASTEXITCODE -ne 0) { throw 'pip upgrade failed.' }
& $venvPython -m pip install torch torchvision --index-url https://download.pytorch.org/whl/cu130
if ($LASTEXITCODE -ne 0) { throw 'CUDA PyTorch installation failed.' }
& $venvPython -m pip install 'kokoro>=0.9.4' 'soundfile'
if ($LASTEXITCODE -ne 0) { throw 'Kokoro installation failed.' }
Write-Host "Kokoro installed in $venvPython"


