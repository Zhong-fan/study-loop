# 构建并把 6 个服务的 jar 收集到 runtime/
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1
#   powershell ... -WithTests     # 连测试一起跑
param(
    [switch]$WithTests,
    [string]$JdkHome
)

$ErrorActionPreference = "Stop"

$scripts = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = Split-Path -Parent $scripts
$runtime = Join-Path $repo "runtime"
$pom = Join-Path $repo "backend\pom.xml"

# 优先使用显式路径，其次使用 JAVA_HOME，最后从 PATH 查找 javac。
if (-not $JdkHome) {
    $JdkHome = $env:JAVA_HOME
}
if (-not $JdkHome) {
    $compiler = Get-Command javac.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($compiler) {
        $JdkHome = Split-Path -Parent (Split-Path -Parent $compiler.Source)
    }
}
if (-not $JdkHome) {
    throw "未找到 JDK 17。请将 JAVA_HOME 设为 JDK 17 安装目录，或使用 -JdkHome 指定。"
}

$compilerPath = Join-Path $JdkHome "bin\javac.exe"
$javaPath = Join-Path $JdkHome "bin\java.exe"
if (-not (Test-Path -LiteralPath $compilerPath -PathType Leaf) -or
    -not (Test-Path -LiteralPath $javaPath -PathType Leaf)) {
    throw "目录 '$JdkHome' 不是完整的 JDK。请将 JAVA_HOME 或 -JdkHome 指向 JDK 17 的根目录。"
}

$compilerVersion = & $compilerPath -version
if ($LASTEXITCODE -ne 0 -or $compilerVersion -notmatch '^javac 17(?:[.\s-]|$)') {
    throw "构建需要 JDK 17，当前检测到 '$compilerVersion'（$JdkHome）。请设置 JAVA_HOME 或使用 -JdkHome 指定 JDK 17。"
}
$env:JAVA_HOME = (Resolve-Path -LiteralPath $JdkHome).Path
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Write-Host "使用 $compilerVersion（$env:JAVA_HOME）"

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw "未找到 mvn，请把 Maven 加入 PATH"
}

New-Item -ItemType Directory -Force -Path $runtime | Out-Null

Write-Host "== 构建 =="
$mavenArgs = @("-B", "-f", $pom, "package")
if (-not $WithTests) {
    $mavenArgs += "-DskipTests"
}
& mvn @mavenArgs
if ($LASTEXITCODE -ne 0) {
    throw "Maven 构建失败，退出码 $LASTEXITCODE"
}

$jars = @(
    @{ name = "user-service";     path = "backend\user-service\target\user-service-1.0.0.jar" },
    @{ name = "content-service";  path = "backend\content-service\target\content-service-1.0.0.jar" },
    @{ name = "practice-service"; path = "backend\practice-service\target\practice-service-1.0.0.jar" },
    @{ name = "insight-service";  path = "backend\insight-service\target\insight-service-1.0.0.jar" },
    @{ name = "ai-service";       path = "backend\ai-service\target\ai-service-1.0.0.jar" },
    @{ name = "gateway";          path = "backend\study-loop-gateway\target\study-loop-gateway-1.0.0.jar" }
)

Write-Host "== 收集产物 =="
foreach ($jar in $jars) {
    $src = Join-Path $repo $jar.path
    if (-not (Test-Path $src)) {
        throw "缺少构建产物：$($jar.path)"
    }
    Copy-Item $src (Join-Path $runtime "$($jar.name).jar") -Force
}

Get-ChildItem (Join-Path $runtime "*.jar") |
    Sort-Object Name |
    Select-Object Name, @{ n = "MB"; e = { [math]::Round($_.Length / 1MB, 1) } }, LastWriteTime |
    Format-Table -AutoSize

# 启动脚本纳入版本库，构建时同步到 runtime，避免新 clone 缺脚本
$launchers = Join-Path $scripts "launchers"
if (Test-Path $launchers) {
    Copy-Item (Join-Path $launchers "*.ps1") $runtime -Force
    Copy-Item (Join-Path $launchers "*.vbs") $runtime -Force
}

Write-Host "完成：jar 和启动脚本已同步到 $runtime"
