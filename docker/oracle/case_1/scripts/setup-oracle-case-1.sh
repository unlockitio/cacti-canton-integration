#!/usr/bin/env bash
set -Eeuo pipefail

CASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO_ROOT="$(cd "${CASE_DIR}/../../.." && pwd)"
EVM_DIR="${REPO_ROOT}/EVM"
GENERATED_DIR="${CASE_DIR}/.generated"
ENV_FILE="${GENERATED_DIR}/oracle-case-1.env"
JSON_FILE="${GENERATED_DIR}/oracle-case-1.json"
HARDHAT_LOG="${GENERATED_DIR}/hardhat-node.log"
HARDHAT_PID_FILE="${GENERATED_DIR}/hardhat-node.pid"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:4010}"
GATEWAY_EXECUTE_URL="${GATEWAY_URL}/api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute"
EVM_RPC_URL="${EVM_RPC_URL:-http://127.0.0.1:8545}"
CHAIN_ID="${CHAIN_ID:-31337}"
NETWORK_NAME="${NETWORK_NAME:-hardhat1}"
SATP_ORACLE_NETWORK_ID="${SATP_ORACLE_NETWORK_ID:-HardhatTestNetwork1}"
SATP_ORACLE_CONTRACT_ARTIFACT_PATH="${SATP_ORACLE_CONTRACT_ARTIFACT_PATH:-/app/EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json}"
ARTIFACT_PATH="../../../EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json"
DEPLOYMENT_DIR="${EVM_DIR}/ignition/deployments/chain-${CHAIN_ID}"
DEPLOYMENT_ARTIFACT="${DEPLOYMENT_DIR}/deployed_addresses.json"
SKIP_TESTS=0
SMOKE=0
FORCE_DEPLOY=0

usage() {
  cat <<'USAGE'
Usage: ./scripts/setup-oracle-case-1.sh [--skip-tests] [--smoke] [--force-deploy]

Sets up Oracle case 1 by preparing the EVM Hardhat project, ensuring a local
receiving ledger on port 8545, starting the SATP Hermes Gateway with Docker
Compose, deploying OracleTestContract, and writing generated runtime config.

Options:
  --skip-tests     Skip `npx hardhat test` after compile.
  --smoke          Run oracle-execute-manual-read-and-write.py after setup.
  --force-deploy   Remove prior local Ignition deployment output before deploy.
  -h, --help       Show this help.
USAGE
}

log() { printf '[oracle-case-1] %s\n' "$*"; }
fail() { printf '[oracle-case-1] ERROR: %s\n' "$*" >&2; exit 1; }

while [[ $# -gt 0 ]]; do
  case "$1" in
    --skip-tests) SKIP_TESTS=1 ;;
    --smoke) SMOKE=1 ;;
    --force-deploy) FORCE_DEPLOY=1 ;;
    -h|--help) usage; exit 0 ;;
    *) fail "Unknown argument: $1" ;;
  esac
  shift
done

require_command() {
  command -v "$1" >/dev/null 2>&1 || fail "Missing required command: $1"
}

run_rpc() {
  curl -fsS -H 'Content-Type: application/json' --data "$1" "${EVM_RPC_URL}" 2>/dev/null
}

rpc_reachable() {
  run_rpc '{"jsonrpc":"2.0","method":"eth_chainId","params":[],"id":1}' >/dev/null
}

wait_for_rpc() {
  local attempts=60
  for ((i=1; i<=attempts; i++)); do
    if rpc_reachable; then
      return 0
    fi
    sleep 1
  done
  return 1
}

wait_for_gateway() {
  local attempts=90
  local host port
  host="$(python3 -c 'from urllib.parse import urlparse; import sys; parsed=urlparse(sys.argv[1]); print(parsed.hostname or "localhost")' "${GATEWAY_URL}")"
  port="$(python3 -c 'from urllib.parse import urlparse; import sys; parsed=urlparse(sys.argv[1]); print(parsed.port or (443 if parsed.scheme == "https" else 80))' "${GATEWAY_URL}")"
  for ((i=1; i<=attempts; i++)); do
    if curl -fsS "${GATEWAY_URL}/api/v1/@hyperledger/cactus-plugin-satp-hermes/openapi.json" >/dev/null 2>&1 || \
       python3 - "${host}" "${port}" <<'PY' >/dev/null 2>&1
import socket
import sys
with socket.create_connection((sys.argv[1], int(sys.argv[2])), timeout=2):
    pass
PY
    then
      return 0
    fi
    sleep 2
  done
  return 1
}

json_get_result() {
  python3 -c 'import json,sys; print(json.load(sys.stdin).get("result", ""))'
}

get_contract_address() {
  if [[ -f "${DEPLOYMENT_ARTIFACT}" ]]; then
    python3 - "${DEPLOYMENT_ARTIFACT}" <<'PY'
import json
import sys
from pathlib import Path
path = Path(sys.argv[1])
data = json.loads(path.read_text())
for key in ("OracleTestContractModule#OracleTestContract", "OracleTestContractModule#oracle", "oracle"):
    value = data.get(key)
    if value:
        print(value)
        raise SystemExit(0)
for value in data.values():
    if isinstance(value, str) and value.startswith("0x") and len(value) == 42:
        print(value)
        raise SystemExit(0)
raise SystemExit(1)
PY
  fi
}

get_deployer() {
  run_rpc '{"jsonrpc":"2.0","method":"eth_accounts","params":[],"id":1}' | python3 -c 'import json,sys; accounts=json.load(sys.stdin).get("result", []); print(accounts[0] if accounts else "")'
}

write_config() {
  local contract_address="$1"
  local deployer="$2"
  local generated_at
  generated_at="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

  cat > "${ENV_FILE}" <<EOF
GATEWAY_URL=${GATEWAY_URL}
GATEWAY_EXECUTE_URL=${GATEWAY_EXECUTE_URL}
EVM_RPC_URL=${EVM_RPC_URL}
CHAIN_ID=${CHAIN_ID}
NETWORK_NAME=${NETWORK_NAME}
ORACLE_CONTRACT_ADDRESS=${contract_address}
ORACLE_CONTRACT_ARTIFACT=${ARTIFACT_PATH}
ORACLE_DEPLOYER=${deployer}
SATP_ORACLE_NETWORK_ID=${SATP_ORACLE_NETWORK_ID}
SATP_ORACLE_CONTRACT_ADDRESS=${contract_address}
SATP_ORACLE_CONTRACT_ARTIFACT_PATH=${SATP_ORACLE_CONTRACT_ARTIFACT_PATH}
GENERATED_AT=${generated_at}
EOF

  python3 - "${JSON_FILE}" "${GATEWAY_URL}" "${GATEWAY_EXECUTE_URL}" "${EVM_RPC_URL}" "${CHAIN_ID}" "${NETWORK_NAME}" "${contract_address}" "${ARTIFACT_PATH}" "${deployer}" "${SATP_ORACLE_NETWORK_ID}" "${SATP_ORACLE_CONTRACT_ARTIFACT_PATH}" "${generated_at}" <<'PY'
import json
import sys
from pathlib import Path
(
    output,
    gateway_url,
    gateway_execute_url,
    evm_rpc_url,
    chain_id,
    network_name,
    contract_address,
    artifact_path,
    deployer,
    satp_oracle_network_id,
    satp_oracle_contract_artifact_path,
    generated_at,
) = sys.argv[1:]
Path(output).write_text(json.dumps({
    "gatewayUrl": gateway_url,
    "gatewayExecuteUrl": gateway_execute_url,
    "evmRpcUrl": evm_rpc_url,
    "chainId": int(chain_id),
    "networkName": network_name,
    "contractAddress": contract_address,
    "artifactPath": artifact_path,
    "deployer": deployer or None,
    "satpOracleNetworkId": satp_oracle_network_id,
    "satpOracleContractAddress": contract_address,
    "satpOracleContractArtifactPath": satp_oracle_contract_artifact_path,
    "generatedAt": generated_at,
}, indent=2) + "\n")
PY
}

require_command docker
if docker compose version >/dev/null 2>&1; then
  DOCKER_COMPOSE=(docker compose)
elif command -v docker-compose >/dev/null 2>&1; then
  DOCKER_COMPOSE=(docker-compose)
else
  fail "Missing required command: docker compose"
fi
require_command node
require_command npm
require_command python3
require_command curl

[[ -d "${EVM_DIR}" ]] || fail "Missing EVM project at ${EVM_DIR}"
[[ -f "${CASE_DIR}/docker-compose.yaml" ]] || fail "Missing docker-compose.yaml in ${CASE_DIR}"
mkdir -p "${GENERATED_DIR}"

log "Preparing EVM dependencies"
if [[ ! -d "${EVM_DIR}/node_modules" ]]; then
  (cd "${EVM_DIR}" && npm install)
else
  log "Reusing existing EVM node_modules"
fi

log "Compiling EVM contracts"
(cd "${EVM_DIR}" && npx hardhat compile)

if [[ "${SKIP_TESTS}" -eq 0 ]]; then
  log "Running EVM tests"
  (cd "${EVM_DIR}" && npx hardhat test)
else
  log "Skipping EVM tests"
fi

if rpc_reachable; then
  log "Reusing reachable Hardhat RPC at ${EVM_RPC_URL}"
else
  log "Starting Hardhat receiving ledger on ${EVM_RPC_URL}"
  (cd "${EVM_DIR}" && nohup npx hardhat node --hostname 0.0.0.0 --port 8545 > "${HARDHAT_LOG}" 2>&1 & echo $! > "${HARDHAT_PID_FILE}")
  wait_for_rpc || fail "Hardhat RPC did not become reachable; see ${HARDHAT_LOG}"
fi

rpc_chain_id_hex="$(run_rpc '{"jsonrpc":"2.0","method":"eth_chainId","params":[],"id":1}' | json_get_result)"
[[ -n "${rpc_chain_id_hex}" ]] || fail "Could not read EVM chain ID"
log "Hardhat RPC chain ID: ${rpc_chain_id_hex}"

log "Starting Gateway with Docker Compose"
(cd "${CASE_DIR}" && "${DOCKER_COMPOSE[@]}" up -d)
wait_for_gateway || fail "Gateway did not become reachable at ${GATEWAY_URL}"

if [[ "${FORCE_DEPLOY}" -eq 1 && -d "${DEPLOYMENT_DIR}" ]]; then
  log "Removing previous local deployment at ignition/deployments/chain-${CHAIN_ID}"
  python3 - "${DEPLOYMENT_DIR}" <<'PY'
import shutil
import sys
from pathlib import Path
path = Path(sys.argv[1])
if "ignition/deployments/chain-" not in path.as_posix():
    raise SystemExit("Refusing to remove unexpected path")
shutil.rmtree(path)
PY
fi

contract_address="$(get_contract_address || true)"
if [[ -n "${contract_address}" && "${FORCE_DEPLOY}" -eq 0 ]]; then
  log "Reusing deployed OracleTestContract at ${contract_address}"
else
  log "Deploying OracleTestContract with Hardhat Ignition"
  (cd "${EVM_DIR}" && npx hardhat ignition deploy ./ignition/modules/OracleTestContract.js --network "${NETWORK_NAME}")
  contract_address="$(get_contract_address || true)"
fi

[[ -n "${contract_address}" ]] || fail "Unable to determine OracleTestContract address from ${DEPLOYMENT_ARTIFACT}"
deployer="$(get_deployer || true)"
write_config "${contract_address}" "${deployer}"
log "Wrote generated config to ${ENV_FILE} and ${JSON_FILE}"

if [[ "${SMOKE}" -eq 1 ]]; then
  log "Running Python smoke demo"
  (cd "${CASE_DIR}" && python3 oracle-execute-manual-read-and-write.py)
fi

log "Setup complete"
log "Gateway: ${GATEWAY_URL}"
log "EVM RPC: ${EVM_RPC_URL}"
log "Contract: ${contract_address}"
