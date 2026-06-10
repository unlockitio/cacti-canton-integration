package com.unlockit.automation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unlockit.api.dto.DocumentDto;
import com.unlockit.api.dto.DocumentTransferRequest;
import com.unlockit.api.dto.DocumentTransferResponse;
import com.unlockit.api.service.DocumentsService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class DocumentCreatedProcessor {
    private static final Logger LOG = Logger.getLogger(DocumentCreatedProcessor.class);

    @Inject
    DocumentsService documentsService;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "satp.documents.listener.idempotency.enabled", defaultValue = "true")
    boolean idempotencyEnabled;

    private final Set<String> processedDocuments = ConcurrentHashMap.newKeySet();

    public void processDocument(DocumentDto document) {
        String idempotencyKey = idempotencyKey(document);
        if (idempotencyEnabled && idempotencyKey != null && processedDocuments.contains(idempotencyKey)) {
            LOG.infof("Skipping already processed document CreatedEvent: %s", idempotencyKey);
            return;
        }

        LOG.infof("Processing document CreatedEvent for document id: %s", document != null ? document.getDocumentId() : null);
        DocumentTransferRequest request = new DocumentTransferRequest();
        request.setDocument(document);
        DocumentTransferResponse response = documentsService.transferDocument(request);
        if (response != null && !response.isSuccess()) {
            throw new IllegalStateException("Document transfer failed: " + response.getMessage());
        }
        if (idempotencyEnabled && idempotencyKey != null) {
            processedDocuments.add(idempotencyKey);
        }
    }

    public void processCreatedEvent(Map<String, Object> createdEvent) {
        LOG.debug("Received raw document CreatedEvent for SATP gateway transfer");
        processActiveContract(createdEvent);
    }

    public void processActiveContract(Object activeContract) {
        DocumentDto document = mapActiveContract(activeContract);
        processDocument(document);
    }

    public DocumentDto mapActiveContract(Object activeContract) {
        JsonNode root = objectMapper.valueToTree(activeContract);
        JsonNode event = findCreatedEvent(root);

        JsonNode payload = firstObject(event, "payload", "createArgument", "createArguments", "argument");
        if (payload == null) {
            payload = firstObject(root, "payload", "createArgument", "createArguments", "argument");
        }
        if (payload == null || payload.isMissingNode() || payload.isNull()) {
            payload = event;
        }

        DocumentDto document = new DocumentDto();
        document.setDocumentId(asString(field(payload, "id")));
        document.setHash(asString(field(payload, "hash")));
        document.setStatusId(asLong(field(payload, "statusId")));
        document.setTypeId(asString(field(payload, "typeId")));
        document.setName(asString(field(payload, "name")));
        document.setDescription(asString(field(payload, "description")));
        document.setExpireDate(asString(field(payload, "expireDate")));
        document.setSubmitter(asString(field(payload, "submitter")));
        document.setRelevantParties(asStringList(field(payload, "relevantParties")));
        document.setDamlContractId(asString(firstValue(event, root, "contractId", "contractIdAtOffset")));
        document.setTemplateId(asString(firstValue(event, root, "templateId")));
        return document;
    }

    private String idempotencyKey(DocumentDto document) {
        if (document == null) {
            return null;
        }
        if (isNotBlank(document.getDamlContractId())) {
            return document.getDamlContractId();
        }
        if (isNotBlank(document.getDocumentId()) && isNotBlank(document.getHash())) {
            return document.getDocumentId() + ":" + document.getHash();
        }
        return null;
    }

    private JsonNode findCreatedEvent(JsonNode root) {
        JsonNode entry = firstObject(root, "contractEntry");
        JsonNode activeContract = firstObject(entry, "JsActiveContract", "activeContract");
        JsonNode event = firstObject(activeContract, "createdEvent", "created", "event");
        if (event != null) {
            return event;
        }
        event = firstObject(root, "createdEvent", "created", "event");
        return event != null ? event : root;
    }

    private JsonNode firstObject(JsonNode root, String... names) {
        JsonNode value = firstValue(root, names);
        return value != null && value.isObject() ? value : null;
    }

    private JsonNode firstValue(JsonNode primary, JsonNode secondary, String... names) {
        JsonNode value = firstValue(primary, names);
        return value != null ? value : firstValue(secondary, names);
    }

    private JsonNode firstValue(JsonNode root, String... names) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return null;
        }
        for (String name : names) {
            JsonNode direct = root.get(name);
            if (direct != null && !direct.isNull()) {
                return direct;
            }
        }
        return null;
    }

    private JsonNode field(JsonNode payload, String name) {
        JsonNode direct = firstValue(payload, name);
        if (direct != null) {
            return unwrapValue(direct);
        }

        JsonNode fields = firstValue(payload, "fields");
        if (fields != null && fields.isArray()) {
            for (JsonNode field : fields) {
                if (name.equals(asString(firstValue(field, "label", "fieldName")))) {
                    return unwrapValue(firstValue(field, "value"));
                }
            }
        }
        return null;
    }

    private JsonNode unwrapValue(JsonNode value) {
        JsonNode current = value;
        while (current != null && current.isObject()) {
            JsonNode nested = firstValue(current, "value", "Text", "Int64", "Numeric", "Party", "Date", "Timestamp", "List");
            if (nested == null || nested == current) {
                return current;
            }
            current = nested;
        }
        return current;
    }

    private String asString(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (value.isTextual()) {
            return value.asText();
        }
        if (value.isNumber() || value.isBoolean()) {
            return value.asText();
        }
        return value.toString();
    }

    private Long asLong(JsonNode value) {
        String text = asString(value);
        if (text == null || text.isBlank()) {
            return null;
        }
        return Long.parseLong(text);
    }

    private List<String> asStringList(JsonNode value) {
        List<String> result = new ArrayList<>();
        JsonNode list = unwrapValue(value);
        if (list == null || list.isMissingNode() || list.isNull()) {
            return result;
        }
        if (list.isArray()) {
            list.forEach(item -> {
                String text = asString(unwrapValue(item));
                if (isNotBlank(text)) {
                    result.add(text);
                }
            });
            return result;
        }
        String text = asString(list);
        if (isNotBlank(text)) {
            result.add(text);
        }
        return result;
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}
