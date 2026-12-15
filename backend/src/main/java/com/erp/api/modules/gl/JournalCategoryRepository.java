package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JournalCategoryRepository extends JpaRepository<JournalCategory, Long> {
    List<JournalCategory> findAllByOrderByCodeAsc();
}
