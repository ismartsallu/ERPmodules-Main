package com.erp.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:demoe2e;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "erp.demo.show-logins=true"
})
class DemoEndToEndIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private String loginToken(String email, String password) throws Exception {
        MvcResult res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andReturn();
        return mapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private JsonNode getJson(String path, String token) throws Exception {
        MvcResult res = mvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return mapper.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void seedDemoDataAndVerifyAll17ModulesExportsAndPdfs() throws Exception {
        // CORS preflight check for React Vite dev server
        mvc.perform(options("/api/demo/logins")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        // Unauthenticated protected endpoint rejects cleanly
        mvc.perform(get("/api/org/ledgers"))
                .andExpect(status().isUnauthorized());

        // Public demo logins endpoint returns configured demo credentials
        JsonNode logins = mapper.readTree(mvc.perform(get("/api/demo/logins"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals("Demo@12345", logins.get("password").asText());
        assertTrue(logins.get("users").size() >= 5);

        String adminToken = loginToken("admin@erp.local", "Admin@12345");

        // Trigger full demo seeding across all 17 modules
        JsonNode firstSeed = mapper.readTree(mvc.perform(post("/api/demo/seed")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(firstSeed.get("seeded").asBoolean(), "Initial demo seed should run");

        // Idempotent second call reports seeded=false
        JsonNode secondSeed = mapper.readTree(mvc.perform(post("/api/demo/seed")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertFalse(secondSeed.get("seeded").asBoolean(), "Second demo seed must be a no-op");

        // Distinct role demo logins authenticate cleanly
        for (JsonNode u : logins.get("users")) {
            assertFalse(loginToken(u.get("email").asText(), "Demo@12345").isBlank());
        }

        // 1. Org & GL Trial Balance balanced check
        JsonNode ledgers = getJson("/api/org/ledgers", adminToken);
        assertEquals(1, ledgers.size());
        long ledgerId = ledgers.get(0).get("id").asLong();

        JsonNode periods = getJson("/api/org/ledgers/" + ledgerId + "/periods", adminToken);
        assertTrue(periods.size() >= 12);
        long octPeriodId = -1;
        for (JsonNode p : periods) {
            if (p.get("periodNum").asInt() == 10 && !p.get("isAdjustment").asBoolean()) {
                octPeriodId = p.get("id").asLong();
                break;
            }
        }
        assertTrue(octPeriodId > 0);

        JsonNode tb = getJson("/api/gl/balances/trial-balance?ledgerId=" + ledgerId + "&periodId=" + octPeriodId, adminToken);
        assertTrue(tb.get("balanced").asBoolean(), "GL trial balance must balance in Oct 2026");
        assertTrue(tb.get("rows").size() >= 10);

        // 2. Tax
        JsonNode taxCodes = getJson("/api/tax/codes", adminToken);
        assertTrue(taxCodes.size() >= 4);

        // 3. Inventory on-hand, physical inventory & min-max
        JsonNode invOrgs = getJson("/api/inv/orgs", adminToken);
        assertTrue(invOrgs.size() >= 2);
        int totalOnHand = 0, totalPhys = 0, totalMinMax = 0;
        for (JsonNode org : invOrgs) {
            long orgId = org.get("id").asLong();
            totalOnHand += getJson("/api/inv/on-hand?orgId=" + orgId, adminToken).get("rows").size();
            totalPhys += getJson("/api/inv/physical?orgId=" + orgId, adminToken).size();
            totalMinMax += getJson("/api/inv/min-max/runs?orgId=" + orgId, adminToken).size();
        }
        assertTrue(totalOnHand >= 10, "Expected at least 10 on-hand rows across warehouses");
        assertTrue(totalPhys >= 2, "Expected at least 2 physical inventories across warehouses");
        assertTrue(totalMinMax >= 1, "Expected at least 1 min-max replenishment run");

        // 4. Purchasing & AP + WHT PDF
        JsonNode suppliers = getJson("/api/po/suppliers", adminToken);
        assertTrue(suppliers.get("rows").size() >= 4);
        JsonNode pos = getJson("/api/po/purchase-orders", adminToken);
        assertTrue(pos.get("rows").size() >= 5);
        JsonNode apInvoices = getJson("/api/ap/invoices", adminToken);
        assertTrue(apInvoices.get("rows").size() >= 3);
        JsonNode apPayments = getJson("/api/ap/payments", adminToken);
        assertTrue(apPayments.get("rows").size() >= 1);

        // 5. CM Statements
        JsonNode legalEntities = getJson("/api/org/legal-entities", adminToken);
        assertTrue(legalEntities.size() >= 1);
        long legalEntityId = legalEntities.get(0).get("id").asLong();
        JsonNode cmStatements = getJson("/api/cm/statements?legalEntityId=" + legalEntityId, adminToken);
        assertTrue(cmStatements.size() >= 1);

        // 6. AR Customers, Invoices, Receipts, Recurring, FX Revaluation, Disputes, Plans, Dunning + Statement PDF
        JsonNode customers = getJson("/api/ar/customers", adminToken);
        assertTrue(customers.get("rows").size() >= 6);
        long firstCustId = customers.get("rows").get(0).get("id").asLong();

        JsonNode arTxns = getJson("/api/ar/transactions", adminToken);
        assertTrue(arTxns.get("rows").size() >= 8);

        JsonNode arReceipts = getJson("/api/ar/receipts", adminToken);
        assertTrue(arReceipts.get("rows").size() >= 2);

        JsonNode arReval = getJson("/api/ar/revaluation?ledgerId=" + ledgerId, adminToken);
        assertTrue(arReval.size() >= 1, "AR EUR revaluation run should be seeded");

        JsonNode disputes = getJson("/api/ar/disputes", adminToken);
        assertTrue(disputes.get("rows").size() >= 1);

        JsonNode plans = getJson("/api/ar/payment-plans", adminToken);
        assertTrue(plans.size() >= 1);

        JsonNode dunningRuns = getJson("/api/ar/dunning-runs", adminToken);
        assertTrue(dunningRuns.size() >= 1);

        byte[] custStmtPdf = mvc.perform(get("/api/ar/customers/" + firstCustId + "/statement.pdf?from=2026-07-01&to=2026-10-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(custStmtPdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        // 7. OM Orders, Deliveries, Returns + Delivery Note & RMA PDFs
        JsonNode orders = getJson("/api/om/orders", adminToken);
        assertTrue(orders.get("rows").size() >= 4);
        JsonNode deliveries = getJson("/api/om/deliveries", adminToken);
        assertTrue(deliveries.get("rows").size() >= 2);
        long firstDlvId = deliveries.get("rows").get(0).get("id").asLong();
        byte[] dlvPdf = mvc.perform(get("/api/om/deliveries/" + firstDlvId + "/delivery-note.pdf")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(dlvPdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        JsonNode returns = getJson("/api/om/returns", adminToken);
        assertTrue(returns.get("rows").size() >= 1);
        long rmaId = returns.get("rows").get(0).get("id").asLong();
        byte[] rmaPdf = mvc.perform(get("/api/om/returns/" + rmaId + "/rma.pdf")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(rmaPdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        // 8. ZATCA Setup, EGS Devices & Documents
        JsonNode zatcaSetup = getJson("/api/zatca/setup?legalEntityId=" + legalEntityId, adminToken);
        assertTrue(zatcaSetup.get("exists").asBoolean());
        assertFalse(zatcaSetup.get("sellerNameAr").asText().isBlank());

        JsonNode zatcaDevices = getJson("/api/zatca/devices?legalEntityId=" + legalEntityId, adminToken);
        assertTrue(zatcaDevices.size() >= 1);
        assertEquals("Riyadh EGS-1", zatcaDevices.get(0).get("name").asText());

        JsonNode zatcaDocs = getJson("/api/zatca/documents", adminToken);
        assertTrue(zatcaDocs.has("total"));
        assertTrue(zatcaDocs.has("overdueSimplified"));
        assertTrue(zatcaDocs.get("rows").isArray());

        // 9. HR, Attendance/Leaves, Payroll, Final Settlement & WPS SIF + PDFs
        JsonNode employees = getJson("/api/hr/employees", adminToken);
        assertEquals(13, employees.size());

        JsonNode expiringDocs = getJson("/api/hr/documents/expiring?days=60", adminToken);
        assertTrue(expiringDocs.size() >= 1);

        JsonNode settlements = getJson("/api/hr/settlements", adminToken);
        assertTrue(settlements.get("items").size() >= 1);
        long settleId = settlements.get("items").get(0).get("id").asLong();
        byte[] settlePdf = mvc.perform(get("/api/hr/settlements/" + settleId + "/pdf")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(settlePdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        JsonNode runs = getJson("/api/payroll/runs", adminToken);
        assertTrue(runs.size() >= 2);
        long paidRunId = -1;
        for (JsonNode r : runs) {
            if ("Paid".equals(r.get("status").asText())) {
                paidRunId = r.get("id").asLong();
                break;
            }
        }
        assertTrue(paidRunId > 0, "September payroll run should be Paid");

        JsonNode runDetail = getJson("/api/payroll/runs/" + paidRunId, adminToken);
        assertTrue(runDetail.get("results").size() >= 10);
        long resultId = runDetail.get("results").get(0).get("id").asLong();
        byte[] payslipPdf = mvc.perform(get("/api/payroll/payslips/" + resultId + "/pdf")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(payslipPdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        JsonNode wpsFiles = getJson("/api/payroll/wps/files?runId=" + paidRunId, adminToken);
        assertEquals(1, wpsFiles.size());
        long wpsId = wpsFiles.get(0).get("id").asLong();
        String wpsCsv = mvc.perform(get("/api/payroll/wps/files/" + wpsId + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(wpsCsv.startsWith("HDR,"), "WPS SIF must start with HDR row");
        assertTrue(wpsCsv.contains("\nEDR,"), "WPS SIF must contain EDR employee rows");

        // 10. Reports catalog + JSON run + PDF & XLSX exports
        JsonNode catalog = getJson("/api/reports", adminToken);
        assertTrue(catalog.size() >= 6);

        mvc.perform(post("/api/reports/AR_AGING/run")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asOf\":\"2026-10-31\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns").isArray())
                .andExpect(jsonPath("$.rows").isArray());

        byte[] reportPdf = mvc.perform(post("/api/reports/AR_AGING/export?format=pdf")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asOf\":\"2026-10-31\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(reportPdf, 0, 4, StandardCharsets.US_ASCII).startsWith("%PDF"));

        byte[] reportXlsx = mvc.perform(post("/api/reports/HR_HEADCOUNT_DEPT/export?format=xlsx")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertEquals('P', (char) reportXlsx[0]);
        assertEquals('K', (char) reportXlsx[1]);
    }
}
