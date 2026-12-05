$ErrorActionPreference = 'Stop'
$es = docker inspect elasticsearch | ConvertFrom-Json
$password = ($es.Config.Env | Where-Object { $_ -like 'ELASTIC_PASSWORD=*' }) -replace '^ELASTIC_PASSWORD=', ''
$qdrantImage = docker image inspect qdrant/qdrant:latest | ConvertFrom-Json
Write-Output "QDRANT_STANDALONE_IMAGE_ARCH=$($qdrantImage.Architecture) VERSION_LABEL=$($qdrantImage.Config.Labels.'org.opencontainers.image.version')"
if ($password) {
    # Only the HTTP status is reported, never credentials, document contents or shared index names.
    $status = docker exec elasticsearch curl -sS -u "elastic:$password" -o /dev/null -w '%{http_code}' 'http://127.0.0.1:9200/cargo_vehicle_knowledge'
    Write-Output "CARGO_ELASTICSEARCH_INDEX_STATUS=$status"
} else {
    Write-Output 'ELASTICSEARCH_AUTH_UNAVAILABLE'
}
