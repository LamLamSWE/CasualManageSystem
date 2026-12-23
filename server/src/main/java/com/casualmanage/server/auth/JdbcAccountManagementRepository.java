package com.casualmanage.server.auth;

import com.casualmanage.server.audit.JdbcAuditWriter;
import com.casualmanage.server.database.MariaDbConnectionFactory;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class JdbcAccountManagementRepository implements AccountManagementRepository {
    private static final String ACCOUNT_SELECT = """
            SELECT a.account_id, a.login_name, a.display_name, a.status, a.employee_id, r.role_code
            FROM user_account a
            LEFT JOIN user_role ur ON ur.account_id = a.account_id
            LEFT JOIN app_role r ON r.role_id = ur.role_id
            """;

    private final MariaDbConnectionFactory connectionFactory;

    public JdbcAccountManagementRepository(MariaDbConnectionFactory connectionFactory) {
        if (connectionFactory == null) {
            throw new IllegalArgumentException("connectionFactory must not be null");
        }
        this.connectionFactory = connectionFactory;
    }

    @Override
    public List<ManagedAccountRecord> listAccounts() throws SQLException {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(ACCOUNT_SELECT + " ORDER BY a.login_name")) {
            statement.setQueryTimeout(30);
            try (ResultSet result = statement.executeQuery()) {
                Map<Long, AccountBuilder> accounts = new LinkedHashMap<>();
                while (result.next()) {
                    long accountId = result.getLong("account_id");
                    AccountBuilder account = accounts.get(accountId);
                    if (account == null) {
                        account = new AccountBuilder(result);
                        accounts.put(accountId, account);
                    }
                    String roleCode = result.getString("role_code");
                    if (roleCode != null) {
                        account.roles.add(Role.valueOf(roleCode));
                    }
                }
                List<ManagedAccountRecord> records = new ArrayList<>(accounts.size());
                for (AccountBuilder account : accounts.values()) {
                    records.add(account.build());
                }
                return List.copyOf(records);
            }
        }
    }

    @Override
    public ManagedAccountRecord createAccount(
            String loginName,
            String passwordHash,
            String displayName,
            Set<Role> roles,
            long actorAccountId
    ) throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                lockAdminRole(connection);
                long accountId = insertAccount(connection, loginName, passwordHash, displayName);
                replaceRoles(connection, accountId, roles);
                ManagedAccountRecord created = findAccount(connection, accountId);
                JdbcAuditWriter.record(
                        connection,
                        actorAccountId,
                        "USER",
                        "CREATED",
                        "ACCOUNT",
                        accountId,
                        accountDetails(created)
                );
                connection.commit();
                return created;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    @Override
    public ManagedAccountRecord updateAccountStatus(long accountId, AccountStatus status, long actorAccountId)
            throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                long adminRoleId = lockAdminRole(connection);
                AccountStatus currentStatus = requireAccount(connection, accountId);
                ManagedAccountRecord before = findAccount(connection, accountId);
                if (currentStatus == AccountStatus.ACTIVE
                        && status == AccountStatus.DISABLED
                        && accountHasRole(connection, accountId, adminRoleId)
                        && countActiveAdmins(connection, adminRoleId) <= 1) {
                    throw new SQLException("The last active ADMIN account cannot be disabled", "45000");
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE user_account SET status = ? WHERE account_id = ?")) {
                    statement.setString(1, status.name());
                    statement.setLong(2, accountId);
                    statement.executeUpdate();
                }
                ManagedAccountRecord updated = findAccount(connection, accountId);
                JdbcAuditWriter.record(
                        connection,
                        actorAccountId,
                        "USER",
                        "STATUS_CHANGED",
                        "ACCOUNT",
                        accountId,
                        statusDetails(before, updated)
                );
                connection.commit();
                return updated;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    @Override
    public ManagedAccountRecord updateAccountRoles(long accountId, Set<Role> roles, long actorAccountId)
            throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                long adminRoleId = lockAdminRole(connection);
                AccountStatus status = requireAccount(connection, accountId);
                ManagedAccountRecord before = findAccount(connection, accountId);
                boolean currentlyAdmin = accountHasRole(connection, accountId, adminRoleId);
                if (status == AccountStatus.ACTIVE
                        && currentlyAdmin
                        && !roles.contains(Role.ADMIN)
                        && countActiveAdmins(connection, adminRoleId) <= 1) {
                    throw new SQLException("The last active ADMIN account cannot lose its ADMIN role", "45000");
                }
                replaceRoles(connection, accountId, roles);
                ManagedAccountRecord updated = findAccount(connection, accountId);
                JdbcAuditWriter.record(
                        connection,
                        actorAccountId,
                        "USER",
                        "ROLES_CHANGED",
                        "ACCOUNT",
                        accountId,
                        roleDetails(before, updated)
                );
                connection.commit();
                return updated;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    private static long insertAccount(
            Connection connection,
            String loginName,
            String passwordHash,
            String displayName
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                """
                INSERT INTO user_account (login_name, password_hash, display_name, status)
                VALUES (?, ?, ?, 'ACTIVE')
                """,
                Statement.RETURN_GENERATED_KEYS
        )) {
            statement.setQueryTimeout(30);
            statement.setString(1, loginName);
            statement.setString(2, passwordHash);
            statement.setString(3, displayName);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Account insert returned no generated key");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void replaceRoles(Connection connection, long accountId, Set<Role> roles) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM user_role WHERE account_id = ?")) {
            delete.setLong(1, accountId);
            delete.executeUpdate();
        }
        try (PreparedStatement insert = connection.prepareStatement(
                """
                INSERT INTO user_role (account_id, role_id)
                SELECT ?, role_id FROM app_role WHERE role_code = ?
                """
        )) {
            for (Role role : roles.stream().sorted().toList()) {
                insert.setLong(1, accountId);
                insert.setString(2, role.name());
                if (insert.executeUpdate() != 1) {
                    throw new SQLException("Requested application role does not exist", "02000");
                }
            }
        }
    }

    private static long lockAdminRole(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT role_id FROM app_role WHERE role_code = 'ADMIN' FOR UPDATE")) {
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("ADMIN role does not exist", "02000");
                }
                return result.getLong(1);
            }
        }
    }

    private static AccountStatus requireAccount(Connection connection, long accountId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT status FROM user_account WHERE account_id = ? FOR UPDATE")) {
            statement.setLong(1, accountId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Account does not exist", "02000");
                }
                return AccountStatus.valueOf(result.getString("status"));
            }
        }
    }

    private static boolean accountHasRole(Connection connection, long accountId, long roleId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM user_role WHERE account_id = ? AND role_id = ?")) {
            statement.setLong(1, accountId);
            statement.setLong(2, roleId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static int countActiveAdmins(Connection connection, long adminRoleId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                """
                SELECT COUNT(*)
                FROM user_account a
                JOIN user_role ur ON ur.account_id = a.account_id
                WHERE a.status = 'ACTIVE' AND ur.role_id = ?
                """)) {
            statement.setLong(1, adminRoleId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private static ManagedAccountRecord findAccount(Connection connection, long accountId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                ACCOUNT_SELECT + " WHERE a.account_id = ? ORDER BY a.account_id")) {
            statement.setLong(1, accountId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Account does not exist", "02000");
                }
                AccountBuilder account = new AccountBuilder(result);
                do {
                    String roleCode = result.getString("role_code");
                    if (roleCode != null) {
                        account.roles.add(Role.valueOf(roleCode));
                    }
                } while (result.next());
                return account.build();
            }
        }
    }

    private static ObjectNode accountDetails(ManagedAccountRecord account) {
        ObjectNode details = JsonNodeFactory.instance.objectNode()
                .put("loginName", account.loginName())
                .put("displayName", account.displayName())
                .put("status", account.status().name());
        details.set("roles", rolesJson(account.roles()));
        return details;
    }

    private static ObjectNode statusDetails(ManagedAccountRecord before, ManagedAccountRecord after) {
        return JsonNodeFactory.instance.objectNode()
                .put("loginName", after.loginName())
                .put("beforeStatus", before.status().name())
                .put("afterStatus", after.status().name());
    }

    private static ObjectNode roleDetails(ManagedAccountRecord before, ManagedAccountRecord after) {
        ObjectNode details = JsonNodeFactory.instance.objectNode().put("loginName", after.loginName());
        details.set("beforeRoles", rolesJson(before.roles()));
        details.set("afterRoles", rolesJson(after.roles()));
        return details;
    }

    private static ArrayNode rolesJson(Set<Role> roles) {
        ArrayNode values = JsonNodeFactory.instance.arrayNode();
        roles.stream().map(Enum::name).sorted().forEach(values::add);
        return values;
    }

    private static void rollback(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }

    private static final class AccountBuilder {
        private final long accountId;
        private final String loginName;
        private final String displayName;
        private final AccountStatus status;
        private final Long employeeId;
        private final Set<Role> roles = EnumSet.noneOf(Role.class);

        private AccountBuilder(ResultSet result) throws SQLException {
            accountId = result.getLong("account_id");
            loginName = result.getString("login_name");
            displayName = result.getString("display_name");
            status = AccountStatus.valueOf(result.getString("status"));
            long linkedEmployeeId = result.getLong("employee_id");
            employeeId = result.wasNull() ? null : linkedEmployeeId;
        }

        private ManagedAccountRecord build() {
            return new ManagedAccountRecord(accountId, loginName, displayName, status, roles, employeeId);
        }
    }

}
