package com.erp.api.modules.cm;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.SupplierRules;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class CmService {
    public static final String SOURCE_MODULE = "CM";

    private final BankRepository banks;
    private final BankAccountRepository bankAccts;
    private final BankStatementRepository statements;
    private final BankStatementLineRepository stmtLines;
    private final BankTransferRepository transfers;
    private final LegalEntityRepository les;
    private final CurrencyRepository currencies;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final CodeCombinationRepository combos;
    private final JournalService journalSvc;
    private final AccessService access;

    public record BankInput(String code, String name, String nameAr, String swiftCode, String countryCode, Boolean isActive) {}
    public record BankAccountInput(String name, long bankId, long legalEntityId, String accountNumber, String iban,
                                   String currency, long cashAccountId, Long clearingAccountId, Long bankChargesAccountId,
                                   String paymentFileFormat, Boolean isActive) {}
    public record TransferInput(long fromBankAccountId, long toBankAccountId, LocalDate date,
                                BigDecimal amount, BigDecimal rate, String reference) {}
    public record StatementSaved(BankStatement statement, List<BankStatementLine> lines, List<String> warnings) {}

    public CmService(
            BankRepository banks, BankAccountRepository bankAccts,
            BankStatementRepository statements, BankStatementLineRepository stmtLines,
            BankTransferRepository transfers, LegalEntityRepository les,
            CurrencyRepository currencies, LedgerRepository ledgers,
            AccountingPeriodRepository periods, CodeCombinationRepository combos,
            JournalService journalSvc, AccessService access
    ) {
        this.banks = banks;
        this.bankAccts = bankAccts;
        this.statements = statements;
        this.stmtLines = stmtLines;
        this.transfers = transfers;
        this.les = les;
        this.currencies = currencies;
        this.ledgers = ledgers;
        this.periods = periods;
        this.combos = combos;
        this.journalSvc = journalSvc;
        this.access = access;
    }

    public Ledger ledgerFor(long legalEntityId, long ccid) {
        CodeCombination cc = combos.findById(ccid).orElseThrow(() -> new DomainException("GL account not found."));
        return ledgers.findAll().stream()
                .filter(l -> Objects.equals(l.getLegalEntityId(), legalEntityId) && Objects.equals(l.getCoaId(), cc.getCoaId()))
                .findFirst()
                .orElseThrow(() -> new DomainException("No ledger of this legal entity uses the account's chart of accounts."));
    }

    public AccountingPeriod periodFor(Ledger ledger, LocalDate date) {
        return periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
    }

    @Transactional
    public Bank saveBank(Long id, BankInput i) {
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        Bank b = id == null ? new Bank() : banks.findById(id).orElseThrow(() -> new DomainException("Bank not found."));
        if (id == null && banks.findByCode(code).isPresent()) throw new DomainException("Bank code already exists.");
        b.setCode(code);
        b.setName(i.name().trim());
        b.setNameAr(i.nameAr());
        b.setSwiftCode(i.swiftCode() == null || i.swiftCode().isBlank() ? null : i.swiftCode().trim().toUpperCase(Locale.ROOT));
        b.setCountryCode(i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT));
        b.setActive(i.isActive() == null || i.isActive());
        return banks.save(b);
    }

    @Transactional
    public BankAccount saveAccount(Long id, BankAccountInput i) {
        BankAccount a = id == null ? new BankAccount()
                : bankAccts.findById(id).orElseThrow(() -> new DomainException("Bank account not found."));
        if (id != null) {
            access.ensure(CmPerm.MANAGE, ScopeType.LegalEntity, a.getLegalEntityId());
            if (a.getLegalEntityId() != i.legalEntityId()) {
                throw new DomainException("A bank account cannot move to another legal entity.");
            }
        }
        access.ensure(CmPerm.MANAGE, ScopeType.LegalEntity, i.legalEntityId());
        Bank bank = banks.findById(i.bankId()).orElseThrow(() -> new DomainException("Bank not found."));
        if (!les.existsById(i.legalEntityId())) throw new DomainException("Legal entity not found.");
        String cur = i.currency().trim().toUpperCase(Locale.ROOT);
        com.erp.api.modules.org.Currency cObj = currencies.findById(cur).orElse(null);
        if (cObj == null || !cObj.isActive()) throw new DomainException("Currency " + cur + " does not exist or is inactive.");
        String fmt = i.paymentFileFormat() == null ? "CSV" : i.paymentFileFormat().trim().toUpperCase(Locale.ROOT);
        if (!"CSV".equals(fmt) && !"SARIE".equals(fmt)) throw new DomainException("Payment file format must be CSV or SARIE.");

        String iban = i.iban() == null || i.iban().isBlank() ? null : SupplierRules.normaliseIban(i.iban());
        if (iban != null) {
            if (!SupplierRules.isValidIban(iban)) {
                throw new DomainException("IBAN is invalid: check digits must pass mod 97.");
            }
            if ("SA".equals(bank.getCountryCode()) && !iban.startsWith("SA")) {
                throw new DomainException("A bank in Saudi Arabia needs a Saudi IBAN (SA...).");
            }
        }

        Set<Long> coaIds = new HashSet<>();
        ledgers.findAll().stream()
                .filter(l -> Objects.equals(l.getLegalEntityId(), i.legalEntityId()) && l.getCoaId() != null)
                .forEach(l -> coaIds.add(l.getCoaId()));
        if (coaIds.isEmpty()) throw new DomainException("The legal entity has no ledger with a chart of accounts.");
        for (Long acctId : new Long[]{i.cashAccountId(), i.clearingAccountId(), i.bankChargesAccountId()}) {
            if (acctId == null) continue;
            CodeCombination cc = combos.findById(acctId).orElse(null);
            if (cc == null || !coaIds.contains(cc.getCoaId()) || !cc.isEnabled() || !cc.isAllowPosting()) {
                throw new DomainException("Account " + acctId + " is not a postable account of the legal entity's chart.");
            }
        }

        a.setBankId(i.bankId());
        a.setLegalEntityId(i.legalEntityId());
        a.setName(i.name().trim());
        a.setAccountNumber(i.accountNumber().trim());
        a.setIban(iban);
        a.setCurrency(cur);
        a.setCashAccountId(i.cashAccountId());
        a.setClearingAccountId(i.clearingAccountId());
        a.setBankChargesAccountId(i.bankChargesAccountId());
        a.setPaymentFileFormat(fmt);
        a.setActive(i.isActive() == null || i.isActive());
        return bankAccts.save(a);
    }

    public List<Map<String, Object>> accountViews(List<BankAccount> accts) {
        Map<Long, String> bNames = new HashMap<>();
        banks.findAll().forEach(b -> bNames.put(b.getId(), b.getName()));
        Set<Long> ccIds = new HashSet<>();
        for (BankAccount a : accts) {
            ccIds.add(a.getCashAccountId());
            if (a.getClearingAccountId() != null) ccIds.add(a.getClearingAccountId());
            if (a.getBankChargesAccountId() != null) ccIds.add(a.getBankChargesAccountId());
        }
        Map<Long, String> codes = new HashMap<>();
        if (!ccIds.isEmpty()) combos.findByIdIn(ccIds).forEach(c -> codes.put(c.getId(), c.getCode()));
        return accts.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("bankId", a.getBankId());
            m.put("bankName", bNames.getOrDefault(a.getBankId(), ""));
            m.put("legalEntityId", a.getLegalEntityId());
            m.put("name", a.getName());
            m.put("accountNumber", a.getAccountNumber());
            m.put("iban", a.getIban());
            m.put("currency", a.getCurrency());
            m.put("cashAccountId", a.getCashAccountId());
            m.put("cashAccountCode", codes.get(a.getCashAccountId()));
            m.put("clearingAccountId", a.getClearingAccountId());
            m.put("clearingAccountCode", a.getClearingAccountId() == null ? null : codes.get(a.getClearingAccountId()));
            m.put("bankChargesAccountId", a.getBankChargesAccountId());
            m.put("bankChargesAccountCode", a.getBankChargesAccountId() == null ? null : codes.get(a.getBankChargesAccountId()));
            m.put("paymentFileFormat", a.getPaymentFileFormat());
            m.put("isActive", a.isActive());
            return m;
        }).toList();
    }

    @Transactional
    public StatementSaved saveStatement(long bankAccountId, String number, LocalDate date,
                                        BigDecimal opening, BigDecimal closing, List<StatementFileHelper.StatementLineInput> lines) {
        BankAccount acct = bankAccts.findById(bankAccountId).orElseThrow(() -> new DomainException("Bank account not found."));
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, acct.getLegalEntityId());
        if (!acct.isActive()) throw new DomainException("The bank account is inactive.");
        String num = number == null ? "" : number.trim();
        if (num.isEmpty()) throw new DomainException("Statement number is required.");
        if (statements.findByBankAccountIdAndStatementNumber(acct.getId(), num).isPresent()) {
            throw new DomainException("Statement number " + num + " already exists for this bank account.");
        }
        for (int n = 0; n < lines.size(); n++) {
            if (lines.get(n).amount().compareTo(BigDecimal.ZERO) == 0) {
                throw new DomainException("Line " + (n + 1) + ": amount must not be zero.");
            }
        }
        LocalDate stmtDate = date != null ? date
                : lines.stream().map(StatementFileHelper.StatementLineInput::transactionDate).max(LocalDate::compareTo)
                .orElseThrow(() -> new DomainException("Statement date is required."));

        List<String> warnings = new ArrayList<>();
        BankStatement prev = statements.findByBankAccountIdOrderByStatementDateDescIdDesc(acct.getId()).stream()
                .filter(s -> s.getStatementDate().isBefore(stmtDate))
                .findFirst().orElse(null);

        BigDecimal op = opening;
        if (op == null) {
            op = prev == null ? BigDecimal.ZERO : prev.getClosingBalance();
            if (prev == null) warnings.add("No previous statement for this account; opening balance defaulted to 0.");
        } else if (prev == null) {
            warnings.add("No previous statement for this account; the opening balance could not be verified.");
        } else if (op.compareTo(prev.getClosingBalance()) != 0) {
            throw new DomainException("Opening balance " + op + " does not equal closing balance " + prev.getClosingBalance() + " of statement " + prev.getStatementNumber() + ".");
        }

        BigDecimal lineSum = lines.stream().map(StatementFileHelper.StatementLineInput::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expected = op.add(lineSum);
        if (closing != null && closing.compareTo(expected) != 0) {
            throw new DomainException("Closing balance " + closing + " does not equal opening plus lines (" + expected + ").");
        }

        BankStatement st = new BankStatement();
        st.setBankAccountId(acct.getId());
        st.setStatementNumber(num);
        st.setStatementDate(stmtDate);
        st.setOpeningBalance(op);
        st.setClosingBalance(expected);
        st.setStatus(StatementStatus.Open);
        statements.saveAndFlush(st);

        List<BankStatementLine> rows = new ArrayList<>();
        int ln = 0;
        for (StatementFileHelper.StatementLineInput l : lines) {
            BankStatementLine r = new BankStatementLine();
            r.setStatementId(st.getId());
            r.setLineNumber(++ln);
            r.setTransactionDate(l.transactionDate());
            r.setAmount(l.amount());
            r.setDescription(l.description());
            r.setReference(l.reference());
            r.setStatus(StatementLineStatus.Unreconciled);
            rows.add(r);
        }
        stmtLines.saveAll(rows);
        return new StatementSaved(st, rows, warnings);
    }

    @Transactional
    public BankTransfer createTransfer(TransferInput i) {
        if (i.fromBankAccountId() == i.toBankAccountId()) throw new DomainException("From and to accounts must differ.");
        BankAccount from = bankAccts.findById(i.fromBankAccountId()).orElseThrow(() -> new DomainException("From account not found."));
        BankAccount to = bankAccts.findById(i.toBankAccountId()).orElseThrow(() -> new DomainException("To account not found."));
        if (from.getLegalEntityId() != to.getLegalEntityId()) throw new DomainException("Transfers must stay within one legal entity.");
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, from.getLegalEntityId());
        if (!from.isActive() || !to.isActive()) throw new DomainException("Both bank accounts must be active.");

        Ledger ledger = ledgerFor(from.getLegalEntityId(), from.getCashAccountId());
        Ledger toLedger = ledgerFor(to.getLegalEntityId(), to.getCashAccountId());
        if (!Objects.equals(toLedger.getId(), ledger.getId())) throw new DomainException("Both accounts must post to the same ledger.");
        AccountingPeriod period = periodFor(ledger, i.date());

        boolean needsRate = !from.getCurrency().equals(ledger.getCurrency()) || !to.getCurrency().equals(ledger.getCurrency());
        if (needsRate && i.rate() == null) {
            throw new DomainException("A rate is required: " + ledger.getCurrency() + " units per 1 " + from.getCurrency() + ".");
        }
        BigDecimal rate = needsRate ? i.rate() : BigDecimal.ONE;
        BigDecimal functional = i.amount().multiply(rate).setScale(2, RoundingMode.HALF_UP);
        if (functional.compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Transfer amount is too small after conversion.");

        BankTransfer t = new BankTransfer();
        t.setLegalEntityId(from.getLegalEntityId());
        t.setFromBankAccountId(from.getId());
        t.setToBankAccountId(to.getId());
        t.setDate(i.date());
        t.setAmount(i.amount());
        t.setFromCurrency(from.getCurrency());
        t.setToCurrency(to.getCurrency());
        t.setRate(rate);
        t.setFunctionalAmount(functional);
        t.setReference(i.reference());
        transfers.saveAndFlush(t);
        t.setNumber("BT-" + t.getId());

        Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "Bank transfer " + from.getName() + " to " + to.getName(), i.reference(),
                JournalSources.MANUAL, null, period.getId(), i.date(), ledger.getCurrency(), null, null, false,
                List.of(
                        new JournalService.JournalLineInput(to.getCashAccountId(), functional, BigDecimal.ZERO, "Transfer in: " + to.getName(), t.getNumber()),
                        new JournalService.JournalLineInput(from.getCashAccountId(), BigDecimal.ZERO, functional, "Transfer out: " + from.getName(), t.getNumber())
                ),
                SOURCE_MODULE, t.getNumber()
        ));
        t.setGlJournalId(j.getId());
        return transfers.save(t);
    }

    public List<Map<String, Object>> listTransfers(long legalEntityId) {
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, legalEntityId);
        Map<Long, String> acctNames = new HashMap<>();
        bankAccts.findByLegalEntityIdOrderByNameAsc(legalEntityId).forEach(a -> acctNames.put(a.getId(), a.getName()));
        return transfers.findByLegalEntityIdOrderByDateDescIdDesc(legalEntityId).stream().limit(500).map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("number", t.getNumber());
            m.put("legalEntityId", t.getLegalEntityId());
            m.put("fromBankAccountId", t.getFromBankAccountId());
            m.put("fromBankAccountName", acctNames.get(t.getFromBankAccountId()));
            m.put("toBankAccountId", t.getToBankAccountId());
            m.put("toBankAccountName", acctNames.get(t.getToBankAccountId()));
            m.put("date", t.getDate());
            m.put("amount", t.getAmount());
            m.put("fromCurrency", t.getFromCurrency());
            m.put("toCurrency", t.getToCurrency());
            m.put("rate", t.getRate());
            m.put("functionalAmount", t.getFunctionalAmount());
            m.put("reference", t.getReference());
            m.put("glJournalId", t.getGlJournalId());
            return m;
        }).toList();
    }
}
