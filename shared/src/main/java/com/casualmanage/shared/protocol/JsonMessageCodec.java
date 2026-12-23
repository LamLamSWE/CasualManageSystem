package com.casualmanage.shared.protocol;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

public final class JsonMessageCodec {
    private final ObjectMapper objectMapper;

    public JsonMessageCodec() {
        JsonFactory factory = JsonFactory.builder()
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .build();
        objectMapper = new ObjectMapper(factory)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    public byte[] encode(Object message) throws IOException {
        return objectMapper.writeValueAsBytes(message);
    }

    public RequestEnvelope decodeRequest(byte[] json) throws IOException {
        RequestEnvelope request = objectMapper.readValue(json, RequestEnvelope.class);
        if (request.protocolVersion() != ProtocolMessages.VERSION) {
            throw new UnsupportedProtocolVersionException(request.protocolVersion(), request.requestId());
        }
        return request;
    }

    public ResponseEnvelope decodeResponse(byte[] json) throws IOException {
        ResponseEnvelope response = objectMapper.readValue(json, ResponseEnvelope.class);
        if (response.protocolVersion() != ProtocolMessages.VERSION) {
            throw new UnsupportedProtocolVersionException(response.protocolVersion(), response.requestId());
        }
        return response;
    }
}
