package com.casualmanage.client;

import com.casualmanage.shared.protocol.JsonMessageCodec;
import com.casualmanage.shared.protocol.LengthPrefixedJsonCodec;
import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TcpClientTest {
    @Test
    void sendsRequestAndReadsMatchingResponse() throws Exception {
        try (ServerSocket listener = new ServerSocket(0, 10,
                java.net.InetAddress.getByName("127.0.0.1"))) {
            CompletableFuture<Void> serverTask = CompletableFuture.runAsync(() -> {
                try (Socket socket = listener.accept()) {
                    JsonMessageCodec jsonCodec = new JsonMessageCodec();
                    LengthPrefixedJsonCodec frameCodec = new LengthPrefixedJsonCodec();
                    var request = jsonCodec.decodeRequest(frameCodec.readFrame(socket.getInputStream()));
                    ResponseEnvelope response = ResponseEnvelope.success(
                            request.requestId(),
                            JsonNodeFactory.instance.objectNode().put("serverTime", "test-time")
                    );
                    frameCodec.writeFrame(socket.getOutputStream(), jsonCodec.encode(response));
                } catch (Exception exception) {
                    throw new RuntimeException(exception);
                }
            });

            try (TcpClient client = new TcpClient()) {
                ResponseEnvelope response = client.send(
                        "127.0.0.1",
                        listener.getLocalPort(),
                        ProtocolMessages.PING
                );
                assertEquals("test-time", response.payload().path("serverTime").asText());
            }
            serverTask.get(2, TimeUnit.SECONDS);
        }
    }
}
