# Runs the whole application locally: Spring Boot services on embedded Tomcat (Maven), and the Angular dev server.
# Requires: JDK 17, Maven (on PATH or set PG_MVN), Node 22, local MongoDB as replica set rs0 with the schema applied,
# and Docker containers for Kafka (9092), Redis (6379), Eureka (8761) and MailHog (1025).
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root "backend"
$logs = Join-Path $root "logs"
New-Item -ItemType Directory -Force $logs | Out-Null

$mvn = if ($env:PG_MVN) { $env:PG_MVN } elseif (Get-Command mvn -ErrorAction SilentlyContinue) { "mvn" } else { throw "Maven not found. Put mvn on PATH or set PG_MVN." }
if (-not (Test-Path "$env:JAVA_HOME\bin\java.exe")) { $env:JAVA_HOME = "C:\Program Files\Java\jdk-17" }
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# Secrets come from infra/.env (git-ignored), never from this file.
$dotenv = @{}
$envFile = Join-Path $root "infra\.env"
if (-not (Test-Path $envFile)) { throw "infra\.env is missing. Copy infra\.env.example and fill in the values." }
Get-Content $envFile | ForEach-Object { if ($_ -match '^\s*([A-Z_]+)=(.*)$') { $dotenv[$matches[1]] = $matches[2] } }
foreach ($required in "EUREKA_PASSWORD", "BOOTSTRAP_ADMIN_EMAIL", "BOOTSTRAP_ADMIN_PASSWORD") {
  if (-not $dotenv[$required]) { throw "$required is not set in infra\.env." }
}

$keys = "file:" + ((Join-Path $root "infra\secrets\jwt") -replace '\\', '/')
$common = @{
  JWT_ISSUER = "pg-management-auth"
  JWT_PUBLIC_KEY_LOCATION = "$keys/public.pem"
  KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
  EUREKA_HOST = "localhost"
  EUREKA_USERNAME = "eureka"
  EUREKA_PASSWORD = $dotenv["EUREKA_PASSWORD"]
  REDIS_HOST = "localhost"
  EUREKA_INSTANCE_PREFER_IP_ADDRESS = "true"
  EUREKA_INSTANCE_IP_ADDRESS = "127.0.0.1"
}
$services = @(
  @{ dir = "auth-service";          port = 8081; db = "auth_db";          mongoVar = "AUTH_MONGO_URI";          extra = @{ JWT_PRIVATE_KEY_LOCATION = "$keys/private.pem"; BOOTSTRAP_ADMIN_EMAIL = $dotenv["BOOTSTRAP_ADMIN_EMAIL"]; BOOTSTRAP_ADMIN_PASSWORD = $dotenv["BOOTSTRAP_ADMIN_PASSWORD"] } },
  @{ dir = "resident-service";      port = 8082; db = "resident_db";      mongoVar = "RESIDENT_MONGO_URI";      extra = @{} },
  @{ dir = "room-service";          port = 8083; db = "room_db";          mongoVar = "ROOM_MONGO_URI";          extra = @{} },
  @{ dir = "attendance-service";    port = 8084; db = "attendance_db";    mongoVar = "ATTENDANCE_MONGO_URI";    extra = @{} },
  @{ dir = "payment-service";       port = 8085; db = "payment_db";       mongoVar = "PAYMENT_MONGO_URI";       extra = @{} },
  @{ dir = "housekeeping-service";  port = 8086; db = "housekeeping_db";  mongoVar = "HOUSEKEEPING_MONGO_URI";  extra = @{} },
  @{ dir = "workorder-service";     port = 8087; db = "workorder_db";     mongoVar = "WORKORDER_MONGO_URI";     extra = @{} },
  @{ dir = "staff-service";         port = 8088; db = "staff_db";         mongoVar = "STAFF_MONGO_URI";         extra = @{} },
  @{ dir = "notification-service";  port = 8089; db = "notification_db";  mongoVar = "NOTIFICATION_MONGO_URI";  extra = @{ MAIL_HOST = "localhost"; MAIL_PORT = "1025"; NOTIFICATION_OPS_RECIPIENT = "ops@pg.local" } }
)
# The gateway uses 8180 locally; 8080 is often taken on Windows. The frontend calls 8180.
$gateway = @{ dir = "api-gateway"; port = 8180; extra = @{} }

# 1. Shared module into the local Maven repository, so each service can resolve pg-common.
Write-Host "Installing pg-common..."
Push-Location $backend
& $mvn -B -q -N install; if ($LASTEXITCODE -ne 0) { throw "parent pom install failed" }; & $mvn -B -q install -DskipTests -pl common
if ($LASTEXITCODE -ne 0) { throw "pg-common build failed" }
Pop-Location

function Start-Service-Local($svc) {
  $name = $svc.dir
  $vars = @{}
  foreach ($k in $common.Keys) { $vars[$k] = $common[$k] }
  foreach ($k in $svc.extra.Keys) { $vars[$k] = $svc.extra[$k] }
  $vars["SERVER_PORT"] = "$($svc.port)"
  if ($svc.db) { $vars[$svc.mongoVar] = "mongodb://127.0.0.1:27017/$($svc.db)?replicaSet=rs0&directConnection=true" }
  $cmd = ($vars.GetEnumerator() | ForEach-Object { "`$env:$($_.Key)='$($_.Value)'" }) -join '; '
  $script = "$cmd; Set-Location '$(Join-Path $backend $name)'; & '$mvn' -B spring-boot:run *>&1 | Tee-Object -FilePath '$(Join-Path $logs "$name.log")'"
  Start-Process powershell -ArgumentList "-NoProfile", "-Command", $script -WindowStyle Minimized | Out-Null
  Write-Host ("started {0} on {1}" -f $name, $svc.port)
}

# 2. Backend services, each on its own embedded Tomcat.
foreach ($svc in $services) { Start-Service-Local $svc }
Start-Service-Local $gateway

# 3. Angular dev server on 4200.
$frontend = Join-Path $root "frontend"
Start-Process powershell -ArgumentList "-NoProfile", "-Command", "Set-Location '$frontend'; npx ng serve --port 4200 *>&1 | Tee-Object -FilePath '$(Join-Path $logs "frontend.log")'" -WindowStyle Minimized | Out-Null
Write-Host "frontend starting on 4200"
Write-Host ""
Write-Host "Login page: http://localhost:4200/login"
Write-Host "Gateway:    http://localhost:8180  (services take 1-3 minutes to become ready; logs in .\logs)"


