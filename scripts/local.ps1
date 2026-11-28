# scripts/local.ps1
# Native Windows lifecycle runner for School Asset Manager (no Docker required).
# Usage: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/local.ps1 <up|down|restart|build|rebuild|test|status|logs|logs-follow|check|stop-docker>

param(
    [Parameter(Position = 0)]
    [ValidateSet("up", "serve", "down", "restart", "build", "rebuild", "test", "status", "logs", "logs-follow", "check", "stop-docker")]
    [string]$Action = "up"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$RootDir    = Split-Path -Parent $PSScriptRoot
$BackendDir = Join-Path $RootDir "backend"
$AiDir      = Join-Path $RootDir "ai-service"
$LogsDir    = Join-Path $RootDir "logs"
$EnvFile    = Join-Path $RootDir ".env.local"
$EnvExample = Join-Path $RootDir ".env.local.example"

$AiVenvDir  = Join-Path $AiDir ".venv"
$AiPython   = Join-Path $AiVenvDir "Scripts\python.exe"
$AiPip      = Join-Path $AiVenvDir "Scripts\pip.exe"
$AiModel    = Join-Path $AiDir "models\failure_model.joblib"
$BackendJar = Join-Path $BackendDir "target\school-asset-manager.jar"

$AiPidFile      = Join-Path $LogsDir "ai-service.pid"
$BackendPidFile = Join-Path $LogsDir "backend.pid"

New-Item -ItemType Directory -Force -Path $LogsDir | Out-Null

function Write-Info([string]$msg) { Write-Host "[INFO] $msg" -ForegroundColor Cyan }
function Write-Ok([string]$msg)   { Write-Host "[ OK ] $msg" -ForegroundColor Green }
function Write-Warn([string]$msg) { Write-Host "[WARN] $msg" -ForegroundColor Yellow }
function Write-Err([string]$msg)  { Write-Host "[ERR ] $msg" -ForegroundColor Red }

function Load-LocalEnv {
    if (-not (Test-Path $EnvFile)) {
        if (Test-Path $EnvExample) {
            Copy-Item $EnvExample $EnvFile
            Write-Info "Created .env.local from .env.local.example"
        } else {
            throw "Missing .env.local and .env.local.example"
        }
    }
    $lines = [System.IO.File]::ReadAllLines($EnvFile, [System.Text.Encoding]::UTF8)
    foreach ($raw in $lines) {
        $line = $raw.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) { continue }
        $eq = $line.IndexOf("=")
        if ($eq -lt 1) { continue }
        $key = $line.Substring(0, $eq).Trim()
        $val = $line.Substring($eq + 1).Trim()
        [System.Environment]::SetEnvironmentVariable($key, $val, "Process")
    }
}

function Find-MavenCmd {
    $cmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $wrapperRoot = Join-Path $env:USERPROFILE ".m2\wrapper\dists"
    if (Test-Path $wrapperRoot) {
        $found = Get-ChildItem -Path $wrapperRoot -Recurse -Filter "mvn.cmd" -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending |
            Select-Object -First 1
        if ($found) { return $found.FullName }
    }

    throw "Khong tim thay Maven (mvn). Hay cai Apache Maven hoac kiem tra $wrapperRoot."
}

function Find-PythonExe {
    foreach ($candidate in @("C:\Python313\python.exe", "C:\Python312\python.exe", "C:\Python311\python.exe")) {
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command python -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "Khong tim thay Python 3."
}

function Test-TcpPort([string]$HostName, [int]$Port) {
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $iar = $client.BeginConnect($HostName, $Port, $null, $null)
        $connected = $iar.AsyncWaitHandle.WaitOne(1000, $false)
        if ($connected) {
            $client.EndConnect($iar)
            $client.Close()
            return $true
        }
        $client.Close()
        return $false
    } catch {
        return $false
    }
}

function Wait-HttpOk([string]$Url, [int]$TimeoutSeconds = 60, [string]$Label = "service") {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
            if ($resp.StatusCode -eq 200) {
                Write-Ok "$Label san sang ($Url -> 200 OK)"
                return $true
            }
        } catch {
            Start-Sleep -Milliseconds 1200
        }
    }
    return $false
}

function Stop-SamDockerContainers {
    $docker = Get-Command docker -ErrorAction SilentlyContinue
    if (-not $docker) { return }
    try {
        $running = & docker ps --format "{{.Names}}" 2>$null
        $targets = @("sam-backend", "sam-ai-service", "sam-sqlserver") | Where-Object { $running -contains $_ }
        if ($targets.Count -gt 0) {
            Write-Info "Dang dung cac container Docker cua du an de tranh trung cong ($($targets -join ', '))..."
            & docker stop $targets | Out-Null
            Write-Ok "Da dung container Docker: $($targets -join ', ')"
        }
    } catch {
        Write-Warn "Khong the ket noi Docker daemon (bo qua buoc dung Docker)."
    }
}

function Ensure-SqlServerRunning {
    $svcName = $env:SQL_SERVICE_NAME
    if ([string]::IsNullOrWhiteSpace($svcName)) { $svcName = 'MSSQL$MSSQLSERVER01' }
    $dbPort = [int]($env:DB_PORT)
    if ($dbPort -le 0) { $dbPort = 1433 }

    $svc = Get-Service -Name $svcName -ErrorAction SilentlyContinue
    if (-not $svc) {
        Write-Warn "Khong tim thay Windows Service '$svcName'. Kiem tra cong SQL Server $dbPort..."
        if (Test-TcpPort "127.0.0.1" $dbPort) {
            Write-Ok "SQL Server dang lang nghe tren cong $dbPort."
            return
        }
        throw "SQL Server khong chay tren cong $dbPort."
    }

    if ($svc.Status -ne "Running") {
        Write-Info "Dang khoi dong dich vu SQL Server cuc bo ($svcName)..."
        try {
            Start-Service -Name $svcName -ErrorAction Stop
        } catch {
            Write-Warn "Can quyen Administrator de bat dich vu Windows '$svcName'. Dang yeu cau quyen UAC..."
            $cmdArg = "-NoProfile -Command `"Start-Service -Name '$svcName'`""
            Start-Process -FilePath "powershell.exe" -Verb RunAs -Wait -ArgumentList $cmdArg
        }
        $svc.Refresh()
        if ($svc.Status -ne "Running") {
            throw "Chua khoi dong duoc '$svcName'. Hay chay PowerShell (Run as Administrator): Start-Service '$svcName'"
        }
    }
    Write-Ok "Windows Service '$svcName' dang chay (Running)."

    $deadline = (Get-Date).AddSeconds(25)
    while (-not (Test-TcpPort "127.0.0.1" $dbPort) -and (Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 800
    }
    if (-not (Test-TcpPort "127.0.0.1" $dbPort)) {
        throw "SQL Server da chay nhung cong TCP $dbPort chua mo."
    }
    Write-Ok "SQL Server dang lang nghe tai localhost:$dbPort (database: $($env:DB_NAME))."
}

function Stop-ProcessByPidOrPort([string]$PidFile, [int]$Port, [string]$Label) {
    $stopped = $false
    if (Test-Path $PidFile) {
        $savedPid = (Get-Content $PidFile -ErrorAction SilentlyContinue | Select-Object -First 1).Trim()
        if ($savedPid -match '^\d+$') {
            $proc = Get-Process -Id ([int]$savedPid) -ErrorAction SilentlyContinue
            if ($proc) {
                Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
                Write-Ok "Da dung $Label (PID $($proc.Id))."
                $stopped = $true
            }
        }
        Remove-Item $PidFile -Force -ErrorAction SilentlyContinue
    }

    $conns = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        if ($c.OwningProcess -gt 0) {
            $p = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
            if ($p -and $p.ProcessName -notmatch "com\.docker|vpnkit|wsl") {
                Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
                Write-Ok "Da dung tien trinh $($p.ProcessName) (PID $($p.Id)) tren cong $Port."
                $stopped = $true
            }
        }
    }
    if (-not $stopped) {
        Write-Info "$Label khong dang chay."
    }
}

function Invoke-BuildAll {
    Load-LocalEnv
    $pyBase = Find-PythonExe
    $mvnCmd = Find-MavenCmd

    Write-Info "=== 1/3: Cai dat / cap nhat thu vien AI Service (Python venv) ==="
    if (-not (Test-Path $AiPython)) {
        Write-Info "Dang tao virtual environment tai $AiVenvDir ..."
        & $pyBase -m venv $AiVenvDir
        if ($LASTEXITCODE -ne 0) { throw "Tao Python venv that bai." }
    }
    & $AiPython -m pip install --no-cache-dir --upgrade pip --quiet
    & $AiPip install --no-cache-dir -r (Join-Path $AiDir "requirements.txt")
    if ($LASTEXITCODE -ne 0) { throw "Cai dat thu vien Python that bai." }
    Write-Ok "Thu vien AI Service da san sang."

    Write-Info "=== 2/3: Kiem tra / huan luyen mo hinh AI ==="
    Push-Location $AiDir
    try {
        if (-not (Test-Path $AiModel)) {
            & $AiPython train.py
            if ($LASTEXITCODE -ne 0) { throw "Huan luyen mo hinh AI that bai." }
        }
        Write-Ok "Mo hinh AI san sang tai $AiModel."
    } finally {
        Pop-Location
    }

    Write-Info "=== 3/3: Build lai thu vien & dong goi Backend Spring Boot JAR ==="
    Write-Info "Dung Maven: $mvnCmd"
    Push-Location $BackendDir
    try {
        & $mvnCmd -B clean package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "Maven build backend that bai." }
    } finally {
        Pop-Location
    }
    if (-not (Test-Path $BackendJar)) {
        throw "Khong tim thay file JAR sau khi build: $BackendJar"
    }
    Write-Ok "Build Backend JAR thanh cong: $BackendJar"
}

function Invoke-Tests {
    $mvnCmd = Find-MavenCmd
    Write-Info "Dang chay JUnit 5 tests voi Maven ($mvnCmd)..."
    Push-Location $BackendDir
    try {
        & $mvnCmd -B test
        if ($LASTEXITCODE -ne 0) { throw "Unit tests that bai." }
    } finally {
        Pop-Location
    }
    Write-Ok "Toan bo unit tests da pass!"
}

function Invoke-Down {
    Load-LocalEnv
    $appPort = [int]($env:APP_PORT); if ($appPort -le 0) { $appPort = 8080 }
    $aiPort  = [int]($env:AI_PORT);  if ($aiPort -le 0)  { $aiPort = 8000 }
    Stop-ProcessByPidOrPort $BackendPidFile $appPort "Backend (Spring Boot)"
    Stop-ProcessByPidOrPort $AiPidFile      $aiPort  "AI Service (FastAPI)"
}

function Invoke-Up {
    Load-LocalEnv
    $appPort = [int]($env:APP_PORT); if ($appPort -le 0) { $appPort = 8080 }
    $aiPort  = [int]($env:AI_PORT);  if ($aiPort -le 0)  { $aiPort = 8000 }

    Stop-SamDockerContainers
    Ensure-SqlServerRunning

    if (-not (Test-Path $AiPython) -or -not (Test-Path $AiModel) -or -not (Test-Path $BackendJar)) {
        Write-Info "Phat hien thieu moi truong venv/model/JAR -> tu dong chay build..."
        Invoke-BuildAll
    }

    # Stop any previous local instances cleanly
    Stop-ProcessByPidOrPort $BackendPidFile $appPort "Backend (Spring Boot)"
    Stop-ProcessByPidOrPort $AiPidFile      $aiPort  "AI Service (FastAPI)"

    # Ensure upload folder exists
    $uploadDir = Join-Path $RootDir "backend\uploads"
    New-Item -ItemType Directory -Force -Path $uploadDir | Out-Null

    # Start AI Service natively
    Write-Info "Dang khoi dong AI Service (FastAPI) tai http://localhost:$aiPort ..."
    $aiOut = Join-Path $LogsDir "ai-service.out.log"
    $aiErr = Join-Path $LogsDir "ai-service.err.log"
    $aiProc = Start-Process -FilePath $AiPython `
        -ArgumentList "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1", "--port", "$aiPort" `
        -WorkingDirectory $AiDir `
        -RedirectStandardOutput $aiOut `
        -RedirectStandardError $aiErr `
        -WindowStyle Hidden `
        -PassThru
    Set-Content -Path $AiPidFile -Value $aiProc.Id -Encoding ASCII

    if (-not (Wait-HttpOk "http://localhost:$aiPort/health" 40 "AI Service")) {
        Write-Err "AI Service khong khoi dong kip! Xem log loi:"
        if (Test-Path $aiErr) { Get-Content $aiErr -Tail 40 }
        throw "AI Service startup failed."
    }
    $aiRealPid = (Get-NetTCPConnection -LocalPort $aiPort -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1).OwningProcess
    if ($aiRealPid) { Set-Content -Path $AiPidFile -Value $aiRealPid -Encoding ASCII }

    # Start Spring Boot Backend natively
    Write-Info "Dang khoi dong Backend (Spring Boot) tai http://localhost:$appPort ..."
    $beOut = Join-Path $LogsDir "backend.out.log"
    $beErr = Join-Path $LogsDir "backend.err.log"
    $env:SERVER_PORT = "$appPort"
    $env:UPLOAD_DIR  = $uploadDir
    $env:LOG_FILE    = (Join-Path $LogsDir "school-asset-manager.log")

    $beProc = Start-Process -FilePath "java" `
        -ArgumentList "-Dfile.encoding=UTF-8", "-Duser.timezone=Asia/Ho_Chi_Minh", "-jar", $BackendJar `
        -WorkingDirectory $RootDir `
        -RedirectStandardOutput $beOut `
        -RedirectStandardError $beErr `
        -WindowStyle Hidden `
        -PassThru
    Set-Content -Path $BackendPidFile -Value $beProc.Id -Encoding ASCII

    if (-not (Wait-HttpOk "http://localhost:$appPort/actuator/health" 75 "Backend Spring Boot")) {
        Write-Err "Backend khong khoi dong kip! Xem log gan nhat:"
        $appLog = Join-Path $LogsDir "school-asset-manager.log"
        if (Test-Path $appLog) { Get-Content $appLog -Tail 50 }
        if (Test-Path $beErr)  { Get-Content $beErr  -Tail 30 }
        throw "Backend startup failed."
    }
    $beRealPid = (Get-NetTCPConnection -LocalPort $appPort -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1).OwningProcess
    if ($beRealPid) { Set-Content -Path $BackendPidFile -Value $beRealPid -Encoding ASCII }

    Write-Host ""
    Write-Ok "He thong da khoi dong NATIVE thanh cong (KHONG CAN DOCKER)!"
    Write-Host "  - Web App:    http://localhost:$appPort/login" -ForegroundColor White
    Write-Host "  - AI Service: http://localhost:$aiPort/health" -ForegroundColor White
    Write-Host "  - Database:   SQL Server cuc bo (localhost:$($env:DB_PORT) / $($env:DB_NAME))" -ForegroundColor White
    Write-Host "  - Logs:       $LogsDir" -ForegroundColor White
    Write-Host ""
    Invoke-Check
}

function Invoke-Status {
    Load-LocalEnv
    $svcName = $env:SQL_SERVICE_NAME; if (-not $svcName) { $svcName = 'MSSQL$MSSQLSERVER01' }
    $appPort = [int]($env:APP_PORT); if ($appPort -le 0) { $appPort = 8080 }
    $aiPort  = [int]($env:AI_PORT);  if ($aiPort -le 0)  { $aiPort = 8000 }

    Write-Host "=== TRANG THAI HE THONG NATIVE (KHONG DOCKER) ===" -ForegroundColor Cyan
    $svc = Get-Service -Name $svcName -ErrorAction SilentlyContinue
    Write-Host ("  SQL Server ({0}): {1}" -f $svcName, $(if ($svc) { $svc.Status } else { "Not Found" }))

    foreach ($item in @(
        @{ Name = "AI Service"; Url = "http://localhost:$aiPort/health"; PidFile = $AiPidFile },
        @{ Name = "Backend App"; Url = "http://localhost:$appPort/actuator/health"; PidFile = $BackendPidFile }
    )) {
        $procId = if (Test-Path $item.PidFile) { (Get-Content $item.PidFile | Select-Object -First 1).Trim() } else { "-" }
        try {
            $r = Invoke-WebRequest -Uri $item.Url -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
            $body = if ($r.Content -is [byte[]]) { [System.Text.Encoding]::UTF8.GetString($r.Content) } else { "$($r.Content)" }
            Write-Host ("  {0,-12}: UP (HTTP {1}, PID={2}) -> {3}" -f $item.Name, $r.StatusCode, $procId, $body) -ForegroundColor Green
        } catch {
            Write-Host ("  {0,-12}: DOWN (PID={1})" -f $item.Name, $procId) -ForegroundColor Red
        }
    }
}

function Invoke-Logs {
    Write-Host "=== TONG HOP LOG HE THONG ($LogsDir) ===" -ForegroundColor Cyan
    $files = @(
        @{ Title = "Backend App Log (school-asset-manager.log)"; Path = (Join-Path $LogsDir "school-asset-manager.log"); Tail = 45 },
        @{ Title = "Backend Stderr (backend.err.log)";           Path = (Join-Path $LogsDir "backend.err.log");          Tail = 25 },
        @{ Title = "AI Service Log (ai-service.out.log)";        Path = (Join-Path $LogsDir "ai-service.out.log");       Tail = 25 },
        @{ Title = "AI Service Err (ai-service.err.log)";        Path = (Join-Path $LogsDir "ai-service.err.log");       Tail = 25 }
    )
    foreach ($f in $files) {
        Write-Host "`n--- $($f.Title) ---" -ForegroundColor Yellow
        if (Test-Path $f.Path) {
            $content = Get-Content $f.Path -Tail $f.Tail -Encoding UTF8 -ErrorAction SilentlyContinue
            if ($content) {
                $content | ForEach-Object { Write-Host $_ }
            } else {
                Write-Host "(trong)" -ForegroundColor DarkGray
            }
        } else {
            Write-Host "(chua co file log)" -ForegroundColor DarkGray
        }
    }
}

function Invoke-Check {
    Load-LocalEnv
    $py = if (Test-Path $AiPython) { $AiPython } else { Find-PythonExe }
    Write-Info "Dang kiem tra toan bo request & quet log loi..."
    & $py (Join-Path $RootDir "scripts\verify_local.py")
    if ($LASTEXITCODE -ne 0) { throw "Kiem tra request/log phat hien loi!" }
}

switch ($Action) {
    "build"       { Invoke-BuildAll }
    "test"        { Invoke-Tests }
    "up"          { Invoke-Up }
    "serve"       {
        Invoke-Up
        Write-Info "Dang giu tien trinh native chay nen (AI :$($env:AI_PORT) + Backend :$($env:APP_PORT)). Nhan Ctrl+C de dung."
        try {
            while ($true) { Start-Sleep -Seconds 5 }
        } finally {
            Invoke-Down
        }
    }
    "down"        { Invoke-Down }
    "restart"     { Invoke-Down; Invoke-Up }
    "rebuild"     { Invoke-Down; Invoke-BuildAll; Invoke-Up }
    "status"      { Invoke-Status }
    "logs"        { Invoke-Logs }
    "logs-follow" {
        $appLog = Join-Path $LogsDir "school-asset-manager.log"
        Write-Info "Dang theo doi truc tiep $appLog (Ctrl+C de dung)..."
        Get-Content $appLog -Wait -Tail 50 -Encoding UTF8
    }
    "check"       { Invoke-Check }
    "stop-docker" { Stop-SamDockerContainers }
}
