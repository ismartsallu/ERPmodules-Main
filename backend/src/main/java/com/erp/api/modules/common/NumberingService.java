package com.erp.api.modules.common;

import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Locale;

@Service
public class NumberingService {
    private final DocumentSequenceRepository repo;
    private final EntityManager em;
    private final PlatformTransactionManager txManager;

    public NumberingService(DocumentSequenceRepository repo, EntityManager em, PlatformTransactionManager txManager) {
        this.repo = repo;
        this.em = em;
        this.txManager = txManager;
    }

    public String next(String documentType, Long operatingUnitId, LocalDate date) {
        String type = documentType.toUpperCase(Locale.ROOT);
        int year = date.getYear();
        DocumentSequence match = repo.findByDocumentType(type).stream()
                .filter(s -> s.getFiscalYear() == null || s.getFiscalYear() == year)
                .filter(s -> operatingUnitId == null
                        ? s.getOperatingUnitId() == null
                        : (s.getOperatingUnitId() == null || operatingUnitId.equals(s.getOperatingUnitId())))
                .sorted(Comparator
                        .comparing((DocumentSequence s) -> s.getOperatingUnitId() != null).reversed()
                        .thenComparing(Comparator.comparing((DocumentSequence s) -> s.getFiscalYear() != null).reversed()))
                .findFirst()
                .orElseThrow(() -> new DomainException("No numbering sequence defined for " + type + "."));

        int propagation = match.isGapless()
                ? TransactionDefinition.PROPAGATION_REQUIRED
                : TransactionDefinition.PROPAGATION_REQUIRES_NEW;
        TransactionTemplate tt = new TransactionTemplate(txManager);
        tt.setPropagationBehavior(propagation);
        return tt.execute(status -> {
            DocumentSequence locked = repo.findLockedById(match.getId())
                    .orElseThrow(() -> new DomainException("No numbering sequence defined for " + type + "."));
            em.refresh(locked);
            String number = locked.format(locked.getNextNumber(), year);
            locked.setNextNumber(locked.getNextNumber() + 1);
            repo.saveAndFlush(locked);
            return number;
        });
    }
}
