package com.casualmanage.server.audit;

import com.casualmanage.server.database.MariaDbConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public final class JdbcAuditRepository implements AuditRepository {
    private static final String SELECT_EVENTS = """
            SELECT e.audit_id, e.actor_account_id, e.source_type, a.login_name AS actor_login_name,
                   e.action_code, e.entity_type, e.entity_id, e.occurred_at, e.details_json
            FROM audit_event e
            LEFT JOIN user_account a ON a.account_id = e.actor_account_id
            """;

    private final MariaDbConnectionFactory connectionFactory;

    public JdbcAuditRepository(MariaDbConnectionFactory connectionFactory) {
        if (connectionFactory == null) {
            throw new IllegalArgumentException("connectionFactory must not be null");
        }
        this.connectionFactory = connectionFactory;
    }

    @Override
    public List<AuditEventRecord> listAll(int offset, int limit) throws SQLException {
        return query(
                SELECT_EVENTS + " ORDER BY e.occurred_at DESC, e.audit_id DESC LIMIT ? OFFSET ?",
                null,
                offset,
                limit
        );
    }

    @Override
    public List<AuditEventRecord> listHrEvents(long actorAccountId, int offset, int limit) throws SQLException {
        return query(
                SELECT_EVENTS + """
                        WHERE e.source_type = 'USER'
                          AND e.actor_account_id = ?
                          AND e.entity_type IN ('EMPLOYEE', 'DEPARTMENT', 'POSITION')
                        ORDER BY e.occurred_at DESC, e.audit_id DESC
                        LIMIT ? OFFSET ?
                        """,
                actorAccountId,
                offset,
                limit
        );
    }

    private List<AuditEventRecord> query(String sql, Long actorAccountId, int offset, int limit)
            throws SQLException {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(30);
            int parameterIndex = 1;
            if (actorAccountId != null) {
                statement.setLong(parameterIndex++, actorAccountId);
            }
            statement.setInt(parameterIndex++, limit);
            statement.setInt(parameterIndex, offset);
            try (ResultSet result = statement.executeQuery()) {
                List<AuditEventRecord> events = new ArrayList<>();
                while (result.next()) {
                    long actorId = result.getLong("actor_account_id");
                    Long nullableActorId = result.wasNull() ? null : actorId;
                    Timestamp occurredAt = result.getTimestamp("occurred_at");
                    events.add(new AuditEventRecord(
                            result.getLong("audit_id"),
                            nullableActorId,
                            result.getString("source_type"),
                            result.getString("actor_login_name"),
                            result.getString("action_code"),
                            result.getString("entity_type"),
                            result.getLong("entity_id"),
                            occurredAt.toInstant(),
                            result.getString("details_json")
                    ));
                }
                return List.copyOf(events);
            }
        }
    }
}
