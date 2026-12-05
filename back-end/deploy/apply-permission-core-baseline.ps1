param(
    [Parameter(Mandatory = $true)]
    [string]$EnvFile,
    [Parameter(Mandatory = $true)]
    [string]$SqlFile
)

$ErrorActionPreference = "Stop"

$values = @{}
foreach ($line in Get-Content -LiteralPath $EnvFile) {
    if ($line -match "^([A-Za-z_][A-Za-z0-9_]*)=(.*)$") {
        $values[$Matches[1]] = $Matches[2]
    }
}

$database = $values["MYSQL_DATABASE"]
$username = $values["MYSQL_USER"]
$password = $values["MYSQL_PASSWORD"]
if (-not $database -or -not $username -or -not $password) {
    throw "CarGo MySQL settings are incomplete"
}

& docker cp $SqlFile "mysql-container:/tmp/cargo-permission-core-baseline.sql"
if ($LASTEXITCODE -ne 0) {
    throw "Unable to copy the additive permission baseline into MySQL"
}
try {
    & docker exec -e "MYSQL_PWD=$password" mysql-container sh -c "mysql -u'$username' '$database' < /tmp/cargo-permission-core-baseline.sql"
    if ($LASTEXITCODE -ne 0) {
        throw "Unable to apply the additive permission baseline"
    }
    Write-Output "Applied the additive CarGo permission baseline"
} finally {
    & docker exec mysql-container sh -c "rm -f /tmp/cargo-permission-core-baseline.sql" | Out-Null
}
