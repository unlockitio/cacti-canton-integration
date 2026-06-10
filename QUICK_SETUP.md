# Quick Setup: Canton to EVM Document Transfer

This is the actionable local setup and test guide for the Canton -> backend -> SATP/Cactus gateway -> Hardhat EVM demo. For the conceptual explanation of how the pieces fit together, see `README.md`.

## Prerequisites

- Docker and Docker Compose are installed and running.
- Node.js/npm dependencies for the EVM workspace are available.
- Python 3 is available for helper scripts.
- Run commands from the repository root unless a step explicitly changes directory.

## 1. Start the Hardhat EVM and SATP/Cactus gateway

From the repository root, run:

```bash
docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests
```

Expected setup indicators:

- `Setup complete`
- gateway OAPI URL on `http://localhost:4010`
- Hardhat EVM RPC URL on `http://127.0.0.1:8545`
- deployed `OracleTestContract` address
- generated files:
  - `docker/oracle/case_1/.generated/oracle-case-1.env`
  - `docker/oracle/case_1/.generated/oracle-case-1.json`

Do not edit generated files by hand. Rerun the setup script when you need to redeploy or refresh the generated contract address/config.

## 2. Start Canton and the backend

After the gateway is running, start the root Compose stack from the repository root:

```bash
docker compose -f docker-compose.yaml up -d --no-build
```

If local images are missing or stale, build them:

```bash
COMPOSE_PROGRESS=plain docker compose -f docker-compose.yaml up -d --build
```

The root stack starts these Compose services:

- `canton-sandbox`: in-memory Canton/Daml ledger on Ledger API `6865` and JSON API `7575`
- `nginx-cors`: Canton JSON API proxy on `8080`
- `backend`: Quarkus backend API on `9090`

## 3. Watch startup reconciliation

Watch backend logs until Quarkus starts and startup reconciliation completes:

```bash
docker compose -f docker-compose.yaml logs -f backend
```

Expected backend log messages include:

```text
Document startup reconciliation fetched <n> active contract entries
Processing document CreatedEvent for document id: <document-id>
Submitting document <document-id> to SATP/Cactus gateway <gateway-url> with correlationId <correlation-id>
Document startup reconciliation completed: active=<n> matched=<n> processed=<n>
```

If reconciliation succeeds, the startup-seeded Canton document `doc-001` has been submitted to the gateway and stored in the EVM oracle contract.

## 4. Verify startup document on EVM

From the repository root, read the generated contract address:

```bash
export ORACLE_CONTRACT_ADDRESS=$(python3 - <<'PY'
import json
with open('docker/oracle/case_1/.generated/oracle-case-1.json', encoding='utf-8') as f:
    print(json.load(f)['contractAddress'])
PY
)
```

Open the Hardhat console:

```bash
cd EVM
npx hardhat console --network hardhat1
```

In the Hardhat console, run:

```javascript
const oracle = await ethers.getContractAt("OracleTestContract", process.env.ORACLE_CONTRACT_ADDRESS || "<paste ORACLE_CONTRACT_ADDRESS>");
await oracle.getDocument("doc-001");
```

Expected result: a document record whose `id` is `doc-001`. If the console does not inherit `ORACLE_CONTRACT_ADDRESS`, paste the value printed by the shell command above.

## 5. Create a second Canton document at runtime

Keep the Hardhat EVM, SATP/Cactus gateway, Canton sandbox, and backend running. From the repository root, create the runtime test document through the Canton service:

```bash
docker compose -f docker-compose.yaml exec canton-sandbox dpm script --dar /workspace/.daml/dist/model-unlockit-service-test-1.0.0.dar --script-name Unlockit.Test:createSecondDocument --ledger-host localhost --ledger-port 6865
```

Expected script behavior: `Unlockit.Test:createSecondDocument` creates document `doc-live-001` with hash `hash-live-001` and asserts that the operator can see it.

Watch backend logs:

```bash
docker compose -f docker-compose.yaml logs -f backend
```

Expected live polling indicators:

```text
Processing document CreatedEvent for document id: doc-live-001
Submitting document doc-live-001 to SATP/Cactus gateway <gateway-url> with correlationId <correlation-id>
Document live polling completed: previousOffset=<old-offset> currentOffset=<new-offset> matched=<n> processed=<n>
```

No backend restart is required for this step.

## 6. Verify the live-created document on EVM

From the repository root, export the generated contract address and open the Hardhat console:

```bash
export ORACLE_CONTRACT_ADDRESS=$(python3 - <<'PY'
import json
with open('docker/oracle/case_1/.generated/oracle-case-1.json', encoding='utf-8') as f:
    print(json.load(f)['contractAddress'])
PY
)
cd EVM
npx hardhat console --network hardhat1
```

In the Hardhat console, run:

```javascript
const oracle = await ethers.getContractAt("OracleTestContract", process.env.ORACLE_CONTRACT_ADDRESS);
await oracle.getDocument("doc-live-001");
```

Expected result: a document record whose `id` is `doc-live-001` and whose hash is `hash-live-001`.

## 7. Optional fallback: manually submit a transfer

Use the helper only for fallback retries, demos, or troubleshooting when automatic reconciliation or live polling did not transfer the desired document.

From the repository root:

```bash
cd docker/oracle/case_1
python3 submit-document-transfer.py
```

The helper posts to `POST http://localhost:9090/api/documents/transfer` with the default test JWT token and `networkId` `HardhatTestNetwork1`. Override values with environment variables when needed:

```bash
BACKEND_URL=http://localhost:9090 \
NETWORK_ID=HardhatTestNetwork1 \
DOCUMENT_ID=doc-live-001 \
DOCUMENT_HASH=hash-live-001 \
python3 submit-document-transfer.py
```

A successful fallback response should show:

- `HTTP status: 200`
- response body with `success: true`
- gateway execution status `SUCCESS`
- EVM transaction hash in the response or backend logs

## Useful restart commands

```bash
docker compose -f docker-compose.yaml restart backend
docker compose -f docker-compose.yaml restart
docker compose -f docker-compose.yaml down
```

Restart pointers:

- Creating a new Canton document does not require a backend restart.
- Changing listener, oracle, or Canton template environment values requires a backend/root stack restart.
- Redeploying `OracleTestContract` to a new generated address requires a backend/root stack restart after rerunning setup.
- Restarting only the backend runs startup reconciliation again against current Canton active contracts.

## Troubleshooting

### Wrong contract address

Symptoms:

- `getDocument("doc-001")` or `getDocument("doc-live-001")` reverts with `Document not found`.
- Backend logs show successful gateway calls, but Hardhat console reads an empty or different contract.
- Backend submitted to an old contract after a redeploy.

Checks and fixes from the repository root:

```bash
python3 - <<'PY'
import json
with open('docker/oracle/case_1/.generated/oracle-case-1.json', encoding='utf-8') as f:
    data = json.load(f)
print(data['contractAddress'])
print(data['satpOracleNetworkId'])
PY
```

- Use the printed `contractAddress` in `ethers.getContractAt(...)`.
- If setup redeployed a new address, restart `backend` so it reloads `SATP_ORACLE_CONTRACT_ADDRESS` from the generated env file.
- Do not copy addresses from old logs; use the generated JSON/env from the current run.

### Wrong network ID

Symptoms:

- Gateway rejects the request or cannot route it.
- Backend/helper payload uses a network other than `HardhatTestNetwork1`.

Checks and fixes:

- Keep backend, helper payloads, and gateway config aligned on `HardhatTestNetwork1` for local Case 1.
- Confirm generated config contains `SATP_ORACLE_NETWORK_ID=HardhatTestNetwork1`.
- For manual helper calls, set `NETWORK_ID=HardhatTestNetwork1`.
- If you change the network ID, restart backend and gateway components that read that configuration.

### Gateway reachability

The backend container calls the host gateway through `host.docker.internal:4010`. Ensure the Oracle Case 1 gateway is still running and Docker supports the `host.docker.internal` host mapping.

### Backend startup wait

If a helper call returns a connection error, `5xx`, or a not-ready response, keep watching logs and retry after backend startup completes:

```bash
docker compose -f docker-compose.yaml logs -f backend
```

### Docker Compose temporary output bug

Retry startup with explicit progress output:

```bash
COMPOSE_PROGRESS=plain docker compose -f docker-compose.yaml up -d --build
```

### Artifact compile or mount issues

Rerun setup so the Oracle contract artifact exists at `EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json`, then restart the root Compose stack if the backend was already running:

```bash
docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests
docker compose -f docker-compose.yaml restart backend
```

### JWT token

The helper uses the default test token. If backend auth settings change, set `JWT_TOKEN` before running `python3 submit-document-transfer.py`.
