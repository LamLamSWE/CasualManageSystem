package com.casualmanage.server.database;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

public final class DatabaseConnectivityCheckMain {
    private static final List<String> REQUIRED_QUERIES = List.of(
            "SELECT role_id, role_code, name FROM app_role LIMIT 0",
            "SELECT account_id, employee_id, login_name, password_hash, display_name, status FROM user_account LIMIT 0",
            "SELECT account_id, role_id, assigned_at FROM user_role LIMIT 0",
            "SELECT department_id, name, status FROM department LIMIT 0",
            "SELECT position_id, name, status FROM job_position LIMIT 0",
            "SELECT employee_id, employee_code, full_name, department_id, position_id, status FROM employee LIMIT 0",
            "SELECT audit_id, actor_account_id, source_type, action_code, entity_type, entity_id, occurred_at, details_json FROM audit_event LIMIT 0"
    );

    private DatabaseConnectivityCheckMain() {
    }

    public static void main(String[] args) throws SQLException {
        MariaDbConnectionFactory connectionFactory = MariaDbConnectionFactory.fromEnvironment();
        try (Connection connection = connectionFactory.openConnection();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(30);
            try (ResultSet result = statement.executeQuery("SELECT 1")) {
                if (!result.next() || result.getInt(1) != 1) {
                    throw new SQLException("Database connectivity probe returned an unexpected result");
                }
            }
            for (String query : REQUIRED_QUERIES) {
                try (ResultSet ignored = statement.executeQuery(query)) {
                    if (ignored.next()) {
                        throw new SQLException("Schema validation query unexpectedly returned data");
                    }
                }
            }
            verifyPrimaryKey(connection, "department", Set.of("department_id"));
            verifyPrimaryKey(connection, "job_position", Set.of("position_id"));
            verifyPrimaryKey(connection, "employee", Set.of("employee_id"));
            verifyPrimaryKey(connection, "app_role", Set.of("role_id"));
            verifyPrimaryKey(connection, "user_account", Set.of("account_id"));
            verifyPrimaryKey(connection, "user_role", Set.of("account_id", "role_id"));
            verifyPrimaryKey(connection, "audit_event", Set.of("audit_id"));
            verifyUniqueColumn(connection, "department", "name");
            verifyUniqueColumn(connection, "job_position", "name");
            verifyUniqueColumn(connection, "employee", "employee_code");
            verifyUniqueColumn(connection, "user_account", "login_name");
            verifyUniqueColumn(connection, "user_account", "employee_id");
            verifyForeignKey(connection, "employee", "department_id", "department", "department_id");
            verifyForeignKey(connection, "employee", "position_id", "job_position", "position_id");
            verifyForeignKey(connection, "user_account", "employee_id", "employee", "employee_id");
            verifyForeignKey(connection, "user_role", "account_id", "user_account", "account_id");
            verifyForeignKey(connection, "user_role", "role_id", "app_role", "role_id");
            verifyForeignKey(connection, "audit_event", "actor_account_id", "user_account", "account_id");
            verifyIndexColumn(connection, "audit_event", "idx_audit_event_entity_time", "entity_type");
            verifyIndexColumn(connection, "audit_event", "idx_audit_event_actor_time", "actor_account_id");
            verifyIndexColumn(connection, "audit_event", "idx_audit_event_time", "occurred_at");
            try (ResultSet result = statement.executeQuery("SELECT role_code FROM app_role")) {
                Set<String> expectedRoles = Set.of("ADMIN", "HR", "HOD", "SECURITY", "CASUAL", "ACCOUNTING");
                java.util.HashSet<String> actualRoles = new java.util.HashSet<>();
                while (result.next()) {
                    actualRoles.add(result.getString(1));
                }
                if (!actualRoles.equals(expectedRoles)) {
                    throw new SQLException("The predefined role set does not match the application roles");
                }
            }
            System.out.println("MariaDB connection and identity/HR/audit schema checks succeeded.");
        }
    }

    private static void verifyPrimaryKey(Connection connection, String table, Set<String> expectedColumns)
            throws SQLException {
        Set<String> actualColumns = new java.util.HashSet<>();
        try (ResultSet keys = connection.getMetaData().getPrimaryKeys(connection.getCatalog(), null, table)) {
            while (keys.next()) {
                actualColumns.add(keys.getString("COLUMN_NAME"));
            }
        }
        if (!actualColumns.equals(expectedColumns)) {
            throw new SQLException("Unexpected primary key definition for table " + table);
        }
    }

    private static void verifyUniqueColumn(Connection connection, String table, String column)
            throws SQLException {
        try (ResultSet indexes = connection.getMetaData().getIndexInfo(
                connection.getCatalog(),
                null,
                table,
                true,
                false
        )) {
            while (indexes.next()) {
                if (column.equalsIgnoreCase(indexes.getString("COLUMN_NAME"))
                        && !indexes.getBoolean("NON_UNIQUE")) {
                    return;
                }
            }
        }
        throw new SQLException("Missing unique constraint for " + table + "." + column);
    }

    private static void verifyForeignKey(
            Connection connection,
            String table,
            String column,
            String referencedTable,
            String referencedColumn
    ) throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        try (ResultSet keys = metadata.getImportedKeys(connection.getCatalog(), null, table)) {
            while (keys.next()) {
                if (column.equalsIgnoreCase(keys.getString("FKCOLUMN_NAME"))
                        && referencedTable.equalsIgnoreCase(keys.getString("PKTABLE_NAME"))
                        && referencedColumn.equalsIgnoreCase(keys.getString("PKCOLUMN_NAME"))) {
                    return;
                }
            }
        }
        throw new SQLException("Missing foreign key from " + table + "." + column);
    }

    private static void verifyIndexColumn(Connection connection, String table, String indexName, String column)
            throws SQLException {
        try (ResultSet indexes = connection.getMetaData().getIndexInfo(
                connection.getCatalog(),
                null,
                table,
                false,
                false
        )) {
            while (indexes.next()) {
                if (indexName.equalsIgnoreCase(indexes.getString("INDEX_NAME"))
                        && column.equalsIgnoreCase(indexes.getString("COLUMN_NAME"))) {
                    return;
                }
            }
        }
        throw new SQLException("Missing index " + indexName + " on " + table + "." + column);
    }
}
