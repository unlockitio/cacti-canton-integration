package com.unlockit.automation;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class DocumentCreatedListener {
    private static final Logger LOG = Logger.getLogger(DocumentCreatedListener.class);

    @ConfigProperty(name = "satp.documents.listener.enabled", defaultValue = "false")
    boolean listenerEnabled;

    @Inject
    DocumentCreatedProcessor processor;

    void onStart(@Observes StartupEvent ev) {
        if (!listenerEnabled) {
            LOG.info("DocumentCreatedListener is disabled. Enable with satp.documents.listener.enabled=true.");
            return;
        }

        LOG.info("DocumentCreatedListener enabled; document CreatedEvent stream wiring is pending DAML generated bindings.");
        // TODO: Subscribe to Canton CreatedEvents for the Document template once generated bindings are available.
        // The listener should filter document creation events and call processor.processCreatedEvent(...).
    }
}
