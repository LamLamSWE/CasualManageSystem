package com.casualmanage.server.hr;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface HumanResourcesRepository {
    List<EmployeeRecord> searchEmployees(
            String query,
            EmployeeStatus status,
            Long departmentId,
            Long positionId,
            int offset,
            int limit
    ) throws SQLException;

    Optional<EmployeeRecord> findEmployee(long employeeId) throws SQLException;

    EmployeeRecord saveEmployee(EmployeeDraft draft, long actorAccountId) throws SQLException;

    String linkCasualAccount(long employeeId, String loginName, long actorAccountId) throws SQLException;

    List<DepartmentRecord> listDepartments() throws SQLException;

    DepartmentRecord saveDepartment(Long departmentId, String name, EmployeeStatus status, long actorAccountId)
            throws SQLException;

    List<PositionRecord> listPositions() throws SQLException;

    PositionRecord savePosition(Long positionId, String name, EmployeeStatus status, long actorAccountId)
            throws SQLException;
}
