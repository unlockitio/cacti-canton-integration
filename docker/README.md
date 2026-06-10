# Docker Reference

This directory contains Docker support for the local Canton/backend stack and the Oracle Case 1 gateway assets.

For the full setup and test procedure, use `../QUICK_SETUP.md`. For the end-to-end architecture explanation, use `../README.md`.

## Root Compose stack

From the repository root, the top-level Compose file starts:

- `canton-sandbox`: in-memory Canton/Daml ledger on ports `6865` and `7575`
- `nginx-cors`: Canton JSON API proxy on port `8080`
- `backend`: Quarkus backend API on port `9090`

Common commands from the repository root:

```bash
docker compose -f docker-compose.yaml up -d --build
docker compose -f docker-compose.yaml logs -f backend
docker compose -f docker-compose.yaml restart backend
docker compose -f docker-compose.yaml down
```

Start the Oracle Case 1 Hardhat EVM and SATP/Cactus gateway before the root stack when testing document transfer:

```bash
docker/oracle/case_1/scripts/setup-oracle-case-1.sh --skip-tests
docker compose -f docker-compose.yaml up -d --no-build
```

## Directory map

```text
docker/
├── oracle/
│   └── case_1/            # SATP/Cactus Oracle gateway + Hardhat case setup
├── sandbox/               # Canton sandbox configuration
│   └── Dockerfile         # Daml SDK image
└── README.md              # This reference
```

## Ports

| Service | Port | Purpose |
|---------|------|---------|
| Canton Sandbox Ledger API | 6865 | Daml gRPC API |
| Canton Sandbox JSON API | 7575 | Daml HTTP API |
| Nginx CORS Proxy | 8080 | Canton JSON API with CORS |
| Backend | 9090 | Quarkus REST API |
| Hardhat EVM | 8545 | Local EVM used by Oracle Case 1 |
| SATP/Cactus Gateway OAPI | 4010 | Oracle `/execute` endpoint |
| SATP/Cactus Gateway Server | 3010 | Gateway server port |
| SATP/Cactus Gateway Client | 3011 | Gateway client port |
