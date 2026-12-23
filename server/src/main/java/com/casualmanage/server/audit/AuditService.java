package com.casualmanage.server.audit;

import java.sql.SQLException;
import java.util.List;

public final class AuditService {
    private static final int MAX_PAGE_SIZE = 100;
    private final AuditRepository repository;

    public AuditService(AuditRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository must not be null");
        }
        this.repository = repository;
    }

    public List<AuditEventRecord> listAll(int offset, int limit) throws SQLException {
        validatePage(offset, limit);
        return repository.listAll(offset, limit);
    }

    public List<AuditEventRecord> listHrEvents(long actorAccountId, int offset, int limit) throws SQLException {
        if (actorAccountId < 1) {
            throw new IllegalArgumentException("actorAccountId must be positive");
        }
        validatePage(offset, limit);
        return repository.listHrEvents(actorAccountId, offset, limit);
    }

    private static void validatePage(int offset, int limit) {
        if (offset < 0 || offset > 1_000_000) {
            throw new IllegalArgumentException("offset is out of range");
        }
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
