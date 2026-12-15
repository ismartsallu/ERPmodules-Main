package com.erp.api.modules.hr;

import com.erp.api.modules.platform.UserEmployeeLookup;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Primary
public class UserEmployeeLookupImpl implements UserEmployeeLookup {
    private final EmployeeRepository employees;

    public UserEmployeeLookupImpl(EmployeeRepository employees) {
        this.employees = employees;
    }

    @Override
    public Map<Long, EmployeeSummary> byUserIds() {
        Map<Long, EmployeeSummary> map = new HashMap<>();
        for (Employee e : employees.findAll()) {
            if (e.getUserId() != null) map.put(e.getUserId(), summary(e));
        }
        return map;
    }

    @Override
    public Map<Long, EmployeeSummary> byEmployeeIds() {
        Map<Long, EmployeeSummary> map = new HashMap<>();
        for (Employee e : employees.findAll()) {
            map.put(e.getId(), summary(e));
        }
        return map;
    }

    @Override
    public List<EmployeeSummary> activeEmployees() {
        return employees.findByIsActiveTrueOrderByEmployeeNumberAsc().stream()
                .map(UserEmployeeLookupImpl::summary)
                .toList();
    }

    @Override
    @Transactional
    public void linkUserToEmployee(long userId, Long employeeId) {
        Employee current = employees.findByUserId(userId).orElse(null);
        if (current != null && !Objects.equals(current.getId(), employeeId)) {
            current.setUserId(null);
            employees.saveAndFlush(current);
        }
        if (employeeId == null) return;
        Employee target = employees.findById(employeeId)
                .orElseThrow(() -> new DomainException("Employee not found."));
        if (target.getUserId() != null && target.getUserId() != userId) {
            throw new DomainException("Employee " + target.getEmployeeNumber() + " is already linked to another user.");
        }
        target.setUserId(userId);
        employees.save(target);
    }

    private static EmployeeSummary summary(Employee e) {
        return new EmployeeSummary(e.getId(), e.getEmployeeNumber(), e.getFullName(), e.getUserId());
    }
}
