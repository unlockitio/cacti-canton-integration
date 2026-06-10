# RETVN Backend

Quarkus-based Java backend providing REST APIs for the Real Estate Transaction Verification Network (RETVN) platform, integrating with Canton/Daml smart contracts.

## Table of Contents

- [Quick Start](#quick-start)
- [Overview](#overview)
- [API Endpoints](#api-endpoints)
- [Automation](#automation)
- [Configuration](#configuration)

---

## Quick Start

```bash
# 1. From the repository root, start the Oracle case 1 SATP gateway and Hardhat setup.
docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests

# 2. In another terminal, start the Canton sandbox, CORS proxy, and backend.
docker compose up -d --build

# 3. Wait for automatic startup reconciliation to complete.
docker logs backend -f
```

**API available at**: <http://localhost:9090>

The top-level `docker-compose.yaml` exposes Canton Ledger API on `6865`, Canton JSON API on `7575`, the Canton CORS proxy on `8080`, and the backend on `9090`. The backend container reaches the SATP gateway through `host.docker.internal:4010`.

---

## Overview

Quarkus-based Java API that integrates with Canton to provide:

- **User Account Management**: Retrieves UserAccount contracts from Canton
- **Rankings**: Public reputation rankings endpoint
- **Market Insights Automation**: Processes data insights
- **Payment Automation**: Processes payment workflows
- **Transaction Automation**: Approves transaction proposals
- **Verification Automation**: Processes verification proposals
- **Document Gateway Transfer**: Sends DAML document payloads to the SATP/Cactus oracle gateway

**Tech Stack**: Java 17+, Quarkus 3.x, Maven 3.8+

**Requirements**: Canton running on `localhost:8080`

---

## API Endpoints

### GET /api/user-accounts

Retrieves all UserAccount contracts visible to the operator.

**Authentication**: Bearer token (JWT format validation only)

**Example**:

```bash
curl -X GET http://localhost:9090/api/user-accounts \
  -H "Authorization: Bearer <JWT_TOKEN>"
```

**Response**: List of UserAccount contracts with user details, roles, and reputation.

---

### GET /api/rankings

Public endpoint for user rankings by reputation.

**Authentication**: None required

**Example**:

```bash
curl http://localhost:9090/api/rankings
```

**Response**: Array of ranking entries (name, reputation, role) sorted by reputation descending.

---

### POST /api/documents/transfer

Transfers a DAML document payload to the SATP/Cactus oracle gateway and calls `saveDocument` on the configured EVM contract.

**Authentication**: Bearer token (JWT format validation only)

**Example**:

```bash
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

**Expected result**: HTTP `200` with a successful transfer response. The gateway response reports `status: "SUCCESS"`, includes the submitted `networkId` (`HardhatTestNetwork1`), and returns an EVM transaction hash for the `saveDocument` call.

If the backend is still starting, retry after the `backend` logs show Quarkus has started.

## Automation

Automatic Canton-to-EVM document transfer is the primary/default flow:

- `DocumentCreatedListener` is enabled by default (`satp.documents.listener.enabled=true`). With startup reconciliation enabled by default (`satp.documents.listener.startup-reconcile.enabled=true`), it queries Canton active contracts after backend startup, selects document contracts, maps them to `DocumentDto`, and calls the same `DocumentsService.transferDocument(...)` path.
- Start the SATP/Cactus oracle gateway and local EVM ledger before backend startup reconciliation runs. The listener forwards each matched Canton document to the gateway, so the gateway must be reachable when the backend starts.
- Configure `canton.document.template-id` with the exact document template ID when available. If left empty for the local demo, the listener falls back to matching active-contract payloads containing `id`, `hash`, `statusId`, `typeId`, and `name` from `daml/Unlockit/Test.daml`.
- `POST /api/documents/transfer` and `docker/oracle/case_1/submit-document-transfer.py` remain available as an optional fallback for retries, demos, or troubleshooting. They are not required for the default automatic startup reconciliation flow.
- Live CreatedEvent subscription remains disabled/TODO (`satp.documents.listener.subscribe.enabled=false`); the implemented automation is startup reconciliation only.

---

## Configuration

Edit `src/main/resources/application.properties`:

```properties
# Canton API
canton.api.url=http://localhost:8080
canton.api.package-id=<PACKAGE_ID>
canton.api.operator-party-id=<OPERATOR_PARTY_ID>

# Quarkus
quarkus.http.port=9090
quarkus.http.cors=true

# SATP/Cactus Oracle Gateway
satp.oracle.execute-url=http://localhost:4010/api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute
satp.oracle.network-id=HardhatTestNetwork1
satp.oracle.ledger-type=ETHEREUM
satp.oracle.contract-address=<ORACLE_CONTRACT_ADDRESS>
satp.oracle.contract-artifact-path=../EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json
satp.documents.gateway.enabled=true
satp.documents.listener.enabled=true
satp.documents.listener.startup-reconcile.enabled=true
satp.documents.listener.subscribe.enabled=false
satp.documents.listener.idempotency.enabled=true
canton.document.template-id=

# Docker compose loads the generated oracle setup env file and overrides container paths:
# env_file=docker/oracle/case_1/.generated/oracle-case-1.env
# SATP_ORACLE_NETWORK_ID=HardhatTestNetwork1
# SATP_ORACLE_CONTRACT_ADDRESS=<deployed OracleTestContract address>
# SATP_ORACLE_EXECUTE_URL=http://host.docker.internal:4010/api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute
# SATP_ORACLE_CONTRACT_ARTIFACT_PATH=/app/EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json
```

**Finding Package ID**:

```bash
daml damlc inspect .daml/dist/model-unlockit-service-test-1.0.0.dar | grep "package-id"
```

## Project Structure

```
be/
├── src/main/java/com/unlockit/
│   ├── api/
│   │   ├── resource/
│   │   │   ├── UserAccountResource.java     # GET /api/user-accounts
│   │   │   ├── RankingsResource.java        # GET /api/rankings
│   │   │   └── DocumentsResource.java       # POST /api/documents/transfer
│   │   ├── service/
│   │   │   ├── UserAccountService.java
│   │   │   └── DocumentsService.java
│   │   ├── client/
│   │   │   └── CantonApiClient.java         # Canton JSON API client
│   │   └── dto/                             # Request/response DTOs
│   └── automation/
│       ├── DocumentCreatedListener.java       # Optional startup document reconciliation listener
│       └── DocumentCreatedProcessor.java      # Maps Canton document contracts and transfers them
├── src/main/resources/
│   └── application.properties               # Configuration
└── pom.xml                                  # Maven dependencies
```

---

## Security Notes

**⚠️ Development API Only**

- JWT signature validation disabled
- Token expiration not checked
- All queries use operator party (sees all contracts)
- No authorization checks beyond token format
