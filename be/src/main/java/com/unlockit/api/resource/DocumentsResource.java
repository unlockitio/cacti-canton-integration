package com.unlockit.api.resource;

import com.unlockit.api.dto.DocumentTransferRequest;
import com.unlockit.api.dto.DocumentTransferResponse;
import com.unlockit.api.service.DocumentsService;
import com.unlockit.api.service.UserAccountService;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import org.jboss.logging.Logger;

@Path("/api/documents")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class DocumentsResource {
    private static final Logger LOG = Logger.getLogger(DocumentsResource.class);

    @Inject
    DocumentsService documentsService;

    @Inject
    UserAccountService userAccountService;

    @POST
    @Path("/transfer")
    public Response transferDocument(
            @HeaderParam("Authorization") String authorization,
            DocumentTransferRequest request) {
        LOG.debug("Received document transfer request");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            LOG.warn("Missing or invalid Authorization header");
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "Missing or invalid Authorization header"))
                    .build();
        }
        String token = authorization.substring(7).replaceAll("\\s+", "");
        if (!userAccountService.validateTokenFormat(token)) {
            LOG.warn("Invalid JWT token format");
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "Invalid JWT token format"))
                    .build();
        }

        try {
            DocumentTransferResponse response = documentsService.transferDocument(request);
            return Response.status(response.isSuccess()
                            ? Response.Status.OK
                            : Response.Status.BAD_GATEWAY)
                    .entity(response)
                    .build();
        } catch (IllegalArgumentException e) {
            LOG.warnf("Invalid document transfer request: %s", e.getMessage());
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Invalid document transfer request", "message", e.getMessage()))
                    .build();
        } catch (Exception e) {
            LOG.errorf(e, "Error transferring document: %s", e.getMessage());
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("error", "Error transferring document", "message", e.getMessage()))
                    .build();
        }
    }
}
