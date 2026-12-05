# On the Windows source host. Archive stays in the caller's chosen private staging directory.
param(
    [Parameter(Mandatory = $true)][string]$Destination,
    [Parameter(Mandatory = $true)][string]$DataRoot
)
$ErrorActionPreference = 'Stop'
$dataRoot = (Get-Item -LiteralPath $DataRoot).FullName
$volumeRoot = [IO.Path]::GetPathRoot($dataRoot)
if ($volumeRoot -notmatch '^[A-Za-z]:\\$') { throw 'DataRoot must be on a local Windows volume' }
if (Test-Path -LiteralPath $Destination) { throw 'Destination already exists' }
New-Item -ItemType Directory -Path $Destination | Out-Null
$tag = [Guid]::NewGuid().ToString('N')

function Docker([string[]]$Arguments) {
    & docker.exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Docker $($Arguments[0]) failed" }
}
function ContainerEnvironment([string]$Name) {
    $values = @{}
    $metadata = Docker @('inspect', $Name) | ConvertFrom-Json
    foreach ($entry in $metadata.Config.Env) {
        $nameValue = $entry.Split('=', 2)
        $values[$nameValue[0]] = $nameValue[1]
    }
    return $values
}
function Save-ContainerFile([string]$Container, [string]$Path, [string]$Name) {
    Docker @('cp', "${Container}:$Path", (Join-Path $Destination $Name))
    Docker @('exec', $Container, 'rm', '--', $Path)
}

$mysql = ContainerEnvironment 'cargo-mysql-1'
$redis = ContainerEnvironment 'cargo-redis-1'
$rabbit = ContainerEnvironment 'cargo-rabbitmq-1'
$neo4j = ContainerEnvironment 'cargo-neo4j-1'
$minio = ContainerEnvironment 'cargo-minio-1'
$agent = ContainerEnvironment 'cargo-cargo-agent-service-1'
$mysqlPath = "/tmp/cargo-$tag.sql"
Docker @('exec', '-e', "MYSQL_PWD=$($mysql.MYSQL_ROOT_PASSWORD)", 'cargo-mysql-1', 'mysqldump', '-uroot', '--single-transaction', '--skip-lock-tables', '--hex-blob', '--routines', '--events', '--triggers', '--no-tablespaces', '--set-gtid-purged=OFF', "--result-file=$mysqlPath", '--databases', 'cargo')
Save-ContainerFile 'cargo-mysql-1' $mysqlPath 'cargo.sql'

$redisPath = "/tmp/cargo-$tag.rdb"
# redis-cli --rdb streams a replication snapshot without copying a mutable AOF.
$ErrorActionPreference = 'Continue'
& docker.exe exec -e "REDISCLI_AUTH=$($redis.REDIS_PASSWORD)" cargo-redis-1 redis-cli --rdb $redisPath
$result = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($result -ne 0) { throw 'Redis snapshot failed' }
Save-ContainerFile 'cargo-redis-1' $redisPath 'dump.rdb'

$rabbitPath = "/tmp/cargo-$tag.json"
Docker @('exec','cargo-rabbitmq-1','rabbitmqctl','export_definitions',$rabbitPath)
Save-ContainerFile 'cargo-rabbitmq-1' $rabbitPath 'rabbitmq-definitions.json'

$agentDb = $agent.CARGO_AGENT_DATABASE_PATH
if ($agentDb -notmatch '^/app/data/[a-zA-Z0-9._-]+\.db$') { throw 'Unexpected agent database path' }
$backupCode = 'import pathlib,sqlite3,sys; p=pathlib.Path(sys.argv[1]); db=sqlite3.connect(p.as_uri()+"?mode=ro",uri=True); out=sqlite3.connect(sys.argv[2]); db.backup(out); assert out.execute("PRAGMA integrity_check").fetchone()[0]=="ok"; out.close(); db.close()'
# Encode the Python snippet so Windows PowerShell preserves embedded double quotes.
$encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($backupCode))
$command = "exec(__import__('base64').b64decode('$encoded'))"
$agentTemp = "/tmp/cargo-$tag.db"
Docker @('exec','cargo-cargo-agent-service-1','python','-c',$command,$agentDb,$agentTemp)
Save-ContainerFile 'cargo-cargo-agent-service-1' $agentTemp 'cargo-agent.db'
$checkpoint = $agentDb -replace '\.db$', '.checkpoints.db'
& docker.exe exec cargo-cargo-agent-service-1 test -s $checkpoint
if ($LASTEXITCODE -eq 0) {
    Docker @('exec','cargo-cargo-agent-service-1','python','-c',$command,$checkpoint,$agentTemp)
    Save-ContainerFile 'cargo-cargo-agent-service-1' $agentTemp 'cargo-agent.checkpoints.db'
}

$rabbitMetadata = Docker @('inspect','cargo-rabbitmq-1') | ConvertFrom-Json
$secrets = [ordered]@{
    RABBITMQ_DEFAULT_USER = $rabbit.RABBITMQ_DEFAULT_USER
    RABBITMQ_DEFAULT_PASS = $rabbit.RABBITMQ_DEFAULT_PASS
    CARGO_RABBITMQ_HOSTNAME = $rabbitMetadata.Config.Hostname
    NEO4J_PASSWORD = ($neo4j.NEO4J_AUTH -split '/', 2)[1]
    MINIO_ROOT_USER = $minio.MINIO_ROOT_USER
    MINIO_ROOT_PASSWORD = $minio.MINIO_ROOT_PASSWORD
}
# Configuration material is private. Exclude JWT signing keys, LLM keys, and telemetry keys.
$dotenv = foreach ($item in $secrets.GetEnumerator()) {
    if (-not $item.Value -or $item.Value -match "['`r`n]") { throw "Missing or unsupported initializer value: $($item.Key)" }
    "$($item.Key)='$($item.Value)'"
}
[IO.File]::WriteAllLines((Join-Path $Destination 'snapshot.env'), [string[]]$dotenv, [Text.UTF8Encoding]::new($false))

# A host volume shadow copy gives a crash-consistent image of these three bind mounts
# without pausing live containers. MySQL, Redis and SQLite use native backups above.
$shadowResult = Invoke-CimMethod -ClassName Win32_ShadowCopy -MethodName Create -Arguments @{ Volume=$volumeRoot; Context='ClientAccessible' }
if ($shadowResult.ReturnValue -ne 0) { throw "VSS snapshot failed, return value $($shadowResult.ReturnValue)" }
$link = Join-Path $env:TEMP "cargo-shadow-$tag"
try {
    $shadow = Get-CimInstance Win32_ShadowCopy | Where-Object ID -eq $shadowResult.ShadowID
    if (-not $shadow.DeviceObject) { throw 'Could not resolve shadow-copy device' }
    $linkCommand = 'mklink /d "' + $link + '" "' + $shadow.DeviceObject + '\"'
    & cmd.exe /d /c $linkCommand | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not expose temporary shadow-copy path' }
    $shadowRoot = Join-Path $link $dataRoot.Substring($volumeRoot.Length)
    $payload = Join-Path $Destination 'bind-mounts.tar.gz'
    & tar.exe -czf $payload -C $shadowRoot rabbitmq neo4j/data minio
    if ($LASTEXITCODE -ne 0 -or (Get-Item -LiteralPath $payload).Length -eq 0) { throw 'Bind mount archive failed' }
} finally {
    if (Test-Path -LiteralPath $link) { & cmd.exe /d /c ('rmdir "' + $link + '"') | Out-Null }
    Get-CimInstance Win32_ShadowCopy | Where-Object ID -eq $shadowResult.ShadowID | Remove-CimInstance
}
Write-Output 'CARGO_SNAPSHOT_READY'
