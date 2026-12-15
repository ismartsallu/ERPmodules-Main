package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class HrTimeScope {
    private final EmployeeRepository employees;
    private final OperatingUnitRepository ous;
    private final AccessService access;
    private final CurrentUser currentUser;

    public HrTimeScope(
            EmployeeRepository employees,
            OperatingUnitRepository ous,
            AccessService access,
            CurrentUser currentUser
    ) {
        this.employees = employees;
        this.ous = ous;
        this.access = access;
        this.currentUser = currentUser;
    }

    public Employee employee(long id) {
        return employees.findById(id).orElseThrow(() -> new DomainException("Employee not found."));
    }

    public void ensure(String perm, Employee e) {
        if (e.getOperatingUnitId() != null) access.ensure(perm, ScopeType.OperatingUnit, e.getOperatingUnitId());
        else if (!access.can(perm, ScopeType.Global, null)) throw new ForbiddenException();
    }

    public boolean can(String perm, Employee e) {
        try {
            ensure(perm, e);
            return true;
        } catch (ForbiddenException ex) {
            return false;
        }
    }

    public Employee meOrNull() {
        Long uid = currentUser.getId();
        return uid == null ? null : employees.findByUserId(uid).orElse(null);
    }

    public Employee me() {
        Employee m = meOrNull();
        if (m == null) throw new DomainException("Your user is not linked to an employee record.");
        return m;
    }

    public List<Employee> scoped(String perm) {
        List<Long> okOus = new ArrayList<>();
        for (OperatingUnit o : ous.findAll()) {
            if (access.can(perm, ScopeType.OperatingUnit, o.getId())) okOus.add(o.getId());
        }
        boolean global = access.can(perm, ScopeType.Global, null);
        return employees.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(e -> e.getOperatingUnitId() == null ? global : okOus.contains(e.getOperatingUnitId()))
                .toList();
    }
}
