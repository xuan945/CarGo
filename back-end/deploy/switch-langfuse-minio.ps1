param(
    [Parameter(Mandatory = $true)]
    [string]$ComposeFile,
    [string]$ClickHouseDataDir,
    [string]$ClickHouseLogDir
)

$ErrorActionPreference = "Stop"
$content = [IO.File]::ReadAllText($ComposeFile)
$updated = $content.Replace(
    "image: cgr.dev/chainguard/minio",
    "image: minio/minio:latest"
)
if ($updated -eq $content -and $content -notmatch "image:\s+minio/minio:latest") {
    throw "Expected Langfuse MinIO image declaration was not found"
}

# Langfuse defaults this flag to true internally, while its official single-node
# Compose explicitly disables cluster DDL so ClickHouse does not require Keeper.
if ($updated -notmatch "(?m)^\s+CLICKHOUSE_CLUSTER_ENABLED:") {
    $clickhousePasswordLine = '      CLICKHOUSE_PASSWORD: ${CLICKHOUSE_PASSWORD}'
    $lineIndex = $updated.IndexOf($clickhousePasswordLine)
    if ($lineIndex -lt 0) {
        throw "Langfuse ClickHouse environment anchor was not found"
    }
    $insertAt = $lineIndex + $clickhousePasswordLine.Length
    $updated = $updated.Insert(
        $insertAt,
        ([Environment]::NewLine + '      CLICKHOUSE_CLUSTER_ENABLED: "false"')
    )
}

# ClickHouse performs atomic directory renames that are unreliable on Docker
# Desktop's Windows bind mounts. Named volumes provide the Linux filesystem
# semantics used by the official Langfuse Compose. Existing host data is left
# untouched, so this switch remains reversible.
if ($ClickHouseDataDir) {
    $dataMount = $ClickHouseDataDir.Replace('\', '/') + ':/var/lib/clickhouse'
    $updated = $updated.Replace('      - "' + $dataMount + '"', '      - "langfuse_clickhouse_data:/var/lib/clickhouse"')
}
if ($ClickHouseLogDir) {
    $logMount = $ClickHouseLogDir.Replace('\', '/') + ':/var/log/clickhouse-server'
    $updated = $updated.Replace('      - "' + $logMount + '"', '      - "langfuse_clickhouse_logs:/var/log/clickhouse-server"')
}
if ($updated -notmatch "(?m)^volumes:\s*$") {
    $updated = $updated.TrimEnd() + [Environment]::NewLine + [Environment]::NewLine + @'
volumes:
  langfuse_clickhouse_data:
  langfuse_clickhouse_logs:
'@
}
[IO.File]::WriteAllText($ComposeFile, $updated, [Text.UTF8Encoding]::new($false))
Write-Output "Langfuse uses existing MinIO, single-node ClickHouse, and named ClickHouse volumes"
