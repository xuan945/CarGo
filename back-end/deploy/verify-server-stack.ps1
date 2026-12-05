param(
    [Parameter(Mandatory = $true)][string]$LangfuseRoot,
    [string]$CargoComposePath = (Join-Path $PSScriptRoot 'compose.server.yaml'),
    [Parameter(Mandatory = $true)][string]$CargoEnvPath,
    [string]$LangfuseHealthUrl = 'http://127.0.0.1:3000'
)

$ErrorActionPreference = "Stop"
$deadline = (Get-Date).AddSeconds(55)
do {
    $agentHealth = & docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' cargo-cargo-agent-service-1 2>$null
    $langfuseWebState = & docker inspect -f '{{.State.Status}}' cargo-langfuse-langfuse-web-1 2>$null
    if ($agentHealth -eq "healthy" -and $langfuseWebState -eq "running") {
        break
    }
    Start-Sleep -Seconds 3
} while ((Get-Date) -lt $deadline)

if ($agentHealth -ne "healthy") {
    throw "Agent did not become healthy (current state: $agentHealth)"
}
if ($langfuseWebState -ne "running") {
    throw "Langfuse Web is not running (current state: $langfuseWebState)"
}

$agentEnvironment = & docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' cargo-cargo-agent-service-1
if (-not ($agentEnvironment | Where-Object { $_ -match '^LANGFUSE_PUBLIC_KEY=.+$' })) {
    throw "Agent does not have a Langfuse public key"
}
if (-not ($agentEnvironment | Where-Object { $_ -match '^LANGFUSE_SECRET_KEY=.+$' })) {
    throw "Agent does not have a Langfuse secret key"
}
$dashscopeConfigured = [bool]($agentEnvironment | Where-Object { $_ -match '^DASHSCOPE_API_KEY=.+$' })
$webSearchEnabled = [bool]($agentEnvironment | Where-Object { $_ -match '^CARGO_WEB_SEARCH_ENABLED=(?i:true|1|yes|on)$' })
$tavilyConfigured = [bool]($agentEnvironment | Where-Object { $_ -match '^TAVILY_API_KEY=.+$' })
$cargoEnv = Get-Content -LiteralPath $CargoEnvPath
$dashscopeEnvFileConfigured = [bool]($cargoEnv | Where-Object { $_ -match '^DASHSCOPE_API_KEY=.+$' })

$response = Invoke-WebRequest -UseBasicParsing -Method Head -Uri $LangfuseHealthUrl -TimeoutSec 15
if ([int]$response.StatusCode -ne 200) {
    throw "Langfuse returned HTTP $([int]$response.StatusCode)"
}

$projectName = (& docker exec cargo-langfuse-postgres-1 psql -U langfuse -d langfuse -tAc "SELECT name FROM projects WHERE id = 'cargo-agent';").Trim()
if ($LASTEXITCODE -ne 0 -or $projectName -ne "CarGo Agent") {
    throw "Langfuse bootstrap project was not found"
}

Write-Output "agent=$agentHealth"
Write-Output "agent-tracing-credentials=present"
Write-Output "dashscope-env-file-configured=$($dashscopeEnvFileConfigured.ToString().ToLowerInvariant())"
Write-Output "dashscope-configured=$($dashscopeConfigured.ToString().ToLowerInvariant())"
Write-Output "web-search-enabled=$($webSearchEnabled.ToString().ToLowerInvariant())"
Write-Output "tavily-configured=$($tavilyConfigured.ToString().ToLowerInvariant())"
Write-Output "langfuse-web=$langfuseWebState"
Write-Output "langfuse-http=$([int]$response.StatusCode)"
Write-Output "langfuse-project=$projectName"

& docker compose -f (Join-Path $LangfuseRoot "docker-compose.yml") --project-directory $LangfuseRoot ps
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}
& docker compose --env-file $CargoEnvPath -f $CargoComposePath -p cargo ps
exit $LASTEXITCODE
