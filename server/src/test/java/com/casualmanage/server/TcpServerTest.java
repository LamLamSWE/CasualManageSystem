package com.casualmanage.server;

import com.casualmanage.shared.protocol.JsonMessageCodec;
import com.casualmanage.shared.protocol.LengthPrefixedJsonCodec;
import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.net.Socket;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TcpServerTest {
    @Test
    void acceptsRequestAndReturnsCorrelatedResponse() throws Exception {
        try (TcpServer server = new TcpServer(
                "127.0.0.1",
                0,
                2,
                2,
                request -> ResponseEnvelope.success(
                        request.requestId(),
                        JsonNodeFactory.instance.objectNode().put("pong", true)
                )
        )) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getPort())) {
                socket.setSoTimeout(2000);
                JsonMessageCodec jsonCodec = new JsonMessageCodec();
                LengthPrefixedJsonCodec frameCodec = new LengthPrefixedJsonCodec();
                String requestId = UUID.randomUUID().toString();
                RequestEnvelope request = new RequestEnvelope(
                        ProtocolMessages.VERSION,
                        requestId,
                        ProtocolMessages.PING,
                        null,
                        JsonNodeFactory.instance.objectNode()
                );

                frameCodec.writeFrame(socket.getOutputStream(), jsonCodec.encode(request));
                ResponseEnvelope response = jsonCodec.decodeResponse(frameCodec.readFrame(socket.getInputStream()));

                assertEquals(requestId, response.requestId());
                assertEquals("true", response.payload().path("pong").asText());
            }
        }
    }

    @Test
    void processesRequestsFromMultipleClientsConcurrently() throws Exception {
        CountDownLatch handlersStarted = new CountDownLatch(2);
        CountDownLatch allowResponses = new CountDownLatch(1);
        try (TcpServer server = new TcpServer(
                "127.0.0.1",
                0,
                2,
                2,
                request -> {
                    handlersStarted.countDown();
                    if (!allowResponses.await(2, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting for concurrent request handlers");
                    }
                    return ResponseEnvelope.success(
                            request.requestId(),
                            JsonNodeFactory.instance.objectNode()
                    );
                }
        )) {
            server.start();
            try (Socket firstSocket = new Socket("127.0.0.1", server.getPort());
                 Socket secondSocket = new Socket("127.0.0.1", server.getPort())) {
                firstSocket.setSoTimeout(3000);
                secondSocket.setSoTimeout(3000);
                JsonMessageCodec jsonCodec = new JsonMessageCodec();
                LengthPrefixedJsonCodec frameCodec = new LengthPrefixedJsonCodec();
                String firstRequestId = UUID.randomUUID().toString();
                String secondRequestId = UUID.randomUUID().toString();

                frameCodec.writeFrame(firstSocket.getOutputStream(), jsonCodec.encode(pingRequest(firstRequestId)));
                frameCodec.writeFrame(secondSocket.getOutputStream(), jsonCodec.encode(pingRequest(secondRequestId)));

                try {
                    assertTrue(handlersStarted.await(1, TimeUnit.SECONDS));
                } finally {
                    allowResponses.countDown();
                }

                ResponseEnvelope firstResponse =
                        jsonCodec.decodeResponse(frameCodec.readFrame(firstSocket.getInputStream()));
                ResponseEnvelope secondResponse =
                        jsonCodec.decodeResponse(frameCodec.readFrame(secondSocket.getInputStream()));
                assertEquals(firstRequestId, firstResponse.requestId());
                assertEquals(secondRequestId, secondResponse.requestId());
            }
        }
    }

    @Test
    void closesConnectionWhenRequestHandlerExceedsDeadline() throws Exception {
        CountDownLatch handlerStarted = new CountDownLatch(1);
        try (TcpServer server = new TcpServer(
                "127.0.0.1",
                0,
                1,
                1,
                request -> {
                    handlerStarted.countDown();
                    Thread.sleep(TimeUnit.SECONDS.toMillis(5));
                    return ResponseEnvelope.success(
                            request.requestId(),
                            JsonNodeFactory.instance.objectNode()
                    );
                },
                Duration.ofMillis(100)
        )) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getPort())) {
                socket.setSoTimeout(2000);
                JsonMessageCodec jsonCodec = new JsonMessageCodec();
                LengthPrefixedJsonCodec frameCodec = new LengthPrefixedJsonCodec();
                RequestEnvelope request = pingRequest(UUID.randomUUID().toString());

                frameCodec.writeFrame(socket.getOutputStream(), jsonCodec.encode(request));
                assertTrue(handlerStarted.await(1, TimeUnit.SECONDS));
                assertNull(frameCodec.readFrame(socket.getInputStream()));
            }
        }
    }

    private static RequestEnvelope pingRequest(String requestId) {
        return new RequestEnvelope(
                ProtocolMessages.VERSION,
                requestId,
                ProtocolMessages.PING,
                null,
                JsonNodeFactory.instance.objectNode()
        );
    }
}