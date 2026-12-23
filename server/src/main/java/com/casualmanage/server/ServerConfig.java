package com.casualmanage.server;

import java.net.InetAddress;
import java.net.UnknownHostException;

public record ServerConfig(
        String host,
        int port,
        int maxClients,
        int queuedConnections,
        int sessionIdleMinutes
) {
    public ServerConfig {
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("host must not be blank");
        }
        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("port must be between 1 and 65535");
        }
        if (maxClients < 1 || queuedConnections < 1 || sessionIdleMinutes < 1) {
            throw new IllegalArgumentException("server limits and session timeout must be positive");
        }
        try {
            if (!InetAddress.getByName(host).isLoopbackAddress()) {
                throw new IllegalArgumentException(
                        "Plain TCP server must bind to loopback until TLS is implemented"
                );
            }
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("host cannot be resolved", exception);
        }
    }

    public static ServerConfig fromEnvironment() {
        return new ServerConfig(
                value("SERVER_HOST", "127.0.0.1"),
                integerValue("SERVER_PORT", 5050),
                integerValue("SERVER_MAX_CLIENTS", 32),
                integerValue("SERVER_QUEUE_CAPACITY", 64),
                integerValue("SERVER_SESSION_IDLE_MINUTES", 30)
        );
    }

    private static String value(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static int integerValue(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " must be an integer", exception);
        }
    }
}
