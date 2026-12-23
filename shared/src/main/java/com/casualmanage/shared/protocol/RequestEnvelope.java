package com.casualmanage.shared.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Objects;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RequestEnvelope(
        int protocolVersion,
        String requestId,
        String type,
        String sessionToken,
        JsonNode payload
) {
    public RequestEnvelope {
        if (protocolVersion < 1) {
            throw new IllegalArgumentException("protocolVersion must be positive");
        }
        Objects.requireNonNull(requestId, "requestId");
        if (!UUID.fromString(requestId).toString().equalsIgnoreCase(requestId)) {
            throw new IllegalArgumentException("requestId must be a canonical UUID");
        }
        if (type == null || !type.matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new IllegalArgumentException("type must be a protocol identifier");
        }
        if (sessionToken != null && sessionToken.length() > 256) {
            throw new IllegalArgumentException("sessionToken exceeds the protocol limit");
        }
        if (payload == null || !payload.isObject()) {
            throw new IllegalArgumentException("payload must be a JSON object");
        }
    }
}
