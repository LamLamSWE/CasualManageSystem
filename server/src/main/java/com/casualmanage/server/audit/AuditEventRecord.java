package com.casualmanage.server.audit;

import java.time.Instant;

public record AuditEventRecord(
        long auditId,
        Long actorAccountId,
        String sourceType,
        String actorLoginName,
        String actionCode,
        String entityType,
        long entityId,
        Instant occurredAt,
        String detailsJson
) {
}
