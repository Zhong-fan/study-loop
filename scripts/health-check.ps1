param(
    [int[]]$Ports = @(3307, 8848, 6379, 10080, 10081, 10082, 10083, 10085, 10086, 5173),
    [string]$AdminPassword = $env:HEALTH_ADMIN_PASSWORD
)

$failed = @()
foreach ($port in $Ports) {
    $ok = Test-NetConnection 127.0.0.1 -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue
    if ($ok) {
        Write-Host "OK   $port" -ForegroundColor Green
    } else {
        Write-Host "DOWN $port" -ForegroundColor Red
        $failed += $port
    }
}

if ($failed.Count -gt 0) {
    Write-Host "`n未就绪端口: $($failed -join ', ')" -ForegroundColor Red
    exit 1
}

if ([string]::IsNullOrWhiteSpace($AdminPassword)) {
    Write-Host '缺少管理员密码：请设置环境变量 HEALTH_ADMIN_PASSWORD 或传 -AdminPassword 参数。' -ForegroundColor Red
    exit 1
}
$login = @{ username = 'admin'; password = $AdminPassword } | ConvertTo-Json
try {
    $response = Invoke-RestMethod -Uri 'http://127.0.0.1:10080/api/auth/login' `
        -Method Post -ContentType 'application/json' -Body $login -TimeoutSec 10
    if ($response.code -ne 0) {
        Write-Host "登录检查失败: $($response.message)" -ForegroundColor Red
        exit 1
    }
    Write-Host 'OK   gateway login' -ForegroundColor Green
} catch {
    Write-Host '登录检查失败：请确认已初始化管理员账号' -ForegroundColor Red
    exit 1
}

Write-Host "`n全部服务端口与网关登录正常。" -ForegroundColor Green
