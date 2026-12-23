package com.casualmanage.server.auth;

import java.sql.SQLException;
import java.util.Optional;

public interface AccountRepository {
    Optional<AccountRecord> findByLoginName(String normalizedLoginName) throws SQLException;
}
