# Quick Setup: Oracle Case 1 Canton Transfer

This guide runs the tested Oracle Case 1 example: start the Canton/backend stack first because it takes longer, set up the SATP gateway and local EVM ledger while the backend is starting, wait for backend readiness, then submit a document transfer through the backend.

## Prerequisites

- Docker and Docker Compose are installed and running.
- Node.js/npm dependencies for the EVM workspace are available.
- Python 3 is available for the transfer helper script.
- The repository is checked out at the repo root before running the root-level commands below.

## 1. Start Canton and the backend

From the repo root, start the root Compose stack without rebuilding:

```bash
docker compose -f docker-compose.yaml up -d --no-build
```

If the local images are missing or stale, use the build workaround:

```bash
COMPOSE_PROGRESS=plain docker compose -f docker-compose.yaml up -d --build
```

The `COMPOSE_PROGRESS=plain` prefix helps avoid Docker Compose temporary output issues seen in some terminals. Leave this stack starting while you set up the gateway and EVM ledger in the next step.

## 2. Set up the gateway and EVM ledger while the backend starts

In another terminal from the repo root, run:

```bash
docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests
```

This script compiles the Oracle contract, starts the local Hardhat ledger, starts the Oracle Case 1 gateway, deploys the contract, and writes generated configuration under `docker/oracle/case_1/.generated/`. This EVM/gateway deployment is required before submitting the transfer.

Expected setup indicators include:

- `Setup complete`
- a gateway URL on `http://localhost:4010`
- an EVM RPC URL on `http://127.0.0.1:8545`
- a deployed contract address

## 3. Wait for backend startup

Wait until the backend is fully started before submitting the transfer:

```bash
docker logs retvn-backend -f
```

Continue when the backend is listening and no longer compiling or initializing. If the transfer fails immediately after Compose startup, wait longer and retry.

## 4. Submit the document transfer

Run the helper script from its case directory:

```bash
cd docker/oracle/case_1
python3 submit-document-transfer.py
```

The script posts to the backend document-transfer endpoint with the default test JWT token and payload. Override values with environment variables such as `BACKEND_URL`, `JWT_TOKEN`, `DOCUMENT_ID`, `DOCUMENT_HASH`, or `NETWORK_ID` when needed.

## Expected success indicators

A successful run should show:

- `HTTP status: 200`
- a response body with `success: true`
- gateway execution status `SUCCESS`
- an EVM transaction hash in the response or backend logs

## Troubleshooting

- **Backend startup wait:** if the helper returns a connection error, `5xx`, or a not-ready response, keep watching `docker logs retvn-backend -f` and retry after startup completes.
- **Docker Compose temporary output bug:** rerun startup with `COMPOSE_PROGRESS=plain docker compose -f docker-compose.yaml up -d --build`.
- **Artifact compile or mount issues:** rerun `docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests` so the Oracle contract artifact exists at `EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json`, then restart the root Compose stack.
- **Gateway reachability:** the backend calls the gateway through `host.docker.internal:4010`; ensure the Oracle Case 1 gateway is still running and that Docker supports the `host.docker.internal` host mapping.
- **JWT token:** the helper uses the default test token. If backend auth settings change, set `JWT_TOKEN` before running `python3 submit-document-transfer.py`.
