package com.casualmanage.server;

import com.casualmanage.shared.protocol.JsonMessageCodec;
import com.casualmanage.shared.protocol.LengthPrefixedJsonCodec;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.casualmanage.shared.protocol.UnsupportedProtocolVersionException;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class TcpServer implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(TcpServer.class.getName());
    private static final int SOCKET_READ_TIMEOUT_MILLIS = 30_000;

    private final String bindHost;
    private final int port;
    private final int maxClients;
    private final int queuedConnections;
    private final RequestDispatcher dispatcher;
    private final LengthPrefixedJsonCodec frameCodec;
    private final JsonMessageCodec messageCodec;
    private final ThreadPoolExecutor clients;
    private final ThreadPoolExecutor requestHandlers;
    private final long requestTimeoutMillis;
    private final Set<Socket> activeSockets = ConcurrentHashMap.newKeySet();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public TcpServer(String bindHost, int port, int maxClients, int queuedConnections,
                     RequestDispatcher dispatcher) {
        this(bindHost, port, maxClients, queuedConnections, dispatcher, Duration.ofSeconds(30));
    }

    public TcpServer(String bindHost, int port, int maxClients, int queuedConnections,
                     RequestDispatcher dispatcher, Duration requestTimeout) {
        if (bindHost == null || bindHost.isBlank()) {
            throw new IllegalArgumentException("bindHost must not be blank");
        }
        if (port < 0 || port > 65_535) {
            throw new IllegalArgumentException("port must be between 0 and 65535");
        }
        if (maxClients < 1 || queuedConnections < 1) {
            throw new IllegalArgumentException("client and queue limits must be positive");
        }
        if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()
                || requestTimeout.toMillis() < 1) {
            throw new IllegalArgumentException("requestTimeout must be at least one millisecond");
        }
        this.bindHost = bindHost;
        this.port = port;
        this.maxClients = maxClients;
        this.queuedConnections = queuedConnections;
        this.requestTimeoutMillis = requestTimeout.toMillis();
        if (dispatcher == null) {
            throw new IllegalArgumentException("dispatcher must not be null");
        }
        this.dispatcher = dispatcher;
        this.frameCodec = new LengthPrefixedJsonCodec();
        this.messageCodec = new JsonMessageCodec();
        this.clients = new ThreadPoolExecutor(
                maxClients,
                maxClients,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queuedConnections),
                namedThreadFactory("tcp-client-handler")
        );
        this.requestHandlers = new ThreadPoolExecutor(
                maxClients,
                maxClients,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queuedConnections),
                namedThreadFactory("tcp-request-handler")
        );
    }

    public synchronized void start() throws IOException {
        if (running) {
            throw new IllegalStateException("Server already started");
        }
        serverSocket = new ServerSocket(port, 50, InetAddress.getByName(bindHost));
        running = true;
        acceptThread = new Thread(this::acceptClients, "tcp-accept-loop");
        acceptThread.setDaemon(false);
        acceptThread.start();
    }

    public int getPort() {
        if (serverSocket == null) {
            throw new IllegalStateException("Server has not started");
        }
        return serverSocket.getLocalPort();
    }

    private void acceptClients() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setSoTimeout(SOCKET_READ_TIMEOUT_MILLIS);
                activeSockets.add(socket);
                try {
                    clients.execute(() -> handleClient(socket));
                } catch (RejectedExecutionException rejected) {
                    activeSockets.remove(socket);
                    closeSocket(socket);
                    LOGGER.warning("Rejected incoming connection because the server is at capacity.");
                }
            } catch (SocketException exception) {
                if (running) {
                    LOGGER.log(Level.SEVERE, "TCP accept failed.", exception);
                }
                return;
            } catch (IOException exception) {
                if (running) {
                    LOGGER.log(Level.SEVERE, "TCP accept failed.", exception);
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        try (socket) {
            while (running && !socket.isClosed()) {
                byte[] frame = frameCodec.readFrame(socket.getInputStream());
                if (frame == null) {
                    return;
                }

                RequestEnvelope request;
                try {
                    request = messageCodec.decodeRequest(frame);
                } catch (UnsupportedProtocolVersionException exception) {
                    if (exception.requestId() != null) {
                        ResponseEnvelope response = ResponseEnvelope.error(
                                exception.requestId(),
                                "UNSUPPORTED_PROTOCOL_VERSION",
                                "Client and Server protocol versions are incompatible.",
                                false
                        );
                        frameCodec.writeFrame(socket.getOutputStream(), messageCodec.encode(response));
                    }
                    return;
                }
                ResponseEnvelope response = dispatchWithDeadline(request);
                if (response == null) {
                    return;
                }

                if (response == null || !request.requestId().equals(response.requestId())) {
                    LOGGER.severe("Dispatcher returned an invalid response.");
                    response = ResponseEnvelope.error(
                            request.requestId(),
                            "INTERNAL_ERROR",
                            "The server could not process the request.",
                            true
                    );
                }
                frameCodec.writeFrame(socket.getOutputStream(), messageCodec.encode(response));
            }
        } catch (IOException exception) {
            if (running && !(exception instanceof SocketException)) {
                LOGGER.fine("Client connection ended with an I/O error ("
                        + exception.getClass().getSimpleName() + ").");
            }
        } finally {
            activeSockets.remove(socket);
        }
    }

    private ResponseEnvelope dispatchWithDeadline(RequestEnvelope request) {
        Future<ResponseEnvelope> task;
        try {
            task = requestHandlers.submit(() -> dispatcher.dispatch(request));
        } catch (RejectedExecutionException exception) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "SERVER_BUSY",
                    "The server is temporarily at capacity.",
                    true,
                    1
            );
        }

        try {
            return task.get(requestTimeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            task.cancel(true);
            LOGGER.warning("Request exceeded the Server processing deadline; closing its connection.");
            return null;
        } catch (InterruptedException exception) {
            task.cancel(true);
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            String errorType = cause == null ? exception.getClass().getSimpleName()
                    : cause.getClass().getSimpleName();
            LOGGER.log(Level.SEVERE, "Request dispatch failed for type " + request.type()
                    + " (" + errorType + ").");
            return ResponseEnvelope.error(
                    request.requestId(),
                    "INTERNAL_ERROR",
                    "The server could not process the request.",
                    true
            );
        }
    }

    @Override
    public synchronized void close() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException exception) {
                LOGGER.log(Level.WARNING, "Could not close server socket.", exception);
            }
        }
        for (Socket socket : activeSockets) {
            closeSocket(socket);
        }
        activeSockets.clear();
        clients.shutdownNow();
        requestHandlers.shutdownNow();
        if (acceptThread != null) {
            acceptThread.interrupt();
        }
    }

    private static void closeSocket(Socket socket) {
        try {
            socket.close();
        } catch (IOException exception) {
            LOGGER.log(Level.FINE, "Could not close rejected client socket.", exception);
        }
    }

    private static ThreadFactory namedThreadFactory(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(false);
            return thread;
        };
    }
}
