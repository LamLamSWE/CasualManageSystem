package com.casualmanage.server.hr;

public record EmployeeRecord(
        long employeeId,
        String employeeCode,
        String fullName,
        long departmentId,
        String departmentName,
        long positionId,
        String positionName,
        EmployeeStatus status
) {
}
