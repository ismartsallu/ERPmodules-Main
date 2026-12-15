package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChartOfAccountsRepository extends JpaRepository<ChartOfAccounts, Long> {
    List<ChartOfAccounts> findAllByOrderByCodeAsc();
}
