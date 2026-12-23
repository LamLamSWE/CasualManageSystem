package com.casualmanage.shared.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Objects;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResponseEnvelope(
        int protocolVersion,
        String requestId,
        String type,
        ResponseStatus status,
        JsonNode payload,
        ErrorPayload error
) {
    public ResponseEnvelope {
        if (protocolVersion < 1) {
            throw new IllegalArgumentException("protocolVersion must be positive");
        }
        Objects.requireNonNull(requestId, "requestId");
        if (!UUID.fromString(requestId).toString().equalsIgnoreCase(requestId)) {
            throw new IllegalArgumentException("requestId must be a canonical UUID");
        }
        if (!"RESPONSE".equals(type)) {
            throw new IllegalArgumentException("type must be RESPONSE");
        }
        Objects.requireNonNull(status, "status");
        if (status == ResponseStatus.OK && (payload == null || !payload.isObject() || error != null)) {
            throw new IllegalArgumentException("successful response requires object payload and no error");
        }
        if (status == ResponseStatus.ERROR && (error == null || payload != null)) {
            throw new IllegalArgumentException("error response requires error and no payload");
        }
    }

    public static ResponseEnvelope success(String requestId, JsonNode payload) {
        return new ResponseEnvelope(
                ProtocolMessages.VERSION,
                requestId,
                ProtocolMessages.RESPONSE,
                ResponseStatus.OK,
                payload,
                null
        );
    }

    public static ResponseEnvelope error(
            String requestId,
            String code,
            String message,
            boolean retryable
    ) {
        return new ResponseEnvelope(
                ProtocolMessages.VERSION,
                requestId,
                ProtocolMessages.RESPONSE,
                ResponseStatus.ERROR,
                null,
                new ErrorPayload(code, message, retryable, null)
        );
    }

    public static ResponseEnvelope error(
            String requestId,
            String code,
            String message,
            boolean retryable,
            Integer retryAfterSeconds
    ) {
        return new ResponseEnvelope(
                ProtocolMessages.VERSION,
                requestId,
                ProtocolMessages.RESPONSE,
                ResponseStatus.ERROR,
                null,
                new ErrorPayload(code, message, retryable, retryAfterSeconds)
        );
    }
}
