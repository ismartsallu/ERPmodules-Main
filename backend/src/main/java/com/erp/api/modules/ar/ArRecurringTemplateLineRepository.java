package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ArRecurringTemplateLineRepository extends JpaRepository<ArRecurringTemplateLine, Long> {
    List<ArRecurringTemplateLine> findByTemplateIdOrderByLineNumberAsc(long templateId);
    List<ArRecurringTemplateLine> findByTemplateIdIn(Collection<Long> templateIds);
    void deleteByTemplateId(long templateId);
}
