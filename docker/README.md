# Docker Setup for RETVN

Docker-based deployment for the Real Estate Transaction Verification Network (RETVN) platform.

## Quick Start

```bash
# Start the Canton sandbox, Canton CORS proxy, and backend from the repository root.
docker compose up -d --build
```

Wait for Canton to initialize, build the Daml package, seed test data, and for the backend to finish startup before calling the backend API:

```bash
docker logs retvn-backend -f
```

If Docker Compose fails with a temporary-output related error while building or starting services, retry with an explicit Compose progress mode:

```bash
COMPOSE_PROGRESS=plain docker compose up -d --build
```

---

## Services

The top-level `docker-compose.yaml` starts 3 containers:

### canton-sandbox

- **Purpose**: In-memory Daml/Canton ledger for development
- **Ports**: 6865 (Ledger API), 7575 (JSON API)
- **Storage**: In-memory (lost on restart)
- **Auto-seeding**: Test credentials and sample data on startup
- **Daml artifact**: builds and runs `.daml/dist/model-unlockit-service-test-1.0.0.dar`

### nginx-cors

- **Purpose**: CORS proxy for Canton JSON API
- **Port**: 8080
- **Proxies**: Canton JSON API (7575) with CORS headers

### backend

- **Purpose**: Quarkus Java API with Canton automation processors and document transfer endpoint
- **Port**: 9090
- **Features**: User accounts, rankings, automations, `POST /api/documents/transfer`
- **SATP gateway**: uses `host.docker.internal:4010` so the container can reach the Oracle case gateway running on the host
- **Artifact mount**: mounts `./EVM/artifacts` read-only at `/app/EVM/artifacts` for the `OracleTestContract` ABI

---

## Document Transfer Flow

The tested document transfer flow uses the Oracle case 1 gateway plus the top-level backend/Canton compose stack.

1. Start the Oracle case setup:

   ```bash
   cd docker/oracle/case_1
   ./scripts/setup-oracle-case-1.sh --skip-tests
   ```

   Keep the SATP gateway and Hardhat network running. The gateway listens on port `4010` for `/oracle/execute`.

2. From the repository root, build and start Canton and the backend:

   ```bash
   docker compose up -d --build
   ```

3. Wait for the backend to finish startup:

   ```bash
   docker logs retvn-backend -f
   ```

4. Submit a document transfer:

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

Expected result: HTTP `200`, a successful backend response, gateway `SUCCESS`, and an EVM transaction hash for the `saveDocument` call.

---

## Common Operations

**Start services**:

```bash
docker compose up -d --build
```

**Stop services**:

```bash
docker compose down
```

**View logs**:

```bash
docker compose logs -f
docker logs wp7-canton-sandbox -f      # Canton only
docker logs retvn-backend -f           # Backend only
```

**Restart services**:

```bash
docker compose restart
```

**Clean up** (removes containers and volumes):

```bash
docker compose down -v
```

---

## Architecture

```
Backend API :9090
   ↓
SATP/Cactus Gateway :4010 (Oracle case 1, reached from backend container via host.docker.internal)
   ↓
Hardhat EVM :8545

Backend API :9090
   ↓
Nginx CORS Proxy :8080
   ↓
Canton JSON API :7575
   ↓ (gRPC)
Canton Sandbox :6865
   ↓
In-Memory Storage
```

---

## Directory Structure

```
docker/
├── oracle/
│   └── case_1/            # SATP/Cactus Oracle gateway + Hardhat case setup
├── sandbox/               # Canton sandbox configuration
│   └── Dockerfile         # Daml SDK image
└── README.md              # This file
```

---

## Ports

| Service | Port | Purpose |
|---------|------|---------|
| Canton Sandbox (Ledger) | 6865 | Daml gRPC API |
| Canton Sandbox (JSON) | 7575 | Daml HTTP API |
| Nginx CORS Proxy | 8080 | Canton JSON API with CORS |
| Backend | 9090 | Quarkus REST API |
| Hardhat EVM | 8545 | Local EVM used by Oracle case 1 |
| SATP/Cactus Gateway OAPI | 4010 | Oracle `/execute` endpoint |
| SATP/Cactus Gateway Server | 3010 | Gateway server port |
| SATP/Cactus Gateway Client | 3011 | Gateway client port |

---
