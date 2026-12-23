package com.casualmanage.server.auth;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;

public interface AccountManagementRepository {
    List<ManagedAccountRecord> listAccounts() throws SQLException;

    ManagedAccountRecord createAccount(
            String loginName,
            String passwordHash,
            String displayName,
            Set<Role> roles,
            long actorAccountId
    ) throws SQLException;

    ManagedAccountRecord updateAccountStatus(long accountId, AccountStatus status, long actorAccountId)
            throws SQLException;

    ManagedAccountRecord updateAccountRoles(long accountId, Set<Role> roles, long actorAccountId)
            throws SQLException;
}
