#!/usr/bin/env bash
# Compila e inicia o automanager (8080) e os cinco micro-servicos (8081 a 8085) com o mesmo segredo JWT.
# Ctrl+C encerra todos. Os registros de cada servico ficam na pasta logs.
set -euo pipefail
cd "$(dirname "$0")"

if [ -z "${AUTOMANAGER_JWT_SEGREDO:-}" ]; then
  # Segredo aleatorio por execucao: os tokens deixam de valer quando os servicos sao reiniciados.
  AUTOMANAGER_JWT_SEGREDO="$(head -c 48 /dev/urandom | base64 | tr -d '\n/+=')"
  export AUTOMANAGER_JWT_SEGREDO
fi

echo "Compilando..."
./mvnw -q -DskipTests package

mkdir -p logs
pids=()
encerrar() { kill "${pids[@]}" 2>/dev/null || true; }
trap encerrar EXIT INT TERM

java -jar automanager/target/automanager-0.0.1-SNAPSHOT.jar > logs/automanager.log 2>&1 &
pids+=($!)
for api in clientes funcionarios catalogo vendas veiculos; do
  java -jar "microservicos/api-$api/target/api-$api.jar" > "logs/api-$api.log" 2>&1 &
  pids+=($!)
done

cat <<'TXT'
Servicos iniciando (aguarde alguns segundos):
  automanager       http://localhost:8080   (POST /login)
  api-clientes      http://localhost:8081/empresas/{id}/clientes
  api-funcionarios  http://localhost:8082/empresas/{id}/funcionarios
  api-catalogo      http://localhost:8083/empresas/{id}/catalogo
  api-vendas        http://localhost:8084/empresas/{id}/vendas?inicio=AAAA-MM-DD&fim=AAAA-MM-DD
  api-veiculos      http://localhost:8085/empresas/{id}/veiculos
Pressione Ctrl+C para encerrar todos.
TXT
wait
