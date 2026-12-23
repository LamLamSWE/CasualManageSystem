package com.casualmanage.server.audit;

import java.sql.SQLException;
import java.util.List;

public interface AuditRepository {
    List<AuditEventRecord> listAll(int offset, int limit) throws SQLException;

    List<AuditEventRecord> listHrEvents(long actorAccountId, int offset, int limit) throws SQLException;
}
