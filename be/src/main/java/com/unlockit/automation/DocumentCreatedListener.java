package com.unlockit.automation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unlockit.api.client.CantonApiClient;
import com.unlockit.api.dto.CantonActiveContractsRequest;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

@ApplicationScoped
public class DocumentCreatedListener {
    private static final Logger LOG = Logger.getLogger(DocumentCreatedListener.class);

    @ConfigProperty(name = "satp.documents.listener.enabled", defaultValue = "false")
    boolean listenerEnabled;

    @ConfigProperty(name = "satp.documents.listener.startup-reconcile.enabled", defaultValue = "true")
    boolean startupReconcileEnabled;

    @ConfigProperty(name = "satp.documents.listener.subscribe.enabled", defaultValue = "false")
    boolean subscribeEnabled;

    @ConfigProperty(name = "canton.document.template-id")
    Optional<String> documentTemplateId;

    @ConfigProperty(name = "canton.api.operator-party-id")
    String operatorPartyId;

    @ConfigProperty(name = "satp.documents.listener.poll-interval-ms", defaultValue = "5000")
    long pollIntervalMs;

    private final AtomicBoolean livePollingRunning = new AtomicBoolean(false);
    private volatile ScheduledExecutorService livePollingExecutor;
    private volatile String lastProcessedOffset;

    @Inject
    @RestClient
    CantonApiClient cantonApiClient;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    DocumentCreatedProcessor processor;

    void onStart(@Observes StartupEvent ev) {
        if (!listenerEnabled) {
            LOG.info("DocumentCreatedListener is disabled. Enable with satp.documents.listener.enabled=true.");
            return;
        }

        if (startupReconcileEnabled) {
            reconcileActiveDocumentContracts();
        } else {
            LOG.info("DocumentCreatedListener startup reconciliation is disabled.");
        }

        if (!subscribeEnabled) {
            LOG.info("DocumentCreatedListener live subscription is disabled; startup reconciliation only.");
            return;
        }

        startLiveDocumentPolling();
    }

    void onStop(@Observes ShutdownEvent ev) {
        stopLiveDocumentPolling();
    }

    private void reconcileActiveDocumentContracts() {
        if (operatorPartyId == null || operatorPartyId.isBlank()) {
            LOG.warn("Skipping document startup reconciliation because canton.api.operator-party-id is not configured.");
            return;
        }

        try {
            String authHeader = "Bearer " + createOperatorToken();
            String ledgerEnd = getLedgerEndOffset(authHeader);
            CantonActiveContractsRequest request = buildActiveContractsRequest(operatorPartyId, documentTemplateId.orElse(""), ledgerEnd);
            List<Object> activeContracts = cantonApiClient.getActiveContracts(authHeader, request);
            List<Object> contractEntries = activeContracts != null ? activeContracts : List.of();
            int matched = 0;
            int processed = 0;
            Set<String> skippedTemplateIds = new LinkedHashSet<>();
            int skippedWithoutTemplateId = 0;

            LOG.infof("Document startup reconciliation fetched %d active contract entries", contractEntries.size());
            for (Object activeContract : contractEntries) {
                if (!isDocumentContract(activeContract)) {
                    String templateId = templateId(activeContract);
                    if (templateId == null || templateId.isBlank()) {
                        skippedWithoutTemplateId++;
                    } else if (skippedTemplateIds.size() < 10) {
                        skippedTemplateIds.add(templateId);
                    }
                    continue;
                }
                matched++;
                try {
                    processor.processActiveContract(activeContract);
                    processed++;
                } catch (Exception e) {
                    LOG.warnf(e, "Failed to transfer active document contract during startup reconciliation; continuing");
                }
            }

            if (!skippedTemplateIds.isEmpty() || skippedWithoutTemplateId > 0) {
                LOG.debugf("Document startup reconciliation skipped non-document contracts: templateIds=%s withoutTemplateId=%d",
                    skippedTemplateIds, skippedWithoutTemplateId);
            }
            LOG.infof("Document startup reconciliation completed: active=%d matched=%d processed=%d",
                contractEntries.size(), matched, processed);
        } catch (Exception e) {
            LOG.warnf(e, "Document startup reconciliation failed; backend startup will continue");
        }
    }

    private void startLiveDocumentPolling() {
        if (operatorPartyId == null || operatorPartyId.isBlank()) {
            LOG.warn("Skipping live document polling because canton.api.operator-party-id is not configured.");
            return;
        }
        if (!livePollingRunning.compareAndSet(false, true)) {
            LOG.debug("Live document polling is already running.");
            return;
        }

        String authHeader = "Bearer " + createOperatorToken();
        try {
            lastProcessedOffset = getLedgerEndOffset(authHeader);
        } catch (Exception e) {
            lastProcessedOffset = "0";
            LOG.warnf(e, "Failed to read Canton ledger end before live polling; starting from offset 0");
        }

        long intervalMs = pollIntervalMs > 0 ? pollIntervalMs : 5000;
        livePollingExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "document-created-canton-poller");
            thread.setDaemon(true);
            return thread;
        });
        livePollingExecutor.scheduleWithFixedDelay(this::pollLiveDocumentContractsSafely, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
        LOG.infof("DocumentCreatedListener live polling enabled: intervalMs=%d initialOffset=%s", intervalMs, lastProcessedOffset);
    }

    private void stopLiveDocumentPolling() {
        livePollingRunning.set(false);
        ScheduledExecutorService executor = livePollingExecutor;
        livePollingExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
            LOG.info("DocumentCreatedListener live polling stopped.");
        }
    }

    private void pollLiveDocumentContractsSafely() {
        if (!livePollingRunning.get()) {
            return;
        }
        try {
            pollLiveDocumentContracts();
        } catch (Exception e) {
            LOG.warnf(e, "Document live polling failed; will retry on next interval");
        }
    }

    private void pollLiveDocumentContracts() {
        String authHeader = "Bearer " + createOperatorToken();
        String previousOffset = lastProcessedOffset;
        String currentOffset = getLedgerEndOffset(authHeader);
        if (isSameOffset(previousOffset, currentOffset)) {
            return;
        }

        CantonActiveContractsRequest request = buildActiveContractsRequest(operatorPartyId, documentTemplateId.orElse(""), currentOffset);
        List<Object> activeContracts = cantonApiClient.getActiveContracts(authHeader, request);
        List<Object> contractEntries = activeContracts != null ? activeContracts : List.of();
        int matched = 0;
        int processed = 0;
        for (Object activeContract : contractEntries) {
            if (!isDocumentContract(activeContract)) {
                continue;
            }
            matched++;
            try {
                processor.processActiveContract(activeContract);
                processed++;
            } catch (Exception e) {
                LOG.warnf(e, "Failed to transfer live document contract; continuing");
            }
        }

        lastProcessedOffset = currentOffset;
        if (matched > 0) {
            LOG.infof("Document live polling completed: previousOffset=%s currentOffset=%s matched=%d processed=%d",
                previousOffset, currentOffset, matched, processed);
        } else {
            LOG.debugf("Document live polling advanced: previousOffset=%s currentOffset=%s active=%d matched=0",
                previousOffset, currentOffset, contractEntries.size());
        }
    }

    private CantonActiveContractsRequest buildActiveContractsRequest(String partyId, String templateId, String offset) {
        CantonActiveContractsRequest.FilterConfig filterConfig;
        if (templateId != null && !templateId.isBlank()) {
            var templateFilterValue = new CantonActiveContractsRequest.FilterConfig.PartyFilter
                .TemplateFilterWrapper.IdentifierFilter.TemplateFilter.TemplateFilterValue(templateId, true);
            var templateFilter = new CantonActiveContractsRequest.FilterConfig.PartyFilter
                .TemplateFilterWrapper.IdentifierFilter.TemplateFilter(templateFilterValue);
            var identifierFilter = new CantonActiveContractsRequest.FilterConfig.PartyFilter
                .TemplateFilterWrapper.IdentifierFilter(templateFilter);
            var templateFilterWrapper = new CantonActiveContractsRequest.FilterConfig.PartyFilter
                .TemplateFilterWrapper(identifierFilter);
            var partyFilter = new CantonActiveContractsRequest.FilterConfig.PartyFilter(List.of(templateFilterWrapper));
            filterConfig = new CantonActiveContractsRequest.FilterConfig(Map.of(partyId, partyFilter));
        } else {
            filterConfig = new CantonActiveContractsRequest.FilterConfig(Map.of(partyId,
                new CantonActiveContractsRequest.FilterConfig.PartyFilter(List.of())));
        }
        return new CantonActiveContractsRequest(filterConfig, true, offset);
    }

    private boolean isDocumentContract(Object activeContract) {
        JsonNode root = objectMapper.valueToTree(activeContract);
        String templateId = templateId(root);
        String configuredTemplateId = documentTemplateId.orElse("");
        if (!configuredTemplateId.isBlank()) {
            return templateId != null && configuredTemplateId.trim().equals(templateId.trim());
        }

        JsonNode payload = findPayload(root);
        return hasField(payload, "id")
                && hasField(payload, "hash")
                && hasField(payload, "statusId")
                && hasField(payload, "typeId")
                && hasField(payload, "name");
    }

    private String templateId(Object activeContract) {
        return templateId(objectMapper.valueToTree(activeContract));
    }

    private String templateId(JsonNode root) {
        JsonNode event = findCreatedEvent(root);
        return firstText(event, "templateId", "templateIdAtOffset") != null
            ? firstText(event, "templateId", "templateIdAtOffset")
            : firstText(root, "templateId", "templateIdAtOffset");
    }

    private JsonNode findPayload(JsonNode root) {
        JsonNode event = findCreatedEvent(root);
        JsonNode payload = firstObject(event, "payload", "createArgument", "createArguments", "argument");
        if (payload == null) {
            payload = firstObject(root, "payload", "createArgument", "createArguments", "argument");
        }
        return payload != null ? payload : event;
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

    private boolean hasField(JsonNode node, String name) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return false;
        }
        if (node.has(name)) {
            return true;
        }
        JsonNode fields = node.get("fields");
        if (fields != null && fields.isArray()) {
            for (JsonNode field : fields) {
                if (name.equals(firstText(field, "label", "fieldName"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private JsonNode firstObject(JsonNode root, String... names) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return null;
        }
        for (String name : names) {
            JsonNode value = root.get(name);
            if (value != null && value.isObject()) {
                return value;
            }
        }
        return null;
    }

    private String firstText(JsonNode root, String... names) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return null;
        }
        for (String name : names) {
            JsonNode value = root.get(name);
            if (value != null && !value.isNull()) {
                return value.asText();
            }
        }
        return null;
    }

    private boolean isSameOffset(String first, String second) {
        String normalizedFirst = first != null ? first.trim() : "";
        String normalizedSecond = second != null ? second.trim() : "";
        return normalizedFirst.equals(normalizedSecond);
    }

    private String getLedgerEndOffset(String authHeader) {
        Object ledgerEnd = cantonApiClient.getLedgerEnd(authHeader);
        JsonNode root = objectMapper.valueToTree(ledgerEnd);
        String offset = firstText(root, "offset", "ledgerEnd", "value");
        return offset != null && !offset.isBlank() ? offset.trim() : "0";
    }

    private String createOperatorToken() {
        return "eyJhbGciOiJub25lIn0.eyJzdWIiOiJvcGVyYXRvciJ9.c2ln";
    }
}
