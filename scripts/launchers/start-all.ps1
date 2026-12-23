$ErrorActionPreference = "Stop"
$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = Split-Path -Parent $dir
$javaCandidates = @(
    "C:\Program Files\Microsoft\jdk-17.0.19.10-hotspot",
    "C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot",
    $env:JAVA_HOME
)
$java = $null
foreach ($jdkHome in $javaCandidates) {
    if ($jdkHome -and (Test-Path (Join-Path $jdkHome "bin\java.exe"))) {
        $java = Join-Path $jdkHome "bin\java.exe"
        break
    }
}
if (-not $java -and (Get-Command java -ErrorAction SilentlyContinue)) {
    $java = (Get-Command java).Source
}
if (-not $java -or -not (Test-Path $java)) { throw "未找到 java，请安装 JDK 17 或设置 JAVA_HOME" }
if (-not (Test-Path $java)) { throw "java 不存在：$java" }
$mysqlPort = if ($env:MYSQL_PORT) { $env:MYSQL_PORT } else { "3307" }
$log = Join-Path $dir "startup.log"

# 用 .NET 直接起进程，绕开 Start-Process 在"大小写重复环境变量"下崩溃的问题
function Start-Hidden {
    param([string]$Exe, [string]$Arguments, [string]$WorkDir, [string]$OutFile, [string]$ErrFile)
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $env:ComSpec
    $psi.Arguments = '/d /s /c ""' + $Exe + '" ' + $Arguments + ' > "' + $OutFile + '" 2> "' + $ErrFile + '""'
    $psi.WorkingDirectory = $WorkDir
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    [void][System.Diagnostics.Process]::Start($psi)
}

# 配置只有一个来源：仓库根目录 .env
$envFile = Join-Path $repo ".env"
$loaded = @()
$masked = @()
if (Test-Path $envFile) {
    Get-Content $envFile -Encoding UTF8 | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
        $i = $_.IndexOf('=')
        if ($i -gt 0) {
            $k = $_.Substring(0, $i).Trim()
            $v = $_.Substring($i + 1).Trim()
            [Environment]::SetEnvironmentVariable($k, $v, "Process")
            $loaded += $k
            if ($k -match 'KEY|SECRET|TOKEN|PASSWORD|PASS|PWD|CREDENTIAL') {
                if ([string]::IsNullOrEmpty($v)) {
                    $masked += "$k=(空)"
                } else {
                    $masked += "$k=(已设置)"
                }
            } else {
                $masked += "$k=$v"
            }
        }
    }
}
if (-not $env:SEATA_ENABLED) { $env:SEATA_ENABLED = "false" }

$lines = @(
    "[$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')] 启动",
    "Java: $java",
    "MySQL 端口: $mysqlPort",
    "配置来源: $envFile $(if (Test-Path $envFile) { '(存在)' } else { '(缺失，使用默认值)' })",
    "读取变量: $($loaded -join ', ')",
    "关键配置: $($masked -join ', ')",
    "SEATA_ENABLED=$($env:SEATA_ENABLED)"
)
$lines | Set-Content -Path $log -Encoding UTF8

$schemas = @{
    "user-service"     = "study_auth"
    "content-service"  = "study_course"
    "practice-service" = "study_review"
    "insight-service"  = "study_insight"
    "ai-service"       = "study_ai"
}

foreach ($name in $schemas.Keys) {
    $jar = Join-Path $dir "$name.jar"
    if (-not (Test-Path $jar)) { continue }
    $url = "jdbc:mysql://127.0.0.1:$($mysqlPort)/$($schemas[$name])?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"
    $args = '-jar "' + $jar + '" --spring.datasource.url="' + $url + '"'
    Start-Hidden -Exe $java -Arguments $args -WorkDir $dir `
        -OutFile (Join-Path $dir "$name.log") -ErrFile (Join-Path $dir "$name.err.log")
}

$gw = Join-Path $dir "gateway.jar"
if (Test-Path $gw) {
    Start-Hidden -Exe $java -Arguments ('-jar "' + $gw + '"') -WorkDir $dir `
        -OutFile (Join-Path $dir "gateway.log") -ErrFile (Join-Path $dir "gateway.err.log")
}
