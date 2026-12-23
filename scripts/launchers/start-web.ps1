$ErrorActionPreference = "Stop"
$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = Split-Path -Parent $dir
$env:TEMP = Join-Path $repo "runtime\tmp"
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Force -Path $env:TEMP | Out-Null

$node = if ($env:NODE_HOME) {
    Join-Path $env:NODE_HOME "node.exe"
} elseif (Get-Command node -ErrorAction SilentlyContinue) {
    (Get-Command node).Source
} else {
    throw "未找到 node，请安装 Node 20 或设置 NODE_HOME"
}
$vite = Join-Path $repo "frontend\node_modules\vite\bin\vite.js"

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = $env:ComSpec
$psi.Arguments = '/d /s /c ""' + $node + '" "' + $vite + '" --host 127.0.0.1 --port 5173 > "' +
    (Join-Path $dir "web.log") + '" 2> "' + (Join-Path $dir "web.err.log") + '""'
$psi.WorkingDirectory = (Join-Path $repo "frontend")
$psi.UseShellExecute = $false
$psi.CreateNoWindow = $true
[void][System.Diagnostics.Process]::Start($psi)
