param(
    [Parameter(Mandatory = $true)]
    [string]$ArchiveDirectory
)

$ErrorActionPreference = "Stop"
$archives = @(
    "langfuse-web-4.tar",
    "postgres-17.tar",
    "clickhouse-25.12.tar",
    "redis-7.tar"
)

foreach ($name in $archives) {
    $path = Join-Path $ArchiveDirectory $name
    if (-not (Test-Path -LiteralPath $path)) {
        continue
    }

    $ErrorActionPreference = "Continue"
    & docker load --input $path
    $exitCode = $LASTEXITCODE
    $ErrorActionPreference = "Stop"
    if ($exitCode -ne 0) {
        throw "Unable to load image archive: $name"
    }

    # Archives are temporary transport files and can be removed after Docker
    # confirms that their image content has been imported.
    Remove-Item -LiteralPath $path -Force
    Write-Output "Loaded and removed temporary archive: $name"
}
