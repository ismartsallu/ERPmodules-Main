package com.erp.api.modules.zatca;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.FieldProtector;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@Primary
public class ZatcaIssuer implements EInvoiceIssuer {
    private final ZatcaDocumentRepository docs;
    private final ZatcaDeviceRepository devicesRepo;
    private final ZatcaSetupRepository setups;
    private final ZatcaArProvider arProvider;
    private final OperatingUnitRepository ous;
    private final ZatcaDocumentFactory factory;

    public ZatcaIssuer(
            ZatcaDocumentRepository docs,
            ZatcaDeviceRepository devicesRepo,
            ZatcaSetupRepository setups,
            ZatcaArProvider arProvider,
            OperatingUnitRepository ous,
            ZatcaDocumentFactory factory
    ) {
        this.docs = docs;
        this.devicesRepo = devicesRepo;
        this.setups = setups;
        this.arProvider = arProvider;
        this.ous = ous;
        this.factory = factory;
    }

    @Override
    @Transactional
    public void issue(long transactionId) {
        if (docs.existsByTransactionId(transactionId)) return;
        ZatcaArProvider.ArTxnSummary t = arProvider.loadSummary(transactionId)
                .orElseThrow(() -> new DomainException("Transaction not found."));
        long leId = ous.findById(t.operatingUnitId()).map(OperatingUnit::getLegalEntityId).orElseThrow();
        ZatcaSetup setup = setups.findByLegalEntityId(leId).orElse(null);
        if (setup == null || !setup.isEnabled()) return;

        for (int attempt = 0; ; attempt++) {
            List<ZatcaDevice> active = devicesRepo.findByLegalEntityIdAndIsActiveTrueAndStatusOrderByIdAsc(leId, ZatcaDeviceStatus.Active).stream()
                    .filter(d -> d.getOperatingUnitId() == null || d.getOperatingUnitId().equals(t.operatingUnitId()))
                    .toList();
            ZatcaDevice device = active.stream()
                    .filter(d -> t.operatingUnitId() == (d.getOperatingUnitId() != null ? d.getOperatingUnitId() : -1L))
                    .findFirst()
                    .orElse(active.stream().min(Comparator.comparingLong(ZatcaDevice::getId)).orElse(null));
            if (device == null) {
                throw new DomainException("E-invoicing is enabled but no active ZATCA device (EGS unit) serves this operating unit.");
            }

            ZatcaDocumentFactory.LoadedInvoice loaded = factory.load(transactionId, device.getLastIcv() + 1, device.getLastInvoiceHash(), UUID.randomUUID());
            Document ublDoc = UblBuilder.build(loaded.invoice());
            String unsigned = UblBuilder.serialize(ublDoc);
            String pem = FieldProtector.unprotect(device.getPrivateKeyEncrypted() != null
                    ? device.getPrivateKeyEncrypted() : throwDomain("The device has no private key."));
            String certB64 = ZatcaCrypto.certificateBase64FromToken(device.getProductionCsid() != null
                    ? device.getProductionCsid() : throwDomain("The device has no production CSID."));
            InvoiceSigner.SignedInvoice signed = InvoiceSigner.sign(loaded.invoice(), unsigned, pem, certB64, Instant.now());

            ZatcaDocument doc = new ZatcaDocument();
            doc.setTransactionId(transactionId);
            doc.setDeviceId(device.getId());
            doc.setUuid(loaded.invoice().uuid().toString());
            doc.setIcv(loaded.invoice().icv());
            doc.setPreviousInvoiceHash(device.getLastInvoiceHash());
            doc.setInvoiceHash(signed.invoiceHash());
            doc.setQrCode(signed.qr());
            doc.setSignedXml(signed.xml());
            doc.setKind(loaded.invoice().kind());
            doc.setStatus(ZatcaDocumentStatus.Pending);

            device.setLastIcv(loaded.invoice().icv());
            device.setLastInvoiceHash(signed.invoiceHash());

            try {
                docs.saveAndFlush(doc);
                devicesRepo.saveAndFlush(device);
                return;
            } catch (OptimisticLockingFailureException ex) {
                if (attempt >= 5) throw ex;
            }
        }
    }

    private static String throwDomain(String msg) {
        throw new DomainException(msg);
    }
}
