package com.unlockit.api.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unlockit.api.dto.DocumentDto;
import com.unlockit.api.dto.DocumentTransferRequest;
import com.unlockit.api.dto.DocumentTransferResponse;
import com.unlockit.api.dto.OracleExecuteRequest;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class DocumentsService {
    private static final Logger LOG = Logger.getLogger(DocumentsService.class);
    private static final String SAVE_DOCUMENT_METHOD = "saveDocument";

    @ConfigProperty(
            name = "satp.oracle.execute-url",
            defaultValue = "http://localhost:4010/api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute")
    String gatewayExecuteUrl;

    @ConfigProperty(name = "satp.oracle.network-id", defaultValue = "HardhatTestNetwork1")
    String defaultNetworkId;

    @ConfigProperty(name = "satp.oracle.ledger-type", defaultValue = "ETHEREUM")
    String defaultLedgerType;

    @ConfigProperty(name = "satp.oracle.contract-address", defaultValue = "")
    String defaultContractAddress;

    @ConfigProperty(
            name = "satp.oracle.contract-artifact-path",
            defaultValue = "../EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json")
    String contractArtifactPath;

    @ConfigProperty(name = "satp.documents.gateway.enabled", defaultValue = "true")
    boolean gatewayEnabled;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    public DocumentTransferResponse transferDocument(DocumentTransferRequest request) {
        if (!gatewayEnabled) {
            throw new IllegalStateException("Document gateway integration is disabled by satp.documents.gateway.enabled");
        }

        DocumentDto document = request != null ? request.getDocument() : null;
        validateDocument(document);

        String contractAddress = firstNonBlank(
                request.getDestinationContractAddress(),
                defaultContractAddress);
        if (contractAddress == null) {
            throw new IllegalArgumentException(
                    "Destination contract address is required. Set satp.oracle.contract-address or destinationContractAddress.");
        }

        String correlationId = UUID.randomUUID().toString();
        try {
            OracleExecuteRequest oracleRequest = buildOracleExecuteRequest(request, document, contractAddress);
            String payload = objectMapper.writeValueAsString(oracleRequest);
            LOG.infof(
                    "Submitting document %s to SATP/Cactus gateway %s with correlationId %s",
                    document.getDocumentId(), gatewayExecuteUrl, correlationId);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(gatewayExecuteUrl))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("X-Correlation-Id", correlationId)
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            return buildResponse(
                    httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300,
                    httpResponse.statusCode(),
                    contractAddress,
                    oracleRequest.getDestinationNetworkId().getId(),
                    correlationId,
                    httpResponse.body(),
                    httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300
                            ? "Document submitted to gateway"
                            : "Gateway returned non-success status");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to build or send SATP oracle request", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while calling SATP oracle gateway", e);
        }
    }

    private OracleExecuteRequest buildOracleExecuteRequest(
            DocumentTransferRequest request, DocumentDto document, String contractAddress) throws IOException {
        Map<String, Object> artifact = loadContractArtifact();
        OracleExecuteRequest oracleRequest = new OracleExecuteRequest();
        oracleRequest.setDestinationNetworkId(new OracleExecuteRequest.NetworkIdentification(
                firstNonBlank(request.getNetworkId(), defaultNetworkId),
                firstNonBlank(request.getLedgerType(), defaultLedgerType)));
        oracleRequest.setTaskType(firstNonBlank(request.getTaskType(), "UPDATE"));

        OracleExecuteRequest.DestinationContract destinationContract = new OracleExecuteRequest.DestinationContract();
        destinationContract.setArtifact(artifact);
        destinationContract.setContractAddress(contractAddress);
        destinationContract.setMethodName(SAVE_DOCUMENT_METHOD);
        destinationContract.setParams(new Object[] {
            document.getDocumentId(),
            document.getHash(),
            document.getStatusId(),
            document.getTypeId(),
            document.getName(),
            valueOrEmpty(document.getDescription()),
            valueOrEmpty(document.getExpireDate()),
            document.getSubmitter(),
            String.join(",", document.getRelevantParties() != null ? document.getRelevantParties() : List.of())
        });
        oracleRequest.setDestinationContract(destinationContract);
        return oracleRequest;
    }

    private Map<String, Object> loadContractArtifact() throws IOException {
        Path path = Path.of(contractArtifactPath).normalize();
        if (!Files.exists(path)) {
            throw new IllegalStateException("Oracle contract artifact not found at " + contractArtifactPath
                    + ". Run `npx hardhat compile` from EVM or configure satp.oracle.contract-artifact-path.");
        }
        return objectMapper.readValue(Files.readString(path), new TypeReference<>() {});
    }

    private void validateDocument(DocumentDto document) {
        if (document == null) {
            throw new IllegalArgumentException("document is required");
        }
        require(document.getDocumentId(), "document.id/documentId");
        require(document.getHash(), "document.hash");
        if (document.getStatusId() == null) {
            throw new IllegalArgumentException("document.statusId is required");
        }
        require(document.getTypeId(), "document.typeId");
        require(document.getName(), "document.name");
        require(document.getSubmitter(), "document.submitter");
    }

    private void require(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
    }

    private String valueOrEmpty(String value) {
        return value != null ? value : "";
    }

    private String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        return null;
    }

    private DocumentTransferResponse buildResponse(
            boolean success,
            int statusCode,
            String contractAddress,
            String networkId,
            String correlationId,
            String body,
            String message) {
        DocumentTransferResponse response = new DocumentTransferResponse();
        response.setSuccess(success);
        response.setStatusCode(statusCode);
        response.setGatewayUrl(gatewayExecuteUrl);
        response.setNetworkId(networkId);
        response.setContractAddress(contractAddress);
        response.setMethodName(SAVE_DOCUMENT_METHOD);
        response.setCorrelationId(correlationId);
        response.setGatewayResponseBody(body);
        response.setMessage(message);
        return response;
    }
}
