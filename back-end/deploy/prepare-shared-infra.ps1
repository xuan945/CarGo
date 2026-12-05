param(
    [Parameter(Mandatory = $true)]
    [string]$EnvFile
)

$ErrorActionPreference = "Stop"

function Get-ContainerEnvironment([string]$ContainerName) {
    $inspection = (& docker inspect $ContainerName | ConvertFrom-Json)[0]
    $values = @{}
    foreach ($line in $inspection.Config.Env) {
        $parts = $line -split "=", 2
        if ($parts.Count -eq 2) {
            $values[$parts[0]] = $parts[1]
        }
    }
    return @{ Values = $values; Inspection = $inspection }
}

function Get-DotEnv([string]$Path) {
    $values = @{}
    foreach ($line in Get-Content -LiteralPath $Path) {
        if ($line -match "^([A-Za-z_][A-Za-z0-9_]*)=(.*)$") {
            $values[$Matches[1]] = $Matches[2]
        }
    }
    return $values
}

function Set-DotEnvValue([string]$Path, [string]$Name, [string]$Value) {
    $lines = @(Get-Content -LiteralPath $Path)
    $found = $false
    $updated = foreach ($line in $lines) {
        if ($line -match "^$([Regex]::Escape($Name))=") {
            $found = $true
            "$Name=$Value"
        } else {
            $line
        }
    }
    if (-not $found) {
        $updated += "$Name=$Value"
    }
    Set-Content -LiteralPath $Path -Value $updated -Encoding UTF8
}

if (-not (Test-Path -LiteralPath $EnvFile)) {
    throw "Environment file not found: $EnvFile"
}

$cargoEnv = Get-DotEnv $EnvFile
$mysql = Get-ContainerEnvironment "mysql-container"
$redis = Get-ContainerEnvironment "redis-container"
$neo4j = Get-ContainerEnvironment "neo4j-container"

# Keep a dedicated CarGo database/user in the shared MySQL instance. Existing
# schemas belonging to the management system are not modified.
$database = $cargoEnv["MYSQL_DATABASE"]
$username = $cargoEnv["MYSQL_USER"]
$password = $cargoEnv["MYSQL_PASSWORD"]
$rootPassword = $mysql.Values["MYSQL_ROOT_PASSWORD"]
if (-not $database -or -not $username -or -not $password -or -not $rootPassword) {
    throw "MySQL credentials required for provisioning are missing"
}
$safeDatabase = $database -replace "[^A-Za-z0-9_]", ""
$safeUsername = $username.Replace("'", "''")
$safePassword = $password.Replace("'", "''")
$sql = "CREATE DATABASE IF NOT EXISTS ``$safeDatabase`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; " +
       "CREATE USER IF NOT EXISTS '$safeUsername'@'%' IDENTIFIED BY '$safePassword'; " +
       "ALTER USER '$safeUsername'@'%' IDENTIFIED BY '$safePassword'; " +
       "GRANT ALL PRIVILEGES ON ``$safeDatabase``.* TO '$safeUsername'@'%'; FLUSH PRIVILEGES;"
& docker exec -e "MYSQL_PWD=$rootPassword" mysql-container mysql -uroot -e $sql
if ($LASTEXITCODE -ne 0) {
    throw "Failed to provision the CarGo MySQL database/user"
}
Write-Output "Provisioned the dedicated CarGo MySQL database and user"

# Redis has one server-wide password. Read it from the existing container
# configuration and align only CarGo's deployment environment.
$redisPassword = $redis.Values["REDIS_PASSWORD"]
if (-not $redisPassword) {
    $command = @($redis.Inspection.Config.Cmd)
    $passwordIndex = [Array]::IndexOf($command, "--requirepass")
    if ($passwordIndex -ge 0 -and ($passwordIndex + 1) -lt $command.Count) {
        $redisPassword = $command[$passwordIndex + 1]
    }
}
if ($redisPassword) {
    Set-DotEnvValue $EnvFile "REDIS_PASSWORD" $redisPassword
    Write-Output "Aligned CarGo with the shared Redis authentication"
}

# RabbitMQ supports a dedicated CarGo user, so no other application credential
# needs to change.
$rabbitUser = $cargoEnv["RABBITMQ_DEFAULT_USER"]
$rabbitPassword = $cargoEnv["RABBITMQ_DEFAULT_PASS"]
$rabbitUsers = & docker exec rabbitmq-container rabbitmqctl list_users --silent
if ($rabbitUsers -notmatch "(?m)^$([Regex]::Escape($rabbitUser))\s") {
    & docker exec rabbitmq-container rabbitmqctl add_user $rabbitUser $rabbitPassword | Out-Null
}
& docker exec rabbitmq-container rabbitmqctl change_password $rabbitUser $rabbitPassword | Out-Null
& docker exec rabbitmq-container rabbitmqctl set_permissions -p / $rabbitUser ".*" ".*" ".*" | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw "Failed to provision the CarGo RabbitMQ user"
}
Write-Output "Provisioned the dedicated CarGo RabbitMQ user"

# NEO4J_AUTH uses the form user/password. Spring expects only the password.
$neo4jAuth = $neo4j.Values["NEO4J_AUTH"]
if ($neo4jAuth -and $neo4jAuth.Contains("/")) {
    $neo4jPassword = ($neo4jAuth -split "/", 2)[1]
    Set-DotEnvValue $EnvFile "NEO4J_AUTH" $neo4jPassword
    Write-Output "Aligned CarGo with the shared Neo4j authentication"
}
