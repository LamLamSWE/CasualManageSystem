package com.casualmanage.client;

import com.casualmanage.shared.protocol.JsonMessageCodec;
import com.casualmanage.shared.protocol.LengthPrefixedJsonCodec;
import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.UUID;

public final class TcpClient implements AutoCloseable {
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    private static final int READ_TIMEOUT_MILLIS = 30_000;

    private final JsonMessageCodec messageCodec = new JsonMessageCodec();
    private final LengthPrefixedJsonCodec frameCodec = new LengthPrefixedJsonCodec();
    private Socket socket;
    private String connectedHost;
    private int connectedPort;

    public synchronized ResponseEnvelope send(String host, int port, String type) throws IOException {
        return send(host, port, type, null);
    }

    public synchronized ResponseEnvelope send(String host, int port, String type, String sessionToken)
            throws IOException {
        return send(host, port, type, sessionToken, JsonNodeFactory.instance.objectNode());
    }

    public synchronized ResponseEnvelope send(
            String host,
            int port,
            String type,
            String sessionToken,
            JsonNode payload
    ) throws IOException {
        ensureConnected(host, port);
        RequestEnvelope request = new RequestEnvelope(
                ProtocolMessages.VERSION,
                UUID.randomUUID().toString(),
                type,
                sessionToken,
                payload
        );

        try {
            frameCodec.writeFrame(socket.getOutputStream(), messageCodec.encode(request));
            byte[] responseFrame = frameCodec.readFrame(socket.getInputStream());
            if (responseFrame == null) {
                throw new IOException("Server closed the connection before responding");
            }
            ResponseEnvelope response = messageCodec.decodeResponse(responseFrame);
            if (!request.requestId().equals(response.requestId())) {
                throw new IOException("Response requestId does not match the request");
            }
            return response;
        } catch (IOException exception) {
            close();
            throw exception;
        }
    }

    private void ensureConnected(String host, int port) throws IOException {
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("host must not be blank");
        }
        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("port must be between 1 and 65535");
        }
        if (socket != null && socket.isConnected() && !socket.isClosed()
                && host.equals(connectedHost) && port == connectedPort) {
            return;
        }
        close();
        Socket newSocket = new Socket();
        try {
            newSocket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
            newSocket.setSoTimeout(READ_TIMEOUT_MILLIS);
            socket = newSocket;
            connectedHost = host;
            connectedPort = port;
        } catch (IOException exception) {
            try {
                newSocket.close();
            } catch (IOException closeException) {
                exception.addSuppressed(closeException);
            }
            throw exception;
        }
    }

    @Override
    public synchronized void close() throws IOException {
        if (socket != null) {
            socket.close();
            socket = null;
        }
        connectedHost = null;
        connectedPort = 0;
    }
}
