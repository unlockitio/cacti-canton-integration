# CACTI Canton Integration — Technical Report

**Repository**: unlockitio/cacti-canton-integration
**Status**: Stage 01 — Architectural Baseline
**Version**: 1.0

---

## Introduction

Real estate transactions involve the production, certification, and exchange of sensitive documentation across fragmented institutional systems. Notaries, tax authorities, energy agencies, and municipalities each maintain siloed records with no native mechanism for cross-institutional verification on distributed ledgers. This creates a gap between the need for tamper-evident, verifiable document workflows and the reality of disconnected, institution-bound documentation practices.

The CACTI Canton Integration pilot addresses this gap by operationalizing the synchronization of document data between the Canton ledger and heterogeneous target chains. Canton serves as the privacy-preserving foundation for documenting real estate transactions, while the Hyperledger Cactus Simple Atomic Transaction Protocol (SATP) acts as the oracle bridge enabling cross-chain propagation of document metadata. The result is a system where documents anchored on Canton can be made available on other chains for verification and smart contract consumption, validating that interoperability between distinct blockchain networks is achievable under a defined protocol stack.

The subsections that follow establish the conceptual vocabulary, identify the key actors involved, enumerate the constraints that bound the solution, and define the primary workflow through which the system operates.

### Context & Business Requirements

The contemporary real estate transaction ecosystem is characterized by fragmentation of document provenance across disconnected institutional systems. Issuing authorities — including notaries, tax agencies, energy bureaus, and municipal administrations — do not natively support blockchain-based verification mechanisms. This architectural constraint yields three systemic deficiencies:

1. Documentation linked to property transactions resides in disparate, non-interoperable repositories, precluding unified verification workflows.
2. Contractual data that could establish verifiability and provenance cannot be referenced across institutional boundaries, limiting the establishment of authoritative audit trails.
3. Stakeholders lack access to mechanisms that enable sharing of documentation exhibiting cryptographic integrity guarantees.

Unlockit has developed tooling that operationalizes documentation sharing and verification within the Canton Network. When cross-chain data availability is required, an interoperability layer — instantiated herein using Hyperledger Cactus SATP — mediates the bridge between Canton's privacy-preserving ledger and target chain infrastructure.

### Main Concepts

The concepts below frame the technical discussion that follows. They are organized into business-level abstractions and the technical mechanisms that implement them.

#### Business Concepts

The concepts below are domain abstractions meaningful to non-technical stakeholders involved in real estate transaction workflows.

- **Document**: A tamper-evident record associated with a real estate transaction, provisioned by an authorized stakeholder. Encapsulates a content hash, document classification, workflow status, and stakeholder visibility controls.
- **Stakeholder visibility**: The set of parties possessing read access to a given document on the Canton ledger, enforced through party-based access control.

#### Technical Concepts

The concepts below are the technical mechanisms that implement the business abstractions within the system architecture.

- **Canton Network**: A distributed ledger infrastructure implementing Daml smart contracts with native privacy features. Exposes a JSON API v2 for contract state queries and a Ledger API for command submission.
- **Cactus SATP**: Simple Atomic Transaction Protocol — a standardized protocol for cross-chain data transfer mediated by an oracle gateway architecture.
- **Cross-chain applicability**: The property whereby document metadata, once published on a target chain, becomes available for verification by external systems and consumption by smart contracts on that chain, thereby extending interoperability.
- **SATP Oracle**: The Hyperledger Cactus component that translates Canton document events into target chain transactions.
- **EVM Contract**: A Solidity smart contract (`OracleTestContract`) that persists document metadata on-chain and exposes a `saveDocument()` interface.
- **Document polling**: The backend mechanism that periodically queries Canton for newly created document contracts and propagates them to target chains via the SATP oracle.

### Stakeholders and Users

The system serves a diverse set of actors spanning both the real estate transaction domain and the technical infrastructure layer. Each stakeholder category and its functional role within the system is identified in the table below.

| Stakeholder | Role |
|-------------|------|
| Real estate agents | Provision and manage property-related documentation |
| Tenants and landlords | Participate in rental transaction workflows |
| Sellers and buyers | Property transaction counterparties |
| Notaries (IRN) | Execute and certify legal documentation |
| Tax authorities (AT) | Issue fiscal compliance records |
| Energy agencies (ADENE) | Provision energy performance certificates |
| Municipalities | Issue building permits and property registry entries |
| External verifiers | Query target chains to verify cross-chain applicable data |

### Key Assumptions

The foundational assumptions listed below constrain the solution space and define the boundaries of the pilot's scope. They encompass the technology stack, the operational environment, and the requirements for cross-chain data propagation.

- Hyperledger Cactus SATP is the designated cross-chain protocol infrastructure
- No pre-existing Canton-to-external-chain connector existed — this pilot addresses an identified infrastructure gap
- Data propagated to target chains must be publicly readable on those chains to enable smart contract consumption

---

## Solution Requirements

This section specifies what the system must do — the actors involved, the triggering conditions, the inputs consumed, the outputs produced, and the step-by-step progression through the workflow. It captures business objectives without prescribing how the architecture satisfies them.

### Business Flows

The workflows below describe the sequences of activities that accomplish specific business objectives within the system.

#### Document Synchronization Flow

This workflow begins with a user uploading a document to the Canton ledger. The CACTI Integration backend detects the new contract via polling, maps it to a document transfer request, and submits it to the Cactus SATP gateway for propagation to the EVM chain. The goal is to enable other chains to consume and act on document metadata anchored on Canton.

Participating actors are the User, Notary, and Authority. The workflow is triggered by a document contract being created on Canton.

Inputs fall into two categories:
- Document fields: `documentId`, `hash`, `statusId`, `typeId`, `name`, `description`, `expireDate`, `submitter`, `relevantParties`
- Daml identifiers: contract ID and template ID

Similarly, outputs fall into two categories:
- Document metadata persisted to the EVM contract via `saveDocument()`
- `DocumentTransferResponse` containing correlation ID, network identifier, contract address, and gateway execution result

The sequence diagram below illustrates the full interaction path from contract creation to confirmation.

```plantuml
@startuml
participant User
participant Canton
participant Listener
participant Processor
participant Cactus
participant EVM

User->>Canton: Create document contract
Canton-->>Listener: Document active (polling)
Listener->>Processor: processActiveContract()
Processor->>Processor: Map to DocumentDto
Processor->>Cactus: SATP oracle execute()
Cactus->>EVM: saveDocument() transaction
EVM-->>Cactus: Transaction receipt
Cactus-->Processor: Confirmation
Processor-->>User: DocumentTransferResponse
@enduml
```

The sequence diagram shows the six-step interaction from contract creation through final confirmation. Transfer failures are handled idempotently: duplicate documents are skipped, and failures in the oracle call do not block the polling loop. Documents are eligible for transfer only when all mandatory fields are populated; the oracle uses the `UPDATE` task type and `relevantParties` are stored as a comma-separated string.

---

## Architecture

This section defines the structural organization of the system in terms of its components, their responsibilities, and their interactions. It establishes the technical constraints that bound the design space, presents the system in context of its external dependencies, zooms into the internal containers, enumerates the architecturally significant requirements that drive the design, and describes the deployment infrastructure.

### Technical Constraints & Assumptions

The technical constraints listed below shape the architectural decisions. They reflect the operational characteristics of the component technologies and the non-functional requirements of the system.

- Canton maintains canonical document state; target chains maintain replicas for cross-chain consumption
- Document metadata is transferred as an asset across chain boundaries
- The backend component operates simultaneously as a Canton polling client and a Cactus SATP oracle client
- The Cactus SATP gateway operates as an external service (not containerized within this repository)
- EVM contract development leverages Hardhat for local development and test network deployment

### System Context

The system context diagram illustrates the four external systems that participate in the cross-chain document synchronization architecture, along with the human actors that interact with those systems. This view abstracts away internal component details to focus on the boundaries of the system and its interaction patterns with external entities.

```plantuml
@startuml
!include https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Context.puml

LAYOUT_LEFT_RIGHT()

title Cross-chain Document Attestation - C4 Context

Person(user, "User", "Real estate agent, tenant, landlord, seller, buyer")
System_Ext(canton, "Canton Ledger", "DLT for document and contract records")
System(cacti, "CACTI Integration", "Listens to Canton contracts and submits to Cactus SATP")
System_Ext(cactus, "Cactus SATP Gateway", "Oracle bridge for cross-chain document transfer")
System_Ext(evm, "EVM Chain", "Hardhat/Ethereum — stores attested document metadata")

Person(notary, "Notary", "IRN")
Person(authority, "Authority", "Tax, energy, or municipal authority")

Rel(user, canton, "Uploads documents")
Rel(canton, cacti, "Emits new document contracts")
Rel(cacti, cactus, "Submits metadata")
Rel(cactus, evm, "Writes metadata")
Rel(notary, evm, "Queries applicable data")
Rel(authority, evm, "Queries applicable data")

Lay_D(user, canton)
Lay_D(canton, cacti)
Lay_D(cacti, cactus)
Lay_D(cactus, evm)
Lay_D(evm, notary)
Lay_D(evm, authority)

@enduml
```

### Architecturally Significant Requirements (ASRs)

The table below enumerates the design-driving properties of the system alongside their architectural responses, establishing the rationale for key design decisions.

| ID | Requirement | Architectural Response |
|----|-------------|----------------------|
| ASR-01 | Documents must exhibit visibility constraints enforced at the party level on Canton | Party-based filtering in Canton queries; `relevantParties` field on document |
| ASR-02 | Document metadata must be transferable to multiple chains | Cactus SATP oracle; `OracleTestContract.saveDocument()` |
| ASR-03 | Cross-chain transfer operations must be idempotent | Daml contract ID as idempotency key in `DocumentCreatedProcessor` |
| ASR-04 | The system must detect new documents without reliance on webhooks | Polling-based listener with startup reconcile and live polling modes |
| ASR-05 | Canton configuration (package ID, party ID) must be resolved at container startup | `configureApplicationProps.sh` discovers configuration from running Canton |

### Infrastructure

The runtime environment consists of three containerized services orchestrated via Docker Compose, plus two external dependencies that must be provisioned independently. The components and their runtime characteristics are described below.

- **canton-sandbox**: Daml SDK container with Canton ledger; JSON API exposed on port 7575; Ledger API on port 6865
- **nginx-cors**: Alpine nginx proxy providing CORS-enabled access to Canton's JSON API
- **backend**: Quarkus Java 21 container; dependency on Canton health; executes `configureApplicationProps.sh` prior to application startup

External dependencies (not containerized within this repository):
- **Cactus SATP Gateway**: Must be operational at `satp.oracle.execute-url`
- **EVM chain**: Hardhat node or public network for oracle contract deployment

---

## Conclusion

This document has presented the CACTI Canton Integration architecture, detailing how document metadata flows from Canton to external chains via the Cactus SATP gateway. The system uses a polling-based reconciliation pattern to detect new document contracts, maps them to a cross-chain transfer format, and persists them to the EVM oracle contract. The architecture prioritizes operational simplicity, leveraging standard HTTP APIs on both the Canton and Cactus sides, with idempotent handling of transfer failures to ensure robustness in distributed, multi-chain environments.

The integration demonstrates that anchoring document metadata on Canton and propagating it to target chains via SATP is viable. Canton's JSON API and the Cactus oracle client both proved compatible with the chosen polling model, and the separation of concerns between the Canton listener, the document processor, and the SATP client allows each to evolve independently. The architecture is suitable as a foundation for pilot implementations involving document notarization across jurisdictional boundaries.

Areas for additional work include replacing the current polling mechanism with Canton ledger subscriptions for lower latency, and building Cactus connectors purpose-built for Canton to abstract the polling and reconciliation logic from consuming applications.