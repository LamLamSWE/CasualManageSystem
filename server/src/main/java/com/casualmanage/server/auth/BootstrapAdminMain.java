package com.casualmanage.server.auth;

import com.casualmanage.server.audit.JdbcAuditWriter;
import com.casualmanage.server.database.MariaDbConnectionFactory;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class BootstrapAdminMain {
    private BootstrapAdminMain() {
    }

    public static void main(String[] args) throws SQLException {
        if (!MariaDbConnectionFactory.isConfigured()) {
            throw new IllegalStateException("Set DB_URL, DB_USERNAME, and DB_PASSWORD first");
        }

        String loginName = requiredEnvironment("BOOTSTRAP_ADMIN_USERNAME")
                .trim().toLowerCase(java.util.Locale.ROOT);
        String displayName = requiredEnvironment("BOOTSTRAP_ADMIN_NAME").trim();
        char[] password = requiredEnvironment("BOOTSTRAP_ADMIN_PASSWORD").toCharArray();
        if (password.length == 0) {
            throw new IllegalArgumentException("Bootstrap password must not be empty");
        }

        String passwordHash;
        try {
            passwordHash = new PasswordHasher().hash(password);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }

        try (Connection connection = MariaDbConnectionFactory.fromEnvironment().openConnection()) {
            connection.setAutoCommit(false);
            try {
                if (hasAdminAccount(connection)) {
                    throw new IllegalStateException("An ADMIN account already exists; bootstrap is one-time only");
                }

                long accountId = insertAccount(connection, loginName, passwordHash, displayName);
                assignAdminRole(connection, accountId);
                var details = JsonNodeFactory.instance.objectNode()
                        .put("loginName", loginName)
                        .put("displayName", displayName);
                details.putArray("roles").add(Role.ADMIN.name());
                JdbcAuditWriter.record(
                        connection,
                        null,
                        "SYSTEM",
                        "CREATED",
                        "ACCOUNT",
                        accountId,
                        details
                );
                connection.commit();
                System.out.println("Initial administrator account created.");
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static boolean hasAdminAccount(Connection connection) throws SQLException {
        String sql = """
                SELECT 1
                FROM user_account a
                JOIN user_role ur ON ur.account_id = a.account_id
                JOIN app_role r ON r.role_id = ur.role_id
                WHERE r.role_code = 'ADMIN'
                LIMIT 1
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            return result.next();
        }
    }

    private static long insertAccount(
            Connection connection,
            String loginName,
            String passwordHash,
            String displayName
    ) throws SQLException {
        String sql = """
                INSERT INTO user_account (login_name, password_hash, display_name, status)
                VALUES (?, ?, ?, 'ACTIVE')
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, loginName);
            statement.setString(2, passwordHash);
            statement.setString(3, displayName);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Database did not return the generated account ID");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void assignAdminRole(Connection connection, long accountId) throws SQLException {
        String sql = """
                INSERT INTO user_role (account_id, role_id)
                SELECT ?, role_id FROM app_role WHERE role_code = 'ADMIN'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, accountId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("ADMIN role is missing; apply the identity schema migration first");
            }
        }
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set");
        }
        return value;
    }
}
