# Case 1: Using the Gateway as Middleware for READ and WRITE in EVM-based blockchains

This copy of Oracle case 1 lives in `docker/oracle/case_1` in the `cacti-canton-integration` repository. It is adapted from the upstream Cacti Oracle case 1 demo and uses the local Hardhat project copied to `EVM`.

This example demonstrates how to use the Gateway as a middleware layer to perform both READ and WRITE operations on an EVM-based blockchain (specifically, Hardhat). The scenario shows interaction with a simple smart contract through the Gateway's `/oracle/execute` endpoint.

For this, we will use the `OracleTestContract` contract, which is a simple contract that allows us to store and retrieve data. The contract has two functions:

* **`setData(string memory data)`** – Stores data on-chain and associates it with a `bytes32` ID.
* **`getData(bytes32 id)`** – Retrieves data from the contract by its ID.

## Terminal Overview

Before starting, here is a summary of what each terminal will be used for in this case:

* **Terminal 1:** Run the Gateway (Docker Compose)
* **Terminal 2:** Start Hardhat EVM Blockchain (port 8545)
* **Terminal 3:** Deploy the OracleTestContract smart contract
* **Terminal 4:** Run the Oracle interaction script (read/write via Gateway)

This pattern is similar in other Oracle cases:

* **Gateway terminal** (usually Terminal 1): Always run the Gateway via Docker Compose
* **EVM/Hardhat terminal(s)** (usually Terminal 2, sometimes 2 and 3): Start one or more local blockchains
* **Deployment/Script terminal(s)** (Terminals 3+): Deploy contracts and run interaction scripts

Refer to each case's README for the exact mapping and steps.

## Setup Instructions

### Automated setup

From `docker/oracle/case_1`, run:

```bash
./scripts/setup-oracle-case-1.sh --skip-tests
```

The setup script validates prerequisites (`docker`, Docker Compose, `node`, `npm`, `python3`, and `curl`), installs EVM dependencies when needed, compiles contracts, starts or reuses the local Hardhat receiving ledger on port `8545`, starts the Gateway with Docker Compose, deploys `OracleTestContract` with Hardhat Ignition, and writes generated runtime config to:

* `.generated/oracle-case-1.env`
* `.generated/oracle-case-1.json`

Useful flags:

* `--skip-tests` skips `npx hardhat test` during setup.
* `--force-deploy` replaces the local Ignition deployment for chain `31337` before redeploying.
* `--smoke` runs `oracle-execute-manual-read-and-write.py` after setup.

After setup, run the demo manually with:

```bash
python3 oracle-execute-manual-read-and-write.py
```

The Python script reads `.generated/oracle-case-1.json` when present, while still supporting the original hardcoded defaults and the `ORACLE_GATEWAY_EXECUTE_URL`, `ORACLE_CONTRACT_ADDRESS`, and `ORACLE_CONTRACT_ARTIFACT` environment variables.

The backend document transfer flow uses this setup as its SATP/Cactus gateway. After the gateway and Hardhat network are running, start the repository-root `docker-compose.yaml` stack and call the backend:

```bash
# From the repository root, in another terminal:
docker compose up -d --build

# Wait for the backend before calling the transfer endpoint:
docker logs retvn-backend -f

curl -i -X POST 'http://localhost:9090/api/documents/transfer' \
  -H 'Authorization: Bearer eyJhbGciOiJub25lIn0.eyJzdWIiOiJ0ZXN0In0.c2ln' \
  -H 'Content-Type: application/json' \
  -d '{
    "document": {
      "id": "doc-005",
      "hash": "hash-test",
      "statusId": 1,
      "typeId": "property-deed",
      "name": "Property Deed",
      "description": "Main property deed",
      "expireDate": "",
      "submitter": "customer-party",
      "relevantParties": ["customer-party"]
    },
    "networkId": "HardhatTestNetwork1"
  }'
```

Expected result: HTTP `200`, backend success, gateway `SUCCESS`, and an EVM transaction hash. The backend container reaches the gateway through `host.docker.internal:4010`, and the top-level compose file mounts `./EVM/artifacts` into the backend container so the `OracleTestContract` artifact is available.

You can run the same backend document transfer request from this directory with the Python helper:

```bash
python3 submit-document-transfer.py
```

The helper defaults to `POST http://localhost:9090/api/documents/transfer` with the tested JWT token, `doc-005`, `hash-test`, and `networkId` `HardhatTestNetwork1`. It prints the HTTP status and response body, and exits nonzero for non-2xx responses.

Optional environment variables:

- `BACKEND_URL` — backend transfer endpoint URL.
- `JWT_TOKEN` — bearer token value without the `Bearer ` prefix.
- `DOCUMENT_ID`, `DOCUMENT_HASH`, `DOCUMENT_STATUS_ID`, `DOCUMENT_TYPE_ID`, `DOCUMENT_NAME`, `DOCUMENT_DESCRIPTION`, `DOCUMENT_EXPIRE_DATE`, `DOCUMENT_SUBMITTER`, `DOCUMENT_RELEVANT_PARTIES` — document payload fields. `DOCUMENT_RELEVANT_PARTIES` accepts either comma-separated values or a JSON string array.
- `NETWORK_ID` — transfer payload network ID.
- `PAYLOAD_JSON_FILE` or `DOCUMENT_TRANSFER_PAYLOAD_FILE` — path to a JSON file containing the full request payload. When set, the file payload is used instead of the individual document/network environment variables.

If Docker Compose fails with a temporary-output related error, retry with `COMPOSE_PROGRESS=plain docker compose up -d --build`.

### Manual setup

### 1. Start the Gateway (Docker)

In terminal 1, from this directory:

```bash
docker compose up
```

This will start the Gateway with the corresponding configuration file located in `./config/config-oracle-execute-manual-read-and-write.json`.

### 2. Start the Hardhat EVM Blockchain

In terminal 2, from this directory, run:

```bash
cd ../../../EVM && npx hardhat node --hostname 0.0.0.0 --port 8545
```

> ⚠️ Make sure to use `--hostname 0.0.0.0` so that the Gateway (inside Docker) can access the local Hardhat node.

### 3. Deploy the Smart Contract

In terminal 3, from this directory, run:

```bash
cd ../../../EVM && npx hardhat ignition deploy ./ignition/modules/OracleTestContract.js --network hardhat1
```

> This deploys the `OracleTestContract` to the running Hardhat network (`hardhat1` should be configured in `hardhat.config.js` to point to `http://0.0.0.0:8545`).

### 4. Run the Oracle Interaction Script

In terminal 4, from this directory (`docker/oracle/case_1`):

```bash
python3 oracle-execute-manual-read-and-write.py
```

> This script sends POST requests to the Gateway to trigger contract `setData` and `getData` functions via `/oracle/execute`.

---

## Result

Check the logs in terminal 4 where you executed the `oracle-execute-manual-read-and-write.py` script. You should see the following:

1. The response from the Gateway confirming the transaction (write) to the EVM-based blockchain.
2. The response from the Gateway confirming the read result from the EVM-based blockchain.

```shell
COMPLETE
```

Also check the logs in terminal 2 where you started the Hardhat node. You should see logs confirming the transaction (write) and the read result, verifying that the Gateway is functioning as a middleware for interacting with EVM-based blockchains.

Finally, you can access the `./satp-hermes-gateway/logs/` directory (relative to this case folder) to see the logs generated by the Gateway. The logs will contain detailed information about the requests and responses, including any errors or warnings that may have occurred during the process.
