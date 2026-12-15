package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface DunningLetterItemRepository extends JpaRepository<DunningLetterItem, Long> {
    List<DunningLetterItem> findByLetterIdOrderByDaysOverdueDesc(long letterId);
    List<DunningLetterItem> findByLetterIdInOrderByDaysOverdueDesc(Collection<Long> letterIds);
}
