package com.erp.api.modules.platform;

import java.util.List;
import java.util.Map;

public interface UserEmployeeLookup {
    record EmployeeSummary(long id, String employeeNumber, String fullName, Long userId) {}

    default Map<Long, EmployeeSummary> byUserIds() { return Map.of(); }
    default Map<Long, EmployeeSummary> byEmployeeIds() { return Map.of(); }
    default List<EmployeeSummary> activeEmployees() { return List.of(); }
    default void linkUserToEmployee(long userId, Long employeeId) {}
}
