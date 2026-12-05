param(
    [Parameter(Mandatory = $true)]
    [string]$SqlDirectory,
    [Parameter(Mandatory = $true)]
    [string]$BackupDirectory
)

# 只面向已核验的共享 MySQL cargo 库；不输出数据库口令
$ErrorActionPreference = 'Stop'
$container = 'mysql-container'
$database = 'cargo'
$metadata = docker inspect $container | ConvertFrom-Json
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the expected MySQL container' }
$password = ($metadata.Config.Env | Where-Object { $_ -like 'MYSQL_ROOT_PASSWORD=*' }) -replace '^MYSQL_ROOT_PASSWORD=', ''
if (-not $password) { throw 'MySQL credential is unavailable' }

function Read-Scalar([string]$Query) {
    $result = docker exec -e "MYSQL_PWD=$password" $container mysql -uroot --batch --skip-column-names $database -e $Query
    if ($LASTEXITCODE -ne 0) { throw 'Database preflight query failed' }
    return "$result".Trim()
}

# 拒绝覆盖其他账号、异常平台租户或已有旧版 ABAC 结构
if ((Read-Scalar "SELECT COUNT(*) FROM user_account WHERE id=1 AND username='admin' AND status='ACTIVE' AND deleted_at IS NULL") -ne '1') {
    throw 'Expected active administrator ID 1 was not found'
}
if ((Read-Scalar "SELECT COUNT(*) FROM tenant WHERE tenant_code='platform-overview' AND (tenant_type<>'PLATFORM_OVERVIEW' OR status<>'ACTIVE' OR deleted_at IS NOT NULL)") -ne '0') {
    throw 'Existing platform tenant requires manual review'
}
if ((Read-Scalar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='cargo' AND ((table_name='abac_row_rule' AND column_name='scope_type') OR (table_name='permission_abac_field' AND column_name='sensitive_flag'))") -ne '0') {
    throw 'Legacy ABAC tables require a separately reviewed migration'
}

# 备份在写入前完成，保存在宿主机；不会导出到聊天或覆盖已有备份
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$backupName = "cargo-before-platform-bootstrap-$stamp.sql"
$containerBackup = "/tmp/$backupName"
New-Item -ItemType Directory -Force -Path $BackupDirectory | Out-Null
docker exec -e "MYSQL_PWD=$password" $container mysqldump -uroot --single-transaction --routines --triggers --events --databases $database "--result-file=$containerBackup"
if ($LASTEXITCODE -ne 0) { throw 'Database backup failed; no changes made' }
$backupPath = Join-Path $BackupDirectory $backupName
docker cp "${container}:$containerBackup" $backupPath
if ($LASTEXITCODE -ne 0 -or (Get-Item $backupPath).Length -eq 0) {
    throw 'Host backup verification failed; no changes made'
}
Write-Output "BACKUP=$backupPath"

# SQL 文件经 docker cp 保持 UTF-8 字节不变，避免 PowerShell 管道损坏中文
foreach ($fileName in @('platform-permission-baseline.sql', 'bootstrap-platform-admin.sql')) {
    $source = Join-Path $SqlDirectory $fileName
    $target = "/tmp/cargo-$stamp-$fileName"
    docker cp $source "${container}:$target"
    if ($LASTEXITCODE -ne 0) { throw "Could not copy $fileName" }
    docker exec -e "MYSQL_PWD=$password" $container sh -c "mysql -uroot --default-character-set=utf8mb4 $database < '$target'"
    if ($LASTEXITCODE -ne 0) { throw "Bootstrap stopped at $fileName; backup is $backupPath" }
}
Write-Output 'Platform administrator initialization completed'
