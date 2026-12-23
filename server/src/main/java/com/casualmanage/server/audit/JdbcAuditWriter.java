package com.casualmanage.server.audit;

import com.fasterxml.jackson.databind.JsonNode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

public final class JdbcAuditWriter {
    private JdbcAuditWriter() {
    }

    public static void record(
            Connection connection,
            Long actorAccountId,
            String sourceType,
            String actionCode,
            String entityType,
            long entityId,
            JsonNode details
    ) throws SQLException {
        if (connection == null || sourceType == null || actionCode == null || entityType == null
                || entityId < 1 || details == null || !details.isObject()) {
            throw new IllegalArgumentException("Audit event fields are invalid");
        }
        if ("USER".equals(sourceType) != (actorAccountId != null)) {
            throw new IllegalArgumentException("USER events require an actor; SYSTEM events must not have one");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                """
                INSERT INTO audit_event
                    (actor_account_id, source_type, action_code, entity_type, entity_id, details_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            if (actorAccountId == null) {
                statement.setNull(1, Types.BIGINT);
            } else {
                statement.setLong(1, actorAccountId);
            }
            statement.setString(2, sourceType);
            statement.setString(3, actionCode);
            statement.setString(4, entityType);
            statement.setLong(5, entityId);
            statement.setString(6, details.toString());
            statement.setQueryTimeout(30);
            statement.executeUpdate();
        }
    }
}
