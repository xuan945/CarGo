# Validate a copied release bundle on a Docker host with a disposable MySQL container.
param([string]$Directory = 'C:\Windows\Temp\cargo-release-config-check')
$ErrorActionPreference = 'Stop'
$env:MYSQL_PASSWORD = [Guid]::NewGuid().ToString('N')
$env:MYSQL_ROOT_PASSWORD = [Guid]::NewGuid().ToString('N')
$env:REDIS_PASSWORD = [Guid]::NewGuid().ToString('N')
$env:RABBITMQ_DEFAULT_PASS = [Guid]::NewGuid().ToString('N')
$env:CARGO_AUTH_JWT_SECRET = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
$env:CARGO_INTERNAL_TOKEN = [Guid]::NewGuid().ToString('N')
$env:NEO4J_PASSWORD = [Guid]::NewGuid().ToString('N')
$env:MINIO_ROOT_PASSWORD = [Guid]::NewGuid().ToString('N')
docker compose -f (Join-Path $Directory 'compose.yaml') config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose config invalid' }
Write-Output 'COMPOSE_CONFIG_OK'
$nginxName = 'cargo-release-nginxcheck-' + [Guid]::NewGuid().ToString('N').Substring(0,10)
docker create --name $nginxName --network none nginx:1.27-alpine nginx -t | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not create Nginx verifier' }
try {
    docker cp (Join-Path $Directory 'nginx.conf') "${nginxName}:/etc/nginx/conf.d/default.conf"
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy Nginx config' }
    $ErrorActionPreference = 'Continue'
    docker start -a $nginxName
    $nginxExit = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($nginxExit -ne 0) { throw 'Nginx config invalid' }
} finally {
    docker rm $nginxName | Out-Null
}
Write-Output 'NGINX_CONFIG_OK'

$name = 'cargo-release-dbcheck-' + [Guid]::NewGuid().ToString('N').Substring(0,10)
try {
    $ErrorActionPreference = 'Continue'
    docker run -d --name $name --network none --tmpfs /var/lib/mysql:rw,size=512m -e MYSQL_ROOT_PASSWORD -e MYSQL_DATABASE=cargo mysql:8.4 | Out-Null
    $runExit = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($runExit -ne 0) { throw 'Disposable MySQL did not start' }
    $ready = $false
    for ($attempt = 0; $attempt -lt 35; $attempt++) {
        docker exec $name mysqladmin ping -h 127.0.0.1 --silent | Out-Null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Disposable MySQL did not become ready' }
    foreach ($file in @('cargo.sql','fresh.sql')) {
        $hostFile = Join-Path $Directory $file
        if (-not (Test-Path -LiteralPath $hostFile)) { continue }
        docker cp $hostFile "${name}:/tmp/$file"
        if ($LASTEXITCODE -ne 0) { throw 'Could not copy SQL file' }
        if ($file -eq 'fresh.sql') {
            # Reset only the disposable verifier database before validating the clean install.
            docker exec $name sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot -e "DROP DATABASE cargo; CREATE DATABASE cargo CHARACTER SET utf8mb4;"'
            if ($LASTEXITCODE -ne 0) { throw 'Could not initialize disposable schema' }
        }
        $command = 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; mysql -uroot cargo < /tmp/' + $file
        docker exec $name sh -c $command
        if ($LASTEXITCODE -ne 0) { throw "SQL verification failed: $file" }
        Write-Output "MYSQL_IMPORT_OK=$file"
    }
} finally {
    docker rm -f $name | Out-Null
}
