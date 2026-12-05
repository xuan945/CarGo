param(
    [Parameter(Mandatory = $true)][string]$ToolRoot
)

$ErrorActionPreference = "Stop"
$images = [ordered]@{
    "docker.langfuse.com/langfuse/langfuse-worker:4" = @{ Archive = "langfuse-worker-4.tar"; Source = "m.daocloud.io/docker.io/langfuse/langfuse-worker:4" }
    "docker.langfuse.com/langfuse/langfuse:4" = @{ Archive = "langfuse-web-4.tar"; Source = "m.daocloud.io/docker.io/langfuse/langfuse:4" }
    "postgres:17" = @{ Archive = "postgres-17.tar"; Source = "m.daocloud.io/docker.io/library/postgres:17" }
    "clickhouse/clickhouse-server:25.12" = @{ Archive = "clickhouse-25.12.tar"; Source = "m.daocloud.io/docker.io/clickhouse/clickhouse-server:25.12" }
    "redis:7" = @{ Archive = "redis-7.tar"; Source = "m.daocloud.io/docker.io/library/redis:7" }
}

New-Item -ItemType Directory -Force -Path $ToolRoot | Out-Null
$missing = [ordered]@{}
foreach ($entry in $images.GetEnumerator()) {
    & cmd.exe /c "docker image inspect `"$($entry.Key)`" >nul 2>nul"
    if ($LASTEXITCODE -eq 0) {
        Write-Output "Image already exists: $($entry.Key)"
        Remove-Item -LiteralPath (Join-Path $ToolRoot $entry.Value.Archive) -Force -ErrorAction SilentlyContinue
    } else {
        Remove-Item -LiteralPath (Join-Path $ToolRoot $entry.Value.Archive) -Force -ErrorAction SilentlyContinue
        $missing[$entry.Key] = $entry.Value
    }
}
if ($missing.Count -eq 0) {
    exit 0
}

$scriptPath = Join-Path $ToolRoot "pull-images.sh"
$lines = @(
    "#!/bin/sh",
    "set -eu",
    "apt-get update",
    "apt-get install --no-install-recommends -y ca-certificates skopeo"
)
foreach ($entry in $missing.GetEnumerator()) {
    $lines += "skopeo copy --override-os linux --override-arch amd64 docker://$($entry.Value.Source) docker-archive:/out/$($entry.Value.Archive):$($entry.Key)"
}
[IO.File]::WriteAllText($scriptPath, (($lines -join "`n") + "`n"), [Text.UTF8Encoding]::new($false))

try {
    # This helper only mounts the CarGo output directory. It does not mount the
    # Docker socket and cannot control the host daemon.
    $ErrorActionPreference = "Continue"
    & docker run --rm --name cargo-public-image-fetch -v "${ToolRoot}:/out" maven:3.9-eclipse-temurin-17 sh /out/pull-images.sh
    $fetchExitCode = $LASTEXITCODE
    $ErrorActionPreference = "Stop"
    if ($fetchExitCode -ne 0) {
        throw "The isolated public-image fetch container failed"
    }

    foreach ($entry in $missing.GetEnumerator()) {
        $archive = Join-Path $ToolRoot $entry.Value.Archive
        $ErrorActionPreference = "Continue"
        & docker load --input $archive
        $loadExitCode = $LASTEXITCODE
        $ErrorActionPreference = "Stop"
        if ($loadExitCode -ne 0) {
            throw "Unable to load image: $($entry.Key)"
        }
        Remove-Item -LiteralPath $archive -Force
    }
} finally {
    Remove-Item -LiteralPath $scriptPath -Force -ErrorAction SilentlyContinue
}
