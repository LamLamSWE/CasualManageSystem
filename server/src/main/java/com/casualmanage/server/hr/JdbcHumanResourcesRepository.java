package com.casualmanage.server.hr;

import com.casualmanage.server.audit.JdbcAuditWriter;
import com.casualmanage.server.database.MariaDbConnectionFactory;
import com.casualmanage.server.auth.Role;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class JdbcHumanResourcesRepository implements HumanResourcesRepository {
    private static final String EMPLOYEE_SELECT = """
            SELECT e.employee_id, e.employee_code, e.full_name, e.department_id,
                   d.name AS department_name, e.position_id,
                   p.name AS position_name, e.status
            FROM employee e
            JOIN department d ON d.department_id = e.department_id
            JOIN job_position p ON p.position_id = e.position_id
            """;

    private final MariaDbConnectionFactory connectionFactory;

    public JdbcHumanResourcesRepository(MariaDbConnectionFactory connectionFactory) {
        if (connectionFactory == null) {
            throw new IllegalArgumentException("connectionFactory must not be null");
        }
        this.connectionFactory = connectionFactory;
    }

    @Override
    public List<EmployeeRecord> searchEmployees(
            String query,
            EmployeeStatus status,
            Long departmentId,
            Long positionId,
            int offset,
            int limit
    ) throws SQLException {
        StringBuilder sql = new StringBuilder(EMPLOYEE_SELECT).append(" WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            sql.append(" AND (e.employee_code LIKE ? OR e.full_name LIKE ?)");
            String pattern = "%" + query.trim() + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        if (status != null) {
            sql.append(" AND e.status = ?");
            parameters.add(status.name());
        }
        if (departmentId != null) {
            sql.append(" AND e.department_id = ?");
            parameters.add(departmentId);
        }
        if (positionId != null) {
            sql.append(" AND e.position_id = ?");
            parameters.add(positionId);
        }
        sql.append(" ORDER BY e.employee_code LIMIT ? OFFSET ?");
        parameters.add(limit);
        parameters.add(offset);

        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            statement.setQueryTimeout(30);
            bind(statement, parameters);
            try (ResultSet result = statement.executeQuery()) {
                List<EmployeeRecord> employees = new ArrayList<>();
                while (result.next()) {
                    employees.add(readEmployee(result));
                }
                return List.copyOf(employees);
            }
        }
    }

    @Override
    public Optional<EmployeeRecord> findEmployee(long employeeId) throws SQLException {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     EMPLOYEE_SELECT + " WHERE e.employee_id = ?")) {
            statement.setQueryTimeout(30);
            statement.setLong(1, employeeId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(readEmployee(result)) : Optional.empty();
            }
        }
    }

    @Override
    public EmployeeRecord saveEmployee(EmployeeDraft draft, long actorAccountId) throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                if (draft.employeeId() == null) {
                    requireActiveReference(connection, "department", "department_id", draft.departmentId());
                    requireActiveReference(connection, "job_position", "position_id", draft.positionId());
                    try (PreparedStatement statement = connection.prepareStatement(
                            """
                            INSERT INTO employee (employee_code, full_name, department_id, position_id, status)
                            VALUES (?, ?, ?, ?, ?)
                            """,
                            Statement.RETURN_GENERATED_KEYS
                    )) {
                        statement.setQueryTimeout(30);
                        bindEmployee(statement, draft);
                        statement.executeUpdate();
                        long employeeId;
                        try (ResultSet keys = statement.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("Employee insert returned no generated key");
                            }
                            employeeId = keys.getLong(1);
                        }
                        EmployeeRecord saved = findEmployee(connection, employeeId)
                                .orElseThrow(() -> new SQLException("Inserted employee could not be read"));
                        JdbcAuditWriter.record(
                                connection,
                                actorAccountId,
                                "USER",
                                "CREATED",
                                "EMPLOYEE",
                                employeeId,
                                employeeDetails(null, saved)
                        );
                        connection.commit();
                        return saved;
                    }
                }

                long[] currentReferences = findEmployeeReferences(connection, draft.employeeId());
                EmployeeRecord before = findEmployee(connection, draft.employeeId())
                        .orElseThrow(() -> new SQLException("Employee does not exist", "02000"));
                if (currentReferences[0] != draft.departmentId()) {
                    requireActiveReference(connection, "department", "department_id", draft.departmentId());
                }
                if (currentReferences[1] != draft.positionId()) {
                    requireActiveReference(connection, "job_position", "position_id", draft.positionId());
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        """
                        UPDATE employee
                        SET employee_code = ?, full_name = ?, department_id = ?, position_id = ?, status = ?
                        WHERE employee_id = ?
                        """)) {
                    statement.setQueryTimeout(30);
                    bindEmployee(statement, draft);
                    statement.setLong(6, draft.employeeId());
                    if (statement.executeUpdate() == 0) {
                        throw new SQLException("Employee does not exist", "02000");
                    }
                }
                EmployeeRecord saved = findEmployee(connection, draft.employeeId())
                        .orElseThrow(() -> new SQLException("Updated employee could not be read"));
                JdbcAuditWriter.record(
                        connection,
                        actorAccountId,
                        "USER",
                        "UPDATED",
                        "EMPLOYEE",
                        draft.employeeId(),
                        employeeDetails(before, saved)
                );
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    @Override
    public String linkCasualAccount(long employeeId, String loginName, long actorAccountId) throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                requireEmployee(connection, employeeId);
                AccountLink account = findAccountForLink(connection, loginName);
                if (!account.roles().contains(Role.CASUAL)) {
                    throw new SQLException("Only an account with the CASUAL role may be linked", "45001");
                }
                if (account.employeeId() != null && account.employeeId() != employeeId) {
                    throw new SQLException("Account is already linked to an employee", "23000");
                }
                if (account.employeeId() == null && employeeHasAccount(connection, employeeId)) {
                    throw new SQLException("Employee is already linked to an account", "23000");
                }
                if (account.employeeId() == null) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "UPDATE user_account SET employee_id = ? WHERE account_id = ? AND employee_id IS NULL")) {
                        statement.setLong(1, employeeId);
                        statement.setLong(2, account.accountId());
                        if (statement.executeUpdate() != 1) {
                            throw new SQLException("Account link changed concurrently", "23000");
                        }
                    }
                    ObjectNode details = JsonNodeFactory.instance.objectNode()
                            .put("employeeId", employeeId)
                            .put("accountId", account.accountId())
                            .put("loginName", account.loginName());
                    JdbcAuditWriter.record(
                            connection,
                            actorAccountId,
                            "USER",
                            "LINKED",
                            "EMPLOYEE",
                            employeeId,
                            details
                    );
                }
                connection.commit();
                return account.loginName();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    @Override
    public List<DepartmentRecord> listDepartments() throws SQLException {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT department_id, name, status FROM department ORDER BY name")) {
            statement.setQueryTimeout(30);
            try (ResultSet result = statement.executeQuery()) {
                List<DepartmentRecord> departments = new ArrayList<>();
                while (result.next()) {
                    departments.add(new DepartmentRecord(
                            result.getLong("department_id"),
                            result.getString("name"),
                            EmployeeStatus.valueOf(result.getString("status"))
                    ));
                }
                return List.copyOf(departments);
            }
        }
    }

    @Override
    public DepartmentRecord saveDepartment(
            Long departmentId,
            String name,
            EmployeeStatus status,
            long actorAccountId
    )
            throws SQLException {
        return saveCatalog(
                departmentId,
                name,
                status,
                "department",
                "department_id",
                DepartmentRecord::new,
                "DEPARTMENT",
                actorAccountId
        );
    }

    @Override
    public List<PositionRecord> listPositions() throws SQLException {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT position_id, name, status FROM job_position ORDER BY name")) {
            statement.setQueryTimeout(30);
            try (ResultSet result = statement.executeQuery()) {
                List<PositionRecord> positions = new ArrayList<>();
                while (result.next()) {
                    positions.add(new PositionRecord(
                            result.getLong("position_id"),
                            result.getString("name"),
                            EmployeeStatus.valueOf(result.getString("status"))
                    ));
                }
                return List.copyOf(positions);
            }
        }
    }

    @Override
    public PositionRecord savePosition(
            Long positionId,
            String name,
            EmployeeStatus status,
            long actorAccountId
    )
            throws SQLException {
        return saveCatalog(
                positionId,
                name,
                status,
                "job_position",
                "position_id",
                PositionRecord::new,
                "POSITION",
                actorAccountId
        );
    }

    private <T> T saveCatalog(
            Long id,
            String name,
            EmployeeStatus status,
            String table,
            String idColumn,
            CatalogFactory<T> factory,
            String entityType,
            long actorAccountId
    ) throws SQLException {
        try (Connection connection = connectionFactory.openConnection()) {
            connection.setAutoCommit(false);
            try {
                CatalogState before = id == null ? null : findCatalog(connection, table, idColumn, id);
                String sql = id == null
                        ? "INSERT INTO " + table + " (name, status) VALUES (?, ?)"
                        : "UPDATE " + table + " SET name = ?, status = ? WHERE " + idColumn + " = ?";
                long savedId = id == null ? insertCatalog(connection, sql, name, status)
                        : updateCatalog(connection, sql, id, name, status);
                T saved = factory.create(savedId, name, status);
                CatalogState after = new CatalogState(name, status);
                ObjectNode details = JsonNodeFactory.instance.objectNode()
                        .set("after", catalogSnapshot(after));
                if (before != null) {
                    details.set("before", catalogSnapshot(before));
                }
                String action = before == null
                        ? "CREATED"
                        : before.status() != status && before.name().equals(name) ? "STATUS_CHANGED" : "UPDATED";
                JdbcAuditWriter.record(
                        connection,
                        actorAccountId,
                        "USER",
                        action,
                        entityType,
                        savedId,
                        details
                );
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    private static long insertCatalog(Connection connection, String sql, String name, EmployeeStatus status)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setQueryTimeout(30);
            statement.setString(1, name);
            statement.setString(2, status.name());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Catalog insert returned no generated key");
                }
                return keys.getLong(1);
            }
        }
    }

    private static long updateCatalog(
            Connection connection,
            String sql,
            long id,
            String name,
            EmployeeStatus status
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(30);
            statement.setString(1, name);
            statement.setString(2, status.name());
            statement.setLong(3, id);
            if (statement.executeUpdate() == 0) {
                throw new SQLException("Catalog record does not exist", "02000");
            }
            return id;
        }
    }

    private static CatalogState findCatalog(Connection connection, String table, String idColumn, long id)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name, status FROM " + table + " WHERE " + idColumn + " = ? FOR UPDATE")) {
            statement.setQueryTimeout(30);
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Catalog record does not exist", "02000");
                }
                return new CatalogState(
                        result.getString("name"),
                        EmployeeStatus.valueOf(result.getString("status"))
                );
            }
        }
    }

    private static ObjectNode employeeDetails(EmployeeRecord before, EmployeeRecord after) {
        ObjectNode details = JsonNodeFactory.instance.objectNode()
                .set("after", employeeSnapshot(after));
        if (before != null) {
            details.set("before", employeeSnapshot(before));
        }
        return details;
    }

    private static ObjectNode employeeSnapshot(EmployeeRecord employee) {
        return JsonNodeFactory.instance.objectNode()
                .put("employeeCode", employee.employeeCode())
                .put("fullName", employee.fullName())
                .put("departmentId", employee.departmentId())
                .put("positionId", employee.positionId())
                .put("status", employee.status().name());
    }

    private static ObjectNode catalogSnapshot(CatalogState state) {
        return JsonNodeFactory.instance.objectNode()
                .put("name", state.name())
                .put("status", state.status().name());
    }

    private static Optional<EmployeeRecord> findEmployee(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                EMPLOYEE_SELECT + " WHERE e.employee_id = ?")) {
            statement.setLong(1, employeeId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(readEmployee(result)) : Optional.empty();
            }
        }
    }

    private static void requireActiveReference(Connection connection, String table, String idColumn, long id)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT status FROM " + table + " WHERE " + idColumn + " = ? FOR UPDATE")) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Department or position does not exist", "02000");
                }
                if (!EmployeeStatus.ACTIVE.name().equals(result.getString("status"))) {
                    throw new SQLException("Inactive department or position cannot be assigned", "45000");
                }
            }
        }
    }

    private static void requireEmployee(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT employee_id FROM employee WHERE employee_id = ? FOR UPDATE")) {
            statement.setLong(1, employeeId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Employee does not exist", "02000");
                }
            }
        }
    }

    private static AccountLink findAccountForLink(Connection connection, String loginName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                """
                SELECT a.account_id, a.login_name, a.employee_id, r.role_code
                FROM user_account a
                LEFT JOIN user_role ur ON ur.account_id = a.account_id
                LEFT JOIN app_role r ON r.role_id = ur.role_id
                WHERE a.login_name = ?
                FOR UPDATE
                """)) {
            statement.setString(1, loginName);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("CASUAL account does not exist", "02000");
                }
                long accountId = result.getLong("account_id");
                String storedLoginName = result.getString("login_name");
                long linkedEmployeeId = result.getLong("employee_id");
                Long employeeId = result.wasNull() ? null : linkedEmployeeId;
                java.util.EnumSet<Role> roles = java.util.EnumSet.noneOf(Role.class);
                do {
                    String roleCode = result.getString("role_code");
                    if (roleCode != null) {
                        roles.add(Role.valueOf(roleCode));
                    }
                } while (result.next());
                return new AccountLink(accountId, storedLoginName, employeeId, roles);
            }
        }
    }

    private static boolean employeeHasAccount(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT account_id FROM user_account WHERE employee_id = ? FOR UPDATE")) {
            statement.setLong(1, employeeId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static long[] findEmployeeReferences(Connection connection, long employeeId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT department_id, position_id FROM employee WHERE employee_id = ? FOR UPDATE")) {
            statement.setQueryTimeout(30);
            statement.setLong(1, employeeId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Employee does not exist", "02000");
                }
                return new long[]{result.getLong("department_id"), result.getLong("position_id")};
            }
        }
    }

    private static void bindEmployee(PreparedStatement statement, EmployeeDraft draft) throws SQLException {
        statement.setString(1, draft.employeeCode());
        statement.setString(2, draft.fullName());
        statement.setLong(3, draft.departmentId());
        statement.setLong(4, draft.positionId());
        statement.setString(5, draft.status().name());
    }

    private static void bind(PreparedStatement statement, List<Object> parameters) throws SQLException {
        for (int index = 0; index < parameters.size(); index++) {
            Object value = parameters.get(index);
            if (value instanceof String text) {
                statement.setString(index + 1, text);
            } else if (value instanceof Long number) {
                statement.setLong(index + 1, number);
            } else if (value instanceof Integer number) {
                statement.setInt(index + 1, number);
            } else {
                throw new IllegalArgumentException("Unsupported query parameter type");
            }
        }
    }

    private static EmployeeRecord readEmployee(ResultSet result) throws SQLException {
        return new EmployeeRecord(
                result.getLong("employee_id"),
                result.getString("employee_code"),
                result.getString("full_name"),
                result.getLong("department_id"),
                result.getString("department_name"),
                result.getLong("position_id"),
                result.getString("position_name"),
                EmployeeStatus.valueOf(result.getString("status"))
        );
    }

    private static void rollback(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }

    @FunctionalInterface
    private interface CatalogFactory<T> {
        T create(long id, String name, EmployeeStatus status);
    }

    private record CatalogState(String name, EmployeeStatus status) {
    }

    private record AccountLink(long accountId, String loginName, Long employeeId, java.util.Set<Role> roles) {
    }
}
