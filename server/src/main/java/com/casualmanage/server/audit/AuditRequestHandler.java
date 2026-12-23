package com.casualmanage.server.audit;

import com.casualmanage.server.auth.AuthorizationRouter;
import com.casualmanage.server.auth.Role;
import com.casualmanage.server.auth.SessionPrincipal;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.sql.SQLException;
import java.util.Set;
import java.util.logging.Logger;

public final class AuditRequestHandler {
    private static final Logger LOGGER = Logger.getLogger(AuditRequestHandler.class.getName());
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final AuditService service;

    public AuditRequestHandler(AuditService service) {
        if (service == null) {
            throw new IllegalArgumentException("service must not be null");
        }
        this.service = service;
    }

    public void register(AuthorizationRouter router) {
        if (router == null) {
            throw new IllegalArgumentException("router must not be null");
        }
        router.register("ADMIN_AUDIT_LIST", Set.of(Role.ADMIN), this::listAll);
        router.register("HR_AUDIT_LIST", Set.of(Role.HR), this::listHrEvents);
    }

    private ResponseEnvelope listAll(RequestEnvelope request, SessionPrincipal principal) {
        return listEvents(request, () -> service.listAll(
                optionalInt(request.payload(), "offset", 0),
                optionalInt(request.payload(), "limit", 100)
        ));
    }

    private ResponseEnvelope listHrEvents(RequestEnvelope request, SessionPrincipal principal) {
        return listEvents(request, () -> service.listHrEvents(
                principal.accountId(),
                optionalInt(request.payload(), "offset", 0),
                optionalInt(request.payload(), "limit", 100)
        ));
    }

    private ResponseEnvelope listEvents(RequestEnvelope request, EventSupplier supplier) {
        if (!hasOnlyFields(request.payload(), Set.of("offset", "limit"))) {
            return invalid(request, "Audit query contains unsupported fields.");
        }
        try {
            ArrayNode events = JsonNodeFactory.instance.arrayNode();
            for (AuditEventRecord event : supplier.get()) {
                events.add(eventJson(event));
            }
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().set("events", events)
            );
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            LOGGER.warning("Audit repository unavailable (" + exception.getClass().getSimpleName() + ").");
            return ResponseEnvelope.error(
                    request.requestId(),
                    "SERVER_UNAVAILABLE",
                    "Audit history is temporarily unavailable.",
                    true
            );
        }
    }

    private static ObjectNode eventJson(AuditEventRecord event) throws SQLException {
        JsonNode details;
        try {
            details = OBJECT_MAPPER.readTree(event.detailsJson());
        } catch (Exception exception) {
            throw new SQLException("Stored audit details are invalid JSON", exception);
        }
        ObjectNode json = JsonNodeFactory.instance.objectNode()
                .put("auditId", event.auditId())
                .put("sourceType", event.sourceType())
                .put("actorLoginName", event.actorLoginName() == null ? "SYSTEM" : event.actorLoginName())
                .put("actionCode", event.actionCode())
                .put("entityType", event.entityType())
                .put("entityId", event.entityId())
                .put("occurredAt", event.occurredAt().toString())
                .set("details", details);
        if (event.actorAccountId() == null) {
            json.putNull("actorAccountId");
        } else {
            json.put("actorAccountId", event.actorAccountId());
        }
        return json;
    }

    private static int optionalInt(JsonNode payload, String field, int defaultValue) {
        JsonNode value = payload.get(field);
        if (value == null) {
            return defaultValue;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return value.intValue();
    }

    private static boolean hasOnlyFields(JsonNode payload, Set<String> allowed) {
        if (payload == null || !payload.isObject()) {
            return false;
        }
        var names = payload.fieldNames();
        while (names.hasNext()) {
            if (!allowed.contains(names.next())) {
                return false;
            }
        }
        return true;
    }

    private static ResponseEnvelope invalid(RequestEnvelope request, String message) {
        return ResponseEnvelope.error(request.requestId(), "INVALID_REQUEST", message, false);
    }

    @FunctionalInterface
    private interface EventSupplier {
        java.util.List<AuditEventRecord> get() throws SQLException;
    }
}
