package com.casualmanage.server.auth;

import com.casualmanage.server.database.MariaDbConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class JdbcAccountRepository implements AccountRepository {
    private static final String FIND_ACCOUNT = """
            SELECT a.account_id, a.login_name, a.password_hash, a.display_name, a.status,
                   r.role_code
            FROM user_account a
            LEFT JOIN user_role ur ON ur.account_id = a.account_id
            LEFT JOIN app_role r ON r.role_id = ur.role_id
            WHERE a.login_name = ?
            """;

    private final MariaDbConnectionFactory connectionFactory;

    public JdbcAccountRepository(MariaDbConnectionFactory connectionFactory) {
        if (connectionFactory == null) {
            throw new IllegalArgumentException("connectionFactory must not be null");
        }
        this.connectionFactory = connectionFactory;
    }

    @Override
    public Optional<AccountRecord> findByLoginName(String normalizedLoginName) throws SQLException {
        String loginName = normalizeLoginName(normalizedLoginName);
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_ACCOUNT)) {
            statement.setQueryTimeout(30);
            statement.setString(1, loginName);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }

                long accountId = result.getLong("account_id");
                String storedLoginName = result.getString("login_name");
                String passwordHash = result.getString("password_hash");
                String displayName = result.getString("display_name");
                AccountStatus status = AccountStatus.valueOf(result.getString("status"));
                Set<Role> roles = EnumSet.noneOf(Role.class);
                do {
                    String roleCode = result.getString("role_code");
                    if (roleCode != null) {
                        roles.add(Role.valueOf(roleCode));
                    }
                } while (result.next());

                return Optional.of(new AccountRecord(
                        accountId,
                        storedLoginName,
                        passwordHash,
                        displayName,
                        status,
                        roles
                ));
            }
        }
    }

    public static String normalizeLoginName(String loginName) {
        if (loginName == null || loginName.isBlank()) {
            throw new IllegalArgumentException("loginName must not be blank");
        }
        return loginName.trim().toLowerCase(Locale.ROOT);
    }
}
