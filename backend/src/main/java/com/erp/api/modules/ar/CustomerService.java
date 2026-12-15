package com.erp.api.modules.ar;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.org.CurrencyRepository;
import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.po.PaymentTermRepository;
import com.erp.api.modules.po.SupplierRules;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.TaxKind;
import com.erp.api.modules.zatca.ZatcaInvoiceKind;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CustomerService {
    public static final String DOC_TYPE = "CUSTOMER";
    private static final Pattern FOUR_DIGITS = Pattern.compile("^\\d{4}$");
    private static final Pattern FIVE_DIGITS = Pattern.compile("^\\d{5}$");

    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final CustomerContactRepository contacts;
    private final CurrencyRepository currencies;
    private final PaymentTermRepository terms;
    private final TaxCodeRepository taxCodes;
    private final OperatingUnitRepository ous;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;

    public CustomerService(
            CustomerRepository customers,
            CustomerSiteRepository sites,
            CustomerContactRepository contacts,
            CurrencyRepository currencies,
            PaymentTermRepository terms,
            TaxCodeRepository taxCodes,
            OperatingUnitRepository ous,
            NumberingService numbering,
            DocumentSequenceRepository seqs
    ) {
        this.customers = customers;
        this.sites = sites;
        this.contacts = contacts;
        this.currencies = currencies;
        this.terms = terms;
        this.taxCodes = taxCodes;
        this.ous = ous;
        this.numbering = numbering;
        this.seqs = seqs;
    }

    public record CustomerInput(
            String name, String nameAr, CustomerType type, String customerClass,
            String crNumber, String vatNumber, String nationalId, String countryCode,
            String currency, Long paymentTermId, BigDecimal creditLimit, boolean creditHold,
            String creditHoldReason, boolean dunningEnabled, String defaultTaxCode,
            Long defaultPriceListId, ZatcaInvoiceKind invoiceKind
    ) {}

    public record CustomerSiteInput(
            String code, String name, long operatingUnitId, String addressLine1,
            String addressLine2, String buildingNumber, String additionalNumber,
            String district, String city, String region, String postalCode,
            String countryCode, boolean isBillTo, boolean isShipTo, boolean isPrimary
    ) {}

    public record CustomerContactInput(
            Long siteId, String name, String title, String email, String phone, boolean isPrimary
    ) {}

    public static boolean isValidVat(String v) {
        return SupplierRules.isValidKsaVat(v);
    }

    public Customer find(long id) {
        return customers.findById(id).orElseThrow(() -> new DomainException("Customer not found."));
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String nextNumber() {
        if (seqs.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("CUS");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, null, LocalDate.now(ZoneOffset.UTC));
    }

    private void apply(Customer c, CustomerInput i) {
        if (i.name() == null || i.name().isBlank()) throw new DomainException("Customer name is required.");
        String vat = clean(i.vatNumber());
        if (vat != null && !isValidVat(vat)) {
            throw new DomainException("VAT number must be 15 digits, starting and ending with 3.");
        }
        CustomerType type = i.type() == null ? CustomerType.Organization : i.type();
        ZatcaInvoiceKind kind = i.invoiceKind() == null ? ZatcaInvoiceKind.Standard : i.invoiceKind();
        if (type == CustomerType.Organization && kind == ZatcaInvoiceKind.Standard && vat == null) {
            throw new DomainException("An organization customer invoiced with Standard (B2B) invoices needs a VAT number.");
        }
        String cur = (i.currency() == null ? "SAR" : i.currency()).trim().toUpperCase(Locale.ROOT);
        if (!currencies.existsById(cur)) throw new DomainException("Unknown currency " + cur + ".");
        if (i.paymentTermId() != null && !terms.existsById(i.paymentTermId())) {
            throw new DomainException("Payment term not found.");
        }
        String tax = clean(i.defaultTaxCode());
        if (tax != null) {
            tax = tax.toUpperCase(Locale.ROOT);
            final String ft = tax;
            TaxCode tc = taxCodes.findByCodeAndIsActiveTrue(ft).orElse(null);
            if (tc == null || tc.getTaxType() != TaxKind.Vat) {
                throw new DomainException("Unknown or inactive VAT code " + ft + ".");
            }
        }
        if (i.creditHold() && clean(i.creditHoldReason()) == null && !c.isCreditHold()) {
            throw new DomainException("Enter a reason for the credit hold.");
        }

        c.setName(i.name().trim());
        c.setNameAr(clean(i.nameAr()));
        c.setType(type);
        c.setCustomerClass(clean(i.customerClass()));
        c.setCrNumber(clean(i.crNumber()));
        c.setVatNumber(vat);
        c.setNationalId(clean(i.nationalId()));
        c.setCountryCode((i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim()).toUpperCase(Locale.ROOT));
        c.setCurrency(cur);
        c.setPaymentTermId(i.paymentTermId());
        c.setCreditLimit(i.creditLimit());
        c.setCreditHold(i.creditHold());
        c.setCreditHoldReason(i.creditHold() ? clean(i.creditHoldReason()) : null);
        c.setDunningEnabled(i.dunningEnabled());
        c.setDefaultTaxCode(tax);
        c.setDefaultPriceListId(i.defaultPriceListId());
        c.setInvoiceKind(kind);
    }

    @Transactional
    public Customer create(CustomerInput i) {
        Customer c = new Customer();
        apply(c, i);
        c.setNumber(nextNumber());
        return customers.save(c);
    }

    @Transactional
    public Customer update(long id, CustomerInput i) {
        Customer c = find(id);
        apply(c, i);
        return customers.save(c);
    }

    @Transactional
    public Customer setActive(long id, boolean active) {
        Customer c = find(id);
        c.setActive(active);
        return customers.save(c);
    }

    @Transactional
    public CustomerSite saveSite(long customerId, CustomerSiteInput i, Long id) {
        find(customerId);
        String country = (i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim()).toUpperCase(Locale.ROOT);
        String building = clean(i.buildingNumber());
        String postal = clean(i.postalCode());
        if ("SA".equals(country)) {
            if (building != null && !FOUR_DIGITS.matcher(building).matches()) {
                throw new DomainException("Building number must be 4 digits.");
            }
            if (postal != null && !FIVE_DIGITS.matcher(postal).matches()) {
                throw new DomainException("Postal code must be 5 digits.");
            }
        }
        if (!i.isBillTo() && !i.isShipTo()) {
            throw new DomainException("A site must be a bill-to site, a ship-to site, or both.");
        }
        OperatingUnit ou = ous.findById(i.operatingUnitId()).filter(OperatingUnit::isActive)
                .orElseThrow(() -> new DomainException("Operating unit not found or inactive."));

        CustomerSite site = id == null ? new CustomerSite()
                : sites.findByIdAndCustomerId(id, customerId).orElseThrow(() -> new DomainException("Site not found."));
        site.setCustomerId(customerId);
        site.setCode(i.code().trim().toUpperCase(Locale.ROOT));
        site.setName(i.name().trim());
        site.setOperatingUnitId(ou.getId());
        site.setAddressLine1(i.addressLine1().trim());
        site.setAddressLine2(clean(i.addressLine2()));
        site.setBuildingNumber(building);
        site.setAdditionalNumber(clean(i.additionalNumber()));
        site.setDistrict(clean(i.district()));
        site.setCity(i.city().trim());
        site.setRegion(clean(i.region()));
        site.setPostalCode(postal);
        site.setCountryCode(country);
        site.setBillTo(i.isBillTo());
        site.setShipTo(i.isShipTo());
        site.setPrimary(i.isPrimary());
        site = sites.saveAndFlush(site);

        if (i.isPrimary()) {
            for (CustomerSite other : sites.findByCustomerIdAndIsPrimaryTrueAndIdNot(customerId, site.getId())) {
                other.setPrimary(false);
                sites.save(other);
            }
        }
        return site;
    }

    @Transactional
    public CustomerSite deactivateSite(long customerId, long siteId) {
        CustomerSite site = sites.findByIdAndCustomerId(siteId, customerId)
                .orElseThrow(() -> new DomainException("Site not found."));
        site.setActive(false);
        site.setPrimary(false);
        return sites.save(site);
    }

    @Transactional
    public CustomerContact saveContact(long customerId, CustomerContactInput i, Long id) {
        find(customerId);
        if (i.siteId() != null && sites.findByIdAndCustomerId(i.siteId(), customerId).isEmpty()) {
            throw new DomainException("Site does not belong to this customer.");
        }
        CustomerContact c = id == null ? new CustomerContact()
                : contacts.findByIdAndCustomerId(id, customerId).orElseThrow(() -> new DomainException("Contact not found."));
        c.setCustomerId(customerId);
        c.setSiteId(i.siteId());
        c.setName(i.name().trim());
        c.setTitle(clean(i.title()));
        c.setEmail(clean(i.email()));
        c.setPhone(clean(i.phone()));
        c.setPrimary(i.isPrimary());
        c = contacts.saveAndFlush(c);

        if (i.isPrimary()) {
            for (CustomerContact other : contacts.findByCustomerIdAndIsPrimaryTrueAndIdNot(customerId, c.getId())) {
                other.setPrimary(false);
                contacts.save(other);
            }
        }
        return c;
    }

    @Transactional
    public CustomerContact deactivateContact(long customerId, long contactId) {
        CustomerContact c = contacts.findByIdAndCustomerId(contactId, customerId)
                .orElseThrow(() -> new DomainException("Contact not found."));
        c.setActive(false);
        c.setPrimary(false);
        return contacts.save(c);
    }
}
