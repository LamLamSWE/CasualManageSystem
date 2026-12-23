package com.casualmanage.server.hr;

public record EmployeeDraft(
        Long employeeId,
        String employeeCode,
        String fullName,
        long departmentId,
        long positionId,
        EmployeeStatus status
) {
}
