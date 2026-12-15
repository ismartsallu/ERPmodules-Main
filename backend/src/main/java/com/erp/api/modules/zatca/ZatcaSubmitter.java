package com.erp.api.modules.zatca;

import com.erp.api.shared.FieldProtector;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

@Service
public class ZatcaSubmitter {
    public static final int MAX_ATTEMPTS = 12;

    private final ZatcaDocumentRepository docs;
    private final ZatcaDeviceRepository devices;
    private final ZatcaSetupRepository setups;
    private final ZatcaApiClient api;
    private final ObjectMapper mapper;

    public ZatcaSubmitter(
            ZatcaDocumentRepository docs,
            ZatcaDeviceRepository devices,
            ZatcaSetupRepository setups,
            ZatcaApiClient api,
            ObjectMapper mapper
    ) {
        this.docs = docs;
        this.devices = devices;
        this.setups = setups;
        this.api = api;
        this.mapper = mapper;
    }

    @Transactional
    public void submit(long documentId) {
        ZatcaDocument doc = docs.findById(documentId).orElse(null);
        if (doc == null || doc.getStatus() == ZatcaDocumentStatus.Cleared
                || doc.getStatus() == ZatcaDocumentStatus.Reported
                || doc.getStatus() == ZatcaDocumentStatus.Rejected) {
            return;
        }
        ZatcaDevice device = devices.findById(doc.getDeviceId()).orElseThrow();
        ZatcaEnvironment env = setups.findByLegalEntityId(device.getLegalEntityId())
                .map(ZatcaSetup::getEnvironment).orElse(ZatcaEnvironment.Sandbox);
        Instant now = Instant.now();
        doc.setAttempts(doc.getAttempts() + 1);
        doc.setLastAttemptAt(now);

        if (device.getProductionCsid() == null || device.getProductionSecretEncrypted() == null) {
            fail(doc, now, "The device has no production CSID.");
            docs.save(doc);
            return;
        }
        String secret = FieldProtector.unprotect(device.getProductionSecretEncrypted());
        ZatcaApiClient.ZatcaResponse res = doc.getKind() == ZatcaInvoiceKind.Standard
                ? api.clear(env, device.getProductionCsid(), secret, doc.getInvoiceHash(), doc.getUuid(), doc.getSignedXml())
                : api.report(env, device.getProductionCsid(), secret, doc.getInvoiceHash(), doc.getUuid(), doc.getSignedXml());

        String body = res.body();
        doc.setResponseJson(body.length() > 50_000 ? body.substring(0, 50_000) : body);
        if (res.ok()) {
            doc.setStatus(doc.getKind() == ZatcaInvoiceKind.Standard ? ZatcaDocumentStatus.Cleared : ZatcaDocumentStatus.Reported);
            doc.setSubmittedAt(now);
            doc.setNextAttemptAt(null);
            doc.setErrors(null);
            doc.setWarnings(res.messages("warningMessages"));
            String cleared = res.str("clearedInvoice");
            if (cleared != null && !cleared.isEmpty()) {
                doc.setClearedXml(new String(Base64.getDecoder().decode(cleared), StandardCharsets.UTF_8));
                String qr = qrFromXml(doc.getClearedXml());
                if (qr != null) doc.setQrCode(qr);
            }
        } else if (res.status() == 400 || res.status() == 409 || res.status() == 413) {
            doc.setStatus(ZatcaDocumentStatus.Rejected);
            doc.setNextAttemptAt(null);
            String err = res.messages("errorMessages");
            doc.setErrors(err != null ? err : jsonText(body));
            doc.setWarnings(res.messages("warningMessages"));
        } else {
            fail(doc, now, res.status() == 0 ? body : "HTTP " + res.status() + ": " + truncate(body, 500));
        }
        docs.save(doc);
    }

    private void fail(ZatcaDocument d, Instant now, String error) {
        d.setStatus(ZatcaDocumentStatus.Failed);
        d.setErrors(jsonText(error));
        if (d.getAttempts() >= MAX_ATTEMPTS) {
            d.setNextAttemptAt(null);
        } else {
            long mins = Math.min(360L, (long) Math.pow(2, d.getAttempts() - 1));
            d.setNextAttemptAt(now.plus(mins, ChronoUnit.MINUTES));
        }
    }

    private String jsonText(String s) {
        try { return mapper.writeValueAsString(List.of(truncate(s, 2000))); }
        catch (Exception e) { return "[\"" + truncate(s, 500).replace("\"", "'") + "\"]"; }
    }

    private static String truncate(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }

    public static String qrFromXml(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            var nodes = doc.getElementsByTagNameNS(UblBuilder.CAC_NS, "AdditionalDocumentReference");
            for (int i = 0; i < nodes.getLength(); i++) {
                var el = (org.w3c.dom.Element) nodes.item(i);
                var ids = el.getElementsByTagNameNS(UblBuilder.CBC_NS, "ID");
                if (ids.getLength() > 0 && "QR".equals(ids.item(0).getTextContent())) {
                    var bins = el.getElementsByTagNameNS(UblBuilder.CBC_NS, "EmbeddedDocumentBinaryObject");
                    if (bins.getLength() > 0) return bins.item(0).getTextContent().trim();
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public void retryDue() {
        Instant now = Instant.now();
        Instant fresh = now.minus(1, ChronoUnit.MINUTES);
        List<Long> ids = docs.findAll().stream()
                .filter(d -> (d.getStatus() == ZatcaDocumentStatus.Failed && d.getNextAttemptAt() != null && !d.getNextAttemptAt().isAfter(now))
                        || (d.getStatus() == ZatcaDocumentStatus.Pending && d.getNextAttemptAt() == null && !d.getCreatedAt().isAfter(fresh)))
                .sorted(Comparator.comparingLong(ZatcaDocument::getId))
                .limit(100)
                .map(ZatcaDocument::getId)
                .toList();
        for (long id : ids) {
            try { submit(id); } catch (Exception ignored) {}
        }
    }
}
