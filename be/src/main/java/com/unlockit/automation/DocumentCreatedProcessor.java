package com.unlockit.automation;

import com.unlockit.api.dto.DocumentDto;
import com.unlockit.api.dto.DocumentTransferRequest;
import com.unlockit.api.service.DocumentsService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Map;
import org.jboss.logging.Logger;

@ApplicationScoped
public class DocumentCreatedProcessor {
    private static final Logger LOG = Logger.getLogger(DocumentCreatedProcessor.class);

    @Inject
    DocumentsService documentsService;

    public void processDocument(DocumentDto document) {
        LOG.infof("Processing document CreatedEvent for document id: %s", document != null ? document.getDocumentId() : null);
        DocumentTransferRequest request = new DocumentTransferRequest();
        request.setDocument(document);
        documentsService.transferDocument(request);
    }

    public void processCreatedEvent(Map<String, Object> createdEvent) {
        LOG.debug("Received raw document CreatedEvent for SATP gateway transfer");
        DocumentDto document = mapCreatedEvent(createdEvent);
        processDocument(document);
    }

    @SuppressWarnings("unchecked")
    private DocumentDto mapCreatedEvent(Map<String, Object> createdEvent) {
        Object payload = createdEvent != null ? createdEvent.getOrDefault("payload", createdEvent) : null;
        if (!(payload instanceof Map)) {
            throw new IllegalArgumentException("CreatedEvent payload is required to map a document");
        }

        Map<String, Object> values = (Map<String, Object>) payload;
        DocumentDto document = new DocumentDto();
        document.setDocumentId(asString(values.get("id")));
        document.setHash(asString(values.get("hash")));
        document.setStatusId(asLong(values.get("statusId")));
        document.setTypeId(asString(values.get("typeId")));
        document.setName(asString(values.get("name")));
        document.setDescription(asString(values.get("description")));
        document.setExpireDate(asString(values.get("expireDate")));
        document.setSubmitter(asString(values.get("submitter")));
        Object relevantParties = values.get("relevantParties");
        if (relevantParties instanceof List) {
            document.setRelevantParties(((List<?>) relevantParties).stream().map(String::valueOf).toList());
        }
        document.setDamlContractId(asString(createdEvent.get("contractId")));
        document.setTemplateId(asString(createdEvent.get("templateId")));
        return document;
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }
}
