package com.erp.api.modules.inv;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class UomService {
    private final UomRepository uomRepo;
    private final UomConversionRepository convRepo;

    public UomService(UomRepository uomRepo, UomConversionRepository convRepo) {
        this.uomRepo = uomRepo;
        this.convRepo = convRepo;
    }

    public BigDecimal rate(long fromUomId, long toUomId, Long itemId) {
        if (fromUomId == toUomId) return BigDecimal.ONE;
        Uom from = uomRepo.findById(fromUomId).orElseThrow(() -> new DomainException("Source UOM not found."));
        Uom to = uomRepo.findById(toUomId).orElseThrow(() -> new DomainException("Target UOM not found."));
        if (from.getClassId() == to.getClassId()) {
            return from.getRateToBase().divide(to.getRateToBase(), 10, RoundingMode.HALF_UP);
        }
        List<UomConversion> candidates = new java.util.ArrayList<>();
        if (itemId != null) {
            candidates.addAll(convRepo.findByItemId(itemId));
        }
        candidates.addAll(convRepo.findByItemId(null));
        for (UomConversion c : candidates) {
            if (c.getFromUomId() == fromUomId && c.getToUomId() == toUomId) {
                return c.getRate().setScale(10, RoundingMode.HALF_UP);
            }
            if (c.getFromUomId() == toUomId && c.getToUomId() == fromUomId) {
                return BigDecimal.ONE.divide(c.getRate(), 10, RoundingMode.HALF_UP);
            }
        }
        throw new DomainException("No conversion between " + from.getCode() + " and " + to.getCode()
                + (itemId == null ? "" : " for this item") + ".");
    }

    public BigDecimal convert(BigDecimal qty, long fromUomId, long toUomId, Long itemId) {
        return qty.multiply(rate(fromUomId, toUomId, itemId)).setScale(10, RoundingMode.HALF_UP);
    }
}
