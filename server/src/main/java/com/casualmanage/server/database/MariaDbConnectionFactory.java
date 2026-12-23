package com.casualmanage.server.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.Locale;

public final class MariaDbConnectionFactory {
    private final String jdbcUrl;
    private final String username;
    private final String password;

    public MariaDbConnectionFactory(String jdbcUrl, String username, String password) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:mariadb://")) {
            throw new IllegalArgumentException("A MariaDB JDBC URL is required");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Database username is required");
        }
        String configuredPassword = password == null ? "" : password;
        if (configuredPassword.isBlank() && !isLoopbackJdbcUrl(jdbcUrl)) {
            throw new IllegalArgumentException("A password is required for non-loopback MariaDB connections");
        }
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = configuredPassword;
    }

    public static MariaDbConnectionFactory fromEnvironment() {
        return new MariaDbConnectionFactory(
                requiredEnvironment("DB_URL"),
                requiredEnvironment("DB_USERNAME"),
                optionalEnvironment("DB_PASSWORD")
        );
    }

    public static boolean isConfigured() {
        return hasValue("DB_URL") && hasValue("DB_USERNAME");
    }

    public static boolean isPartiallyConfigured() {
        boolean hasUrl = hasValue("DB_URL");
        boolean hasUsername = hasValue("DB_USERNAME");
        return hasUrl != hasUsername;
    }

    public Connection openConnection() throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", username);
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "5000");
        properties.setProperty("socketTimeout", "30000");
        return DriverManager.getConnection(jdbcUrl, properties);
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set in the Server environment");
        }
        return value;
    }

    private static String optionalEnvironment(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value;
    }

    private static boolean isLoopbackJdbcUrl(String jdbcUrl) {
        String normalizedUrl = jdbcUrl.toLowerCase(Locale.ROOT);
        return normalizedUrl.startsWith("jdbc:mariadb://localhost:")
                || normalizedUrl.startsWith("jdbc:mariadb://127.0.0.1:")
                || normalizedUrl.startsWith("jdbc:mariadb://[::1]:");
    }

    private static boolean hasValue(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }
}
