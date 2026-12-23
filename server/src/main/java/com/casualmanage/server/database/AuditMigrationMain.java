package com.casualmanage.server.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class AuditMigrationMain {
    private static final String MIGRATION_RESOURCE = "/db/migration/V003__audit_events.sql";

    private AuditMigrationMain() {
    }

    public static void main(String[] args) throws SQLException, IOException {
        MariaDbConnectionFactory connectionFactory = MariaDbConnectionFactory.fromEnvironment();
        try (Connection connection = connectionFactory.openConnection()) {
            if (tableExists(connection, "audit_event")) {
                System.out.println("V003 audit table already exists; no changes were made.");
                return;
            }

            String migrationSql;
            try (InputStream input = AuditMigrationMain.class.getResourceAsStream(MIGRATION_RESOURCE)) {
                if (input == null) {
                    throw new IOException("V003 audit migration resource is missing");
                }
                migrationSql = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
            if (migrationSql.endsWith(";")) {
                migrationSql = migrationSql.substring(0, migrationSql.length() - 1);
            }
            try (Statement statement = connection.createStatement()) {
                statement.setQueryTimeout(30);
                statement.execute(migrationSql);
            }
            if (!tableExists(connection, "audit_event")) {
                throw new SQLException("V003 did not create the audit_event table");
            }
            System.out.println("V003 audit_event table migration applied.");
        }
    }

    private static boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (var tables = connection.getMetaData().getTables(
                connection.getCatalog(),
                null,
                tableName,
                new String[]{"TABLE"}
        )) {
            return tables.next();
        }
    }
}
