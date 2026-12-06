# Compila e inicia o automanager (8080) e os cinco micro-servicos (8081 a 8085) com o mesmo segredo JWT.
# Pressione Enter nesta janela para encerrar todos. Os registros de cada servico ficam na pasta logs.
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if (-not $env:AUTOMANAGER_JWT_SEGREDO) {
    # Segredo aleatorio por execucao: os tokens deixam de valer quando os servicos sao reiniciados.
    $bytes = New-Object byte[] 48
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:AUTOMANAGER_JWT_SEGREDO = [Convert]::ToBase64String($bytes)
}

Write-Host "Compilando..."
& .\mvnw.cmd -q -DskipTests package
if ($LASTEXITCODE -ne 0) { throw "Falha na compilacao" }

New-Item -ItemType Directory -Force -Path logs | Out-Null
$jars = [ordered]@{
    "automanager"      = "automanager\target\automanager-0.0.1-SNAPSHOT.jar"
    "api-clientes"     = "microservicos\api-clientes\target\api-clientes.jar"
    "api-funcionarios" = "microservicos\api-funcionarios\target\api-funcionarios.jar"
    "api-catalogo"     = "microservicos\api-catalogo\target\api-catalogo.jar"
    "api-vendas"       = "microservicos\api-vendas\target\api-vendas.jar"
    "api-veiculos"     = "microservicos\api-veiculos\target\api-veiculos.jar"
}
$processos = @()
foreach ($nome in $jars.Keys) {
    $processos += Start-Process java -ArgumentList "-jar", $jars[$nome] -NoNewWindow -PassThru `
        -RedirectStandardOutput "logs\$nome.log" -RedirectStandardError "logs\$nome-erros.log"
}

Write-Host @"
Servicos iniciando (aguarde alguns segundos):
  automanager       http://localhost:8080   (POST /login)
  api-clientes      http://localhost:8081/empresas/{id}/clientes
  api-funcionarios  http://localhost:8082/empresas/{id}/funcionarios
  api-catalogo      http://localhost:8083/empresas/{id}/catalogo
  api-vendas        http://localhost:8084/empresas/{id}/vendas?inicio=AAAA-MM-DD&fim=AAAA-MM-DD
  api-veiculos      http://localhost:8085/empresas/{id}/veiculos
"@
Read-Host "Pressione Enter para encerrar todos"
$processos | ForEach-Object { if (-not $_.HasExited) { Stop-Process -Id $_.Id -Force } }
