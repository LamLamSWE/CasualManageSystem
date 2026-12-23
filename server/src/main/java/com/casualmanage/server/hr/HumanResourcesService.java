package com.casualmanage.server.hr;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class HumanResourcesService {
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 200;

    private final HumanResourcesRepository repository;

    public HumanResourcesService(HumanResourcesRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository must not be null");
        }
        this.repository = repository;
    }

    public List<EmployeeRecord> searchEmployees(
            String query,
            EmployeeStatus status,
            Long departmentId,
            Long positionId,
            int offset,
            int limit
    ) throws SQLException {
        if (offset < 0 || offset > 1_000_000) {
            throw new IllegalArgumentException("offset is out of range");
        }
        int boundedLimit = limit == 0 ? DEFAULT_PAGE_SIZE : limit;
        if (boundedLimit < 1 || boundedLimit > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (query != null && query.length() > 100) {
            throw new IllegalArgumentException("query must not exceed 100 characters");
        }
        validateOptionalId(departmentId, "departmentId");
        validateOptionalId(positionId, "positionId");
        return repository.searchEmployees(query, status, departmentId, positionId, offset, boundedLimit);
    }

    public Optional<EmployeeRecord> findEmployee(long employeeId) throws SQLException {
        validateId(employeeId, "employeeId");
        return repository.findEmployee(employeeId);
    }

    public EmployeeRecord saveEmployee(EmployeeDraft draft, long actorAccountId) throws SQLException {
        if (draft == null) {
            throw new IllegalArgumentException("employee draft is required");
        }
        validateId(actorAccountId, "actorAccountId");
        if (draft.employeeId() != null) {
            validateId(draft.employeeId(), "employeeId");
        }
        String employeeCode = requiredText(draft.employeeCode(), "employeeCode", 32)
                .toUpperCase(Locale.ROOT);
        String fullName = requiredText(draft.fullName(), "fullName", 150);
        validateId(draft.departmentId(), "departmentId");
        validateId(draft.positionId(), "positionId");
        EmployeeStatus status = draft.status() == null ? EmployeeStatus.ACTIVE : draft.status();
        return repository.saveEmployee(new EmployeeDraft(
                draft.employeeId(),
                employeeCode,
                fullName,
                draft.departmentId(),
                draft.positionId(),
                status
        ), actorAccountId);
    }

    public String linkCasualAccount(long employeeId, String loginName, long actorAccountId) throws SQLException {
        validateId(employeeId, "employeeId");
        validateId(actorAccountId, "actorAccountId");
        String normalizedLoginName = requiredText(loginName, "loginName", 100)
                .toLowerCase(Locale.ROOT);
        return repository.linkCasualAccount(employeeId, normalizedLoginName, actorAccountId);
    }

    public List<DepartmentRecord> listDepartments() throws SQLException {
        return repository.listDepartments();
    }

    public DepartmentRecord saveDepartment(Long departmentId, String name, EmployeeStatus status, long actorAccountId)
            throws SQLException {
        validateId(actorAccountId, "actorAccountId");
        if (departmentId != null) {
            validateId(departmentId, "departmentId");
        }
        return repository.saveDepartment(
                departmentId,
                requiredText(name, "name", 100),
                status == null ? EmployeeStatus.ACTIVE : status,
                actorAccountId
        );
    }

    public List<PositionRecord> listPositions() throws SQLException {
        return repository.listPositions();
    }

    public PositionRecord savePosition(Long positionId, String name, EmployeeStatus status, long actorAccountId)
            throws SQLException {
        validateId(actorAccountId, "actorAccountId");
        if (positionId != null) {
            validateId(positionId, "positionId");
        }
        return repository.savePosition(
                positionId,
                requiredText(name, "name", 100),
                status == null ? EmployeeStatus.ACTIVE : status,
                actorAccountId
        );
    }

    private static String requiredText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private static void validateId(long id, String field) {
        if (id < 1) {
            throw new IllegalArgumentException(field + " must be positive");
        }
    }

    private static void validateOptionalId(Long id, String field) {
        if (id != null) {
            validateId(id, field);
        }
    }
}
