package com.erp.api.modules.zatca;

import com.erp.api.modules.tax.VatCategory;
import com.erp.api.shared.DomainException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class UblBuilder {
    public static final String INV_NS = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    public static final String CAC_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    public static final String CBC_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    public static final String EXT_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Map<String, String[]> EXEMPTIONS = Map.of(
            "Z", new String[]{"VATEX-SA-32", "Export of goods"},
            "E", new String[]{"VATEX-SA-29", "Financial services mentioned in Article 29 of the VAT Regulations"},
            "O", new String[]{"VATEX-SA-OOS", "Not subject to VAT"}
    );

    private UblBuilder() {}

    public record UblParty(
            String name, String vatNumber, String idScheme, String idValue,
            String street, String buildingNumber, String district, String city,
            String postalCode, String country, String additionalNumber
    ) {}

    public record UblLine(
            int number, String name, BigDecimal quantity, String unitCode,
            BigDecimal unitPrice, BigDecimal amount, BigDecimal taxAmount,
            String category, BigDecimal percent
    ) {}

    public record UblInvoice(
            String id, UUID uuid, LocalDate issueDate, LocalTime issueTime,
            int typeCode, ZatcaInvoiceKind kind, String currency, BigDecimal currencyRate,
            long icv, String previousHash, String billingReference, String reason,
            LocalDate deliveryDate, String paymentMeansCode, UblParty seller, UblParty buyer,
            List<UblLine> lines
    ) {
        public BigDecimal lineExtension() {
            return lines.stream().map(UblLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        public BigDecimal taxTotal() {
            return lines.stream().map(UblLine::taxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        public BigDecimal taxInclusive() {
            return lineExtension().add(taxTotal());
        }
        public String transactionCode() {
            return kind == ZatcaInvoiceKind.Standard ? "0100000" : "0200000";
        }
        public String timestamp() {
            return issueDate.format(DATE_FMT) + "T" + issueTime.format(TIME_FMT);
        }
    }

    public static String m(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String q(BigDecimal v) {
        DecimalFormat df = new DecimalFormat("0.######", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return df.format(v == null ? BigDecimal.ZERO : v);
    }

    public static String categoryCode(String vatCategory) {
        return switch (vatCategory) {
            case VatCategory.STANDARD -> "S";
            case VatCategory.ZERO_RATED -> "Z";
            case VatCategory.EXEMPT -> "E";
            case VatCategory.OUT_OF_SCOPE -> "O";
            default -> throw new DomainException("Unknown VAT category '" + vatCategory + "'.");
        };
    }

    public static Document build(UblInvoice i) {
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("An e-invoice needs at least one line.");
        if (i.seller().vatNumber() == null || i.seller().vatNumber().isBlank() || i.seller().vatNumber().length() != 15) {
            throw new DomainException("The seller needs a 15-digit VAT number (legal entity).");
        }
        if (blank(i.seller().street()) || blank(i.seller().buildingNumber()) || blank(i.seller().district())
                || blank(i.seller().city()) || blank(i.seller().postalCode())) {
            throw new DomainException("The seller national address (street, building number, district, city, postal code) is incomplete in the ZATCA setup.");
        }
        if (i.kind() == ZatcaInvoiceKind.Standard) {
            if (blank(i.buyer().vatNumber())) throw new DomainException("A standard (B2B) tax invoice needs the buyer's VAT number.");
            if (blank(i.buyer().street()) || blank(i.buyer().city()) || blank(i.buyer().postalCode())
                    || blank(i.buyer().buildingNumber()) || blank(i.buyer().district())) {
                throw new DomainException("A standard tax invoice needs the full buyer national address (street, building number, district, city, postal code).");
            }
        }
        if (i.typeCode() == 381 || i.typeCode() == 383) {
            if (blank(i.billingReference())) throw new DomainException("Credit and debit notes must reference the original invoice.");
            if (blank(i.reason())) throw new DomainException("Credit and debit notes need a reason.");
        }

        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().newDocument();
            doc.setXmlStandalone(true);

            Element root = doc.createElementNS(INV_NS, "Invoice");
            root.setAttribute("xmlns:cac", CAC_NS);
            root.setAttribute("xmlns:cbc", CBC_NS);
            root.setAttribute("xmlns:ext", EXT_NS);
            doc.appendChild(root);

            String cur = i.currency();
            addCbc(doc, root, "ProfileID", "reporting:1.0");
            addCbc(doc, root, "ID", i.id());
            addCbc(doc, root, "UUID", i.uuid().toString());
            addCbc(doc, root, "IssueDate", i.issueDate().format(DATE_FMT));
            addCbc(doc, root, "IssueTime", i.issueTime().format(TIME_FMT));
            Element itc = addCbc(doc, root, "InvoiceTypeCode", String.valueOf(i.typeCode()));
            itc.setAttribute("name", i.transactionCode());
            addCbc(doc, root, "DocumentCurrencyCode", cur);
            addCbc(doc, root, "TaxCurrencyCode", "SAR");

            if (i.typeCode() == 381 || i.typeCode() == 383) {
                Element br = addCac(doc, root, "BillingReference");
                Element idr = addCac(doc, br, "InvoiceDocumentReference");
                addCbc(doc, idr, "ID", i.billingReference());
            }

            Element adrIcv = addCac(doc, root, "AdditionalDocumentReference");
            addCbc(doc, adrIcv, "ID", "ICV");
            addCbc(doc, adrIcv, "UUID", String.valueOf(i.icv()));

            Element adrPih = addCac(doc, root, "AdditionalDocumentReference");
            addCbc(doc, adrPih, "ID", "PIH");
            Element att = addCac(doc, adrPih, "Attachment");
            Element bin = addCbc(doc, att, "EmbeddedDocumentBinaryObject", i.previousHash());
            bin.setAttribute("mimeCode", "text/plain");

            root.appendChild(buildParty(doc, "AccountingSupplierParty", i.seller(), true));
            root.appendChild(buildParty(doc, "AccountingCustomerParty", i.buyer(), !blank(i.buyer().street())));

            LocalDate delivery = i.deliveryDate() != null ? i.deliveryDate() : i.issueDate();
            Element del = addCac(doc, root, "Delivery");
            addCbc(doc, del, "ActualDeliveryDate", delivery.format(DATE_FMT));
            addCbc(doc, del, "LatestDeliveryDate", delivery.format(DATE_FMT));

            Element pm = addCac(doc, root, "PaymentMeans");
            addCbc(doc, pm, "PaymentMeansCode", i.paymentMeansCode());
            if (!blank(i.reason()) && (i.typeCode() == 381 || i.typeCode() == 383)) {
                addCbc(doc, pm, "InstructionNote", i.reason());
            }

            BigDecimal taxSar = i.taxTotal().multiply(i.currencyRate()).setScale(2, RoundingMode.HALF_UP);
            Element ttSar = addCac(doc, root, "TaxTotal");
            addAmt(doc, ttSar, "TaxAmount", taxSar, "SAR");

            Element ttDoc = addCac(doc, root, "TaxTotal");
            addAmt(doc, ttDoc, "TaxAmount", i.taxTotal(), cur);

            Map<String, List<UblLine>> taxGroups = new TreeMap<>();
            for (UblLine l : i.lines()) {
                taxGroups.computeIfAbsent(l.category() + "|" + m(l.percent()), k -> new ArrayList<>()).add(l);
            }
            for (List<UblLine> grp : taxGroups.values()) {
                UblLine sample = grp.get(0);
                BigDecimal taxable = grp.stream().map(UblLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal taxAmt = grp.stream().map(UblLine::taxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                Element sub = addCac(doc, ttDoc, "TaxSubtotal");
                addAmt(doc, sub, "TaxableAmount", taxable, cur);
                addAmt(doc, sub, "TaxAmount", taxAmt, cur);
                sub.appendChild(buildTaxCategory(doc, "TaxCategory", sample.category(), sample.percent(), true, true));
            }

            Element lmt = addCac(doc, root, "LegalMonetaryTotal");
            addAmt(doc, lmt, "LineExtensionAmount", i.lineExtension(), cur);
            addAmt(doc, lmt, "TaxExclusiveAmount", i.lineExtension(), cur);
            addAmt(doc, lmt, "TaxInclusiveAmount", i.taxInclusive(), cur);
            addAmt(doc, lmt, "AllowanceTotalAmount", BigDecimal.ZERO, cur);
            addAmt(doc, lmt, "PrepaidAmount", BigDecimal.ZERO, cur);
            addAmt(doc, lmt, "PayableAmount", i.taxInclusive(), cur);

            for (UblLine l : i.lines()) {
                Element il = addCac(doc, root, "InvoiceLine");
                addCbc(doc, il, "ID", String.valueOf(l.number()));
                Element qty = addCbc(doc, il, "InvoicedQuantity", q(l.quantity()));
                qty.setAttribute("unitCode", l.unitCode());
                addAmt(doc, il, "LineExtensionAmount", l.amount(), cur);

                Element lineTt = addCac(doc, il, "TaxTotal");
                addAmt(doc, lineTt, "TaxAmount", l.taxAmount(), cur);
                addAmt(doc, lineTt, "RoundingAmount", l.amount().add(l.taxAmount()), cur);

                Element item = addCac(doc, il, "Item");
                addCbc(doc, item, "Name", l.name());
                item.appendChild(buildTaxCategory(doc, "ClassifiedTaxCategory", l.category(), l.percent(), false, false));

                Element price = addCac(doc, il, "Price");
                addAmt(doc, price, "PriceAmount", l.unitPrice(), cur);
            }

            return doc;
        } catch (DomainException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build UBL XML", ex);
        }
    }

    public static String serialize(Document doc) {
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            Transformer t = tf.newTransformer();
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            t.setOutputProperty(OutputKeys.INDENT, "no");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            StringWriter sw = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(sw));
            return sw.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("XML serialization failed", ex);
        }
    }

    private static Element addCbc(Document doc, Element parent, String localName, String text) {
        Element el = doc.createElementNS(CBC_NS, "cbc:" + localName);
        el.setTextContent(text == null ? "" : text);
        parent.appendChild(el);
        return el;
    }

    private static Element addCac(Document doc, Element parent, String localName) {
        Element el = doc.createElementNS(CAC_NS, "cac:" + localName);
        parent.appendChild(el);
        return el;
    }

    private static Element addAmt(Document doc, Element parent, String localName, BigDecimal v, String cur) {
        Element el = addCbc(doc, parent, localName, m(v));
        el.setAttribute("currencyID", cur);
        return el;
    }

    private static Element buildTaxCategory(Document doc, String tagName, String code, BigDecimal pct, boolean withReason, boolean schemeAttrs) {
        Element cat = doc.createElementNS(CAC_NS, "cac:" + tagName);
        Element id = addCbc(doc, cat, "ID", code);
        if (schemeAttrs) {
            id.setAttribute("schemeID", "UN/ECE 5305");
            id.setAttribute("schemeAgencyID", "6");
        }
        addCbc(doc, cat, "Percent", m(pct));
        if (withReason && EXEMPTIONS.containsKey(code)) {
            String[] ex = EXEMPTIONS.get(code);
            addCbc(doc, cat, "TaxExemptionReasonCode", ex[0]);
            addCbc(doc, cat, "TaxExemptionReason", ex[1]);
        }
        Element scheme = addCac(doc, cat, "TaxScheme");
        Element sid = addCbc(doc, scheme, "ID", "VAT");
        if (schemeAttrs) {
            sid.setAttribute("schemeID", "UN/ECE 5153");
            sid.setAttribute("schemeAgencyID", "6");
        }
        return cat;
    }

    private static Element buildParty(Document doc, String wrapperTag, UblParty p, boolean includeAddress) {
        Element wrap = doc.createElementNS(CAC_NS, "cac:" + wrapperTag);
        Element party = addCac(doc, wrap, "Party");
        if (p.idValue() != null) {
            Element pi = addCac(doc, party, "PartyIdentification");
            Element id = addCbc(doc, pi, "ID", p.idValue());
            id.setAttribute("schemeID", p.idScheme() != null ? p.idScheme() : "CRN");
        }
        if (includeAddress) {
            Element addr = addCac(doc, party, "PostalAddress");
            addCbc(doc, addr, "StreetName", p.street());
            if (p.buildingNumber() != null) addCbc(doc, addr, "BuildingNumber", p.buildingNumber());
            if (p.additionalNumber() != null) addCbc(doc, addr, "PlotIdentification", p.additionalNumber());
            if (p.district() != null) addCbc(doc, addr, "CitySubdivisionName", p.district());
            addCbc(doc, addr, "CityName", p.city());
            if (p.postalCode() != null) addCbc(doc, addr, "PostalZone", p.postalCode());
            Element country = addCac(doc, addr, "Country");
            addCbc(doc, country, "IdentificationCode", p.country());
        }
        if (p.vatNumber() != null) {
            Element pts = addCac(doc, party, "PartyTaxScheme");
            addCbc(doc, pts, "CompanyID", p.vatNumber());
            Element ts = addCac(doc, pts, "TaxScheme");
            addCbc(doc, ts, "ID", "VAT");
        }
        Element ple = addCac(doc, party, "PartyLegalEntity");
        addCbc(doc, ple, "RegistrationName", p.name());
        return wrap;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
