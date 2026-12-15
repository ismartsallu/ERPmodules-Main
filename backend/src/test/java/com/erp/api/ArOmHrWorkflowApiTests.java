package com.erp.api;

import com.erp.api.modules.demo.DemoSeeder;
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

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:arworkflow;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class ArOmHrWorkflowApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private DemoSeeder seeder;

    private String login(String email, String password) throws Exception {
        MvcResult res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return mapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void enforcesRbacAndExecutesArValidationOmQuoteToCashAndHrSelfService() throws Exception {
        seeder.run();

        String adminToken = login("admin@erp.local", "Admin@12345");
        String buyerToken = login("buyer@demo.local", "Demo@12345");
        String hrToken = login("hr@demo.local", "Demo@12345");

        // Buyer cannot approve payroll or create GL journals
        mvc.perform(get("/api/payroll/wps/runs").header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/ar/customers").header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());

        // Customer validation rejects B2B org with malformed KSA VAT number
        mvc.perform(post("/api/ar/customers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "name", "Invalid VAT Co",
                                "type", "Organization",
                                "countryCode", "SA",
                                "currency", "SAR",
                                "vatNumber", "12345",
                                "dunningEnabled", true,
                                "invoiceKind", "Standard"
                        ))))
                .andExpect(status().isBadRequest());

        // OM quote-to-cash: convert the demo quote -> book -> pick-release -> pick-confirm -> ship & invoice
        JsonNode quotes = mapper.readTree(mvc.perform(get("/api/om/orders?status=Quote")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(quotes.get("rows").size() >= 1);
        long quoteId = quotes.get("rows").get(0).get("id").asLong();

        JsonNode converted = mapper.readTree(mvc.perform(post("/api/om/orders/" + quoteId + "/convert")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        long soId = converted.get("id").asLong();
        assertEquals("Draft", converted.get("status").asText());

        mvc.perform(post("/api/om/orders/" + soId + "/book")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        JsonNode released = mapper.readTree(mvc.perform(post("/api/om/pick-release")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("orderId", soId))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertFalse(released.get("deliveries").isEmpty());
        long dlvId = released.get("deliveries").get(0).get("id").asLong();

        mvc.perform(post("/api/om/deliveries/" + dlvId + "/pick-confirm")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        JsonNode shipped = mapper.readTree(mvc.perform(post("/api/om/deliveries/" + dlvId + "/ship")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "shipDate", "2026-10-25",
                                "carrier", "DHL KSA",
                                "waybill", "WB-TEST-991"
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(shipped.get("invoiceId").asLong() > 0, "Shipping in open Oct period should auto-create AR invoice");

        // HR Officer can clock in & query self profile and payslips
        JsonNode profile = mapper.readTree(mvc.perform(get("/api/hr/self/profile")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals("EMP-010", profile.get("employee").get("employeeNumber").asText());

        mvc.perform(post("/api/hr/self/clock")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("direction", "In"))))
                .andExpect(status().isOk());

        JsonNode myPayslips = mapper.readTree(mvc.perform(get("/api/payroll/self/payslips")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, myPayslips.size());

        // Super Admin user permissions check returns wildcard ALL_PERMISSIONS grant via /api/platform/me
        JsonNode me = mapper.readTree(mvc.perform(get("/api/platform/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(me.get("grants").isArray());
        assertEquals(1, me.get("grants").size());
        assertEquals("ALL_PERMISSIONS", me.get("grants").get(0).get("permissionCode").asText());

        // Scoped role (HR Officer) returns granular grants via /api/platform/me
        JsonNode hrMe = mapper.readTree(mvc.perform(get("/api/platform/me")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(hrMe.get("grants").isArray());
        assertTrue(hrMe.get("grants").size() > 5);
    }
}
