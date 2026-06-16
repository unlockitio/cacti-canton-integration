# WP7 Pilot #2: DLT for Real Estate and EU Notarization

Pilot 2 focuses on integrating blockchain technology with Unlockit's platform to improve efficiency, transparency, and security in the rental market. The collaboration with European Blockchain Services Infrastructure (EBSI) enables users such as real estate agencies to securely validate user identities and documents through a tamper-proof ledger system. This eliminates the need for insecure communication channels and simplifies document collection, ultimately aiming to streamline the rental process while adhering to regulations like GDPR and AML. The main use case that is the target of this pilot is the transfer of public information from a transaction in Unlockit's internal system, exposing it on a public blockchain for public access and availability.

## Business Process View

Entities in Pilot 2 are categorized as Issuing Entities and User& Verifiers entities. Each category plays a crucial role in facilitating a secure and transparent process.

### Issuing Entities

These entities including Instituto dos Registos e Notariado (IRN), Autoridade Tributária (AT), Agência para a Energia (ADENE), Municipalities, and Banks are key players responsible for generating and certifying essential documents. Figure 11 depicts Issuing entities and processes among them including issuing documents.

### Users & Verifiers Entities

Users and Verifiers within Pilot 2 include tenants and landlords for rental transactions, sellers and buyers who are responsible for property transactions, and real estate agents who play a role in facilitating deals by negotiating agreements and helping clients navigate the complexities of the real estate market.

## Real Estate Transaction Process

In Figure 12, we demonstrate the Real Estate Agent transactions that are categorized into three main processes: Issuing rental contracts, issuing agency contracts, and issuing promissory contracts. Each process has three subprocesses: identity verification, issuing documents, and verifying document information. The project aims to enhance the reliability and security of real estate engagements, introducing a transformative layer of transparency and trust to contractual agreements.

In Figure 13, we demonstrate another process In the realm of real estate depicting three sub-processes regarding rental transactions, property transactions, and a process within real estate. The main actors are the landlord, tenant, seller, buyer, and real estate agent who facilitates negotiations among other parties. From identity verification to streamlined document processing, the focus is on enhancing user experiences, fostering transparency, and fortifying the reliability of real estate engagements.

## Technical Details

We provide further information on the technical details of the integration.

### Flow of Information

The simple use case depicted in Figure 4 is drafting and signing the process for a Deed. The accompanying diagram illustrates the sequential steps in transforming a transaction and its associated details into a legally binding deed, orchestrated by a notary. The result of the interaction is an object, containing information about the deed such as if everyone signed the deed or if there was any problem regarding the redaction, legality, or signing of the deed. In the end, requesting a record of all actions performed on the submitted transaction object should be possible. The "Framework", in the figure, is Unlockit's backend.

After the agent receives the result, the agent can send some information to a public blockchain (information that does not require any kind of privacy-preserving primitives), for attestation and verification from external parties. The outcome is an object containing detailed information about the submitted transaction, such as indicating the success or failure of the transaction submission, the transaction costs, etc. Porto's Wallet by Anchorage is utilized for storing the private key required to submit transactions on the public blockchain. In this process, Unlockit acts as the custodian of public information. This Pilot is tied with Pilot #1 which facilitates the interaction between Anchorage and Unlockit. The "Framework", in the figure, is WP7's Interoperability Mechanism.

### Data Schemas

The following class diagram exemplifies the representation of the information fields that are sent to notaries for the drafting of the deed.

The initial schema of the information that is published in a public blockchain is:

**Property Details:**
- Address
- Size
- Zoning classification
- Legal description

**Sales History:**
- Past purchase prices
- Dates of sale

**Legal Documents:**
- Deeds

**Building Permits:**
- Information about building permits, such as:
  - Permit issuance
  - Construction projects
  - Renovations

### Details of Source and Target Blockchains

**Source and Target blockchains:** Canton and TBD

**What are the platforms these blockchains are built on top of?** Canton is built on top of Scala and runs as a Java process against a database

**What are the contracts in each blockchain?** We should state the contract address in the public blockchain. Not deployed.

**Do we have the contracts implemented already?** No

### Unlockit's Backend

Unlockit's backend serves as a gateway to communicate with their private ledger, and also integrates with other systems such as invoice processors. The interaction between the gateway and the private ledger should be managed by this component.

### Interoperability Mechanism Architecture

The figure below illustrates the architecture of the interoperability mechanism and its interaction with various components. This use case focuses on data transfer rather than asset transfer. To achieve this, the system is designed with a single gateway acting as an Oracle. The application issues a request to Oracle, asking for data transfer from the private network to the public one. The Oracle interacts with Unlockit's backend, which has access to the private DLT. The requested information is retrieved, copied, and written onto the public blockchain. The entire process is documented in the form of proofs, which are stored in both local and remote databases to ensure data integrity. DLT1 is Canton. DLT2 is still to be defined.

**Figure 7.** Class diagram of the data that is sent to notaries for the drafting of the deed

## Work Plan

An initial timeline that we should abide by:
