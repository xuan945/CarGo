param(
    [Parameter(Mandatory = $true)][string]$LangfuseRoot,
    [Parameter(Mandatory = $true)][string]$CargoEnvPath,
    [string]$LangfuseBaseUrl = 'http://host.docker.internal:3000'
)

$ErrorActionPreference = "Stop"
$langfuseEnvPath = Join-Path $LangfuseRoot ".env"
$langfuseComposePath = Join-Path $LangfuseRoot "docker-compose.yml"

function Get-DotEnvValue {
    param([string]$Path, [string]$Name)

    if (-not (Test-Path -LiteralPath $Path)) {
        return ""
    }
    $match = Get-Content -LiteralPath $Path | Where-Object { $_ -match "^\s*$([Regex]::Escape($Name))=" } | Select-Object -Last 1
    if (-not $match) {
        return ""
    }
    return ($match -split "=", 2)[1].Trim()
}

function Set-DotEnvValue {
    param([string]$Path, [string]$Name, [string]$Value)

    $lines = [Collections.Generic.List[string]]::new()
    if (Test-Path -LiteralPath $Path) {
        foreach ($line in Get-Content -LiteralPath $Path) {
            $lines.Add($line)
        }
    }

    $updated = $false
    for ($index = 0; $index -lt $lines.Count; $index++) {
        if ($lines[$index] -match "^\s*$([Regex]::Escape($Name))=") {
            $lines[$index] = "$Name=$Value"
            $updated = $true
        }
    }
    if (-not $updated) {
        $lines.Add("$Name=$Value")
    }
    [IO.File]::WriteAllLines($Path, $lines, [Text.UTF8Encoding]::new($false))
}

function New-LangfuseKey {
    param([string]$Prefix)
    $randomPart = [Guid]::NewGuid().ToString("N") + [Guid]::NewGuid().ToString("N")
    return "$Prefix$randomPart"
}

foreach ($requiredPath in @($langfuseEnvPath, $langfuseComposePath, $CargoEnvPath)) {
    if (-not (Test-Path -LiteralPath $requiredPath)) {
        throw "Required deployment file does not exist: $requiredPath"
    }
}

$publicKey = Get-DotEnvValue -Path $langfuseEnvPath -Name "LANGFUSE_INIT_PROJECT_PUBLIC_KEY"
$secretKey = Get-DotEnvValue -Path $langfuseEnvPath -Name "LANGFUSE_INIT_PROJECT_SECRET_KEY"
if ([string]::IsNullOrWhiteSpace($publicKey)) {
    $publicKey = New-LangfuseKey -Prefix "pk-lf-"
}
if ([string]::IsNullOrWhiteSpace($secretKey)) {
    $secretKey = New-LangfuseKey -Prefix "sk-lf-"
}

$langfuseValues = [ordered]@{
    LANGFUSE_INIT_ORG_ID = "cargo"
    LANGFUSE_INIT_ORG_NAME = "CarGo"
    LANGFUSE_INIT_PROJECT_ID = "cargo-agent"
    LANGFUSE_INIT_PROJECT_NAME = "CarGo Agent"
    LANGFUSE_INIT_PROJECT_PUBLIC_KEY = $publicKey
    LANGFUSE_INIT_PROJECT_SECRET_KEY = $secretKey
}
foreach ($entry in $langfuseValues.GetEnumerator()) {
    Set-DotEnvValue -Path $langfuseEnvPath -Name $entry.Key -Value $entry.Value
}

$compose = Get-Content -LiteralPath $langfuseComposePath -Raw
if ($compose -notmatch "LANGFUSE_INIT_ORG_ID") {
    $needle = '      NEXTAUTH_SECRET: ${NEXTAUTH_SECRET}'
    if (-not $compose.Contains($needle)) {
        throw "Unable to locate langfuse-web environment block in $langfuseComposePath"
    }
    $headlessEnvironment = @'
      NEXTAUTH_SECRET: ${NEXTAUTH_SECRET}
      LANGFUSE_INIT_ORG_ID: ${LANGFUSE_INIT_ORG_ID:-}
      LANGFUSE_INIT_ORG_NAME: ${LANGFUSE_INIT_ORG_NAME:-}
      LANGFUSE_INIT_PROJECT_ID: ${LANGFUSE_INIT_PROJECT_ID:-}
      LANGFUSE_INIT_PROJECT_NAME: ${LANGFUSE_INIT_PROJECT_NAME:-}
      LANGFUSE_INIT_PROJECT_PUBLIC_KEY: ${LANGFUSE_INIT_PROJECT_PUBLIC_KEY:-}
      LANGFUSE_INIT_PROJECT_SECRET_KEY: ${LANGFUSE_INIT_PROJECT_SECRET_KEY:-}
'@
    $compose = $compose.Replace($needle, $headlessEnvironment.TrimEnd("`r", "`n"))
    [IO.File]::WriteAllText($langfuseComposePath, $compose, [Text.UTF8Encoding]::new($false))
}

Set-DotEnvValue -Path $CargoEnvPath -Name "LANGFUSE_PUBLIC_KEY" -Value $publicKey
Set-DotEnvValue -Path $CargoEnvPath -Name "LANGFUSE_SECRET_KEY" -Value $secretKey
Set-DotEnvValue -Path $CargoEnvPath -Name "LANGFUSE_BASE_URL" -Value $LangfuseBaseUrl

Write-Output "Langfuse project bootstrap and Agent tracing configuration are ready."
