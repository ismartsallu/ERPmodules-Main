package com.erp.api.modules.zatca;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Service
public class ZatcaApiClient {
    private final Environment envConfig;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public ZatcaApiClient(Environment envConfig, ObjectMapper mapper) {
        this.envConfig = envConfig;
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();
    }

    public record ZatcaResponse(int status, String body, ObjectMapper mapper) {
        public boolean ok() { return status == 200 || status == 202; }

        public JsonNode json() {
            try { return mapper.readTree(body); }
            catch (Exception e) { return null; }
        }

        public String str(String name) {
            JsonNode j = json();
            if (j == null || !j.isObject() || !j.has(name)) return null;
            JsonNode v = j.get(name);
            return v.isTextual() ? v.asText() : v.toString();
        }

        public String messages(String kind) {
            JsonNode j = json();
            if (j == null || !j.isObject()) return null;
            JsonNode vr = j.get("validationResults");
            if (vr == null || !vr.isObject()) return null;
            JsonNode arr = vr.get(kind);
            if (arr != null && arr.isArray() && !arr.isEmpty()) return arr.toString();
            return null;
        }
    }

    public String baseUrl(ZatcaEnvironment env) {
        String custom = envConfig.getProperty("erp.zatca.base-url." + env.name().toLowerCase());
        if (custom != null && !custom.isBlank()) return custom.replaceAll("/+$", "");
        return switch (env) {
            case Sandbox -> "https://gw-fatoora.zatca.gov.sa/e-invoicing/developer-portal";
            case Simulation -> "https://gw-fatoora.zatca.gov.sa/e-invoicing/simulation";
            case Production -> "https://gw-fatoora.zatca.gov.sa/e-invoicing/core";
        };
    }

    private ZatcaResponse post(ZatcaEnvironment env, String path, Object body, String token, String secret, Map<String, String> extraHeaders) {
        try {
            String json = mapper.writeValueAsString(body);
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl(env) + path))
                    .timeout(Duration.ofSeconds(60))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .header("Accept-Version", "V2")
                    .header("Accept-Language", "en")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            if (token != null) {
                String auth = Base64.getEncoder().encodeToString((token + ":" + (secret == null ? "" : secret)).getBytes(StandardCharsets.UTF_8));
                req.header(HttpHeaders.AUTHORIZATION, "Basic " + auth);
            }
            if (extraHeaders != null) extraHeaders.forEach(req::header);
            HttpResponse<String> res = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new ZatcaResponse(res.statusCode(), res.body() == null ? "" : res.body(), mapper);
        } catch (Exception e) {
            return new ZatcaResponse(0, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), mapper);
        }
    }

    public ZatcaResponse complianceCsid(ZatcaEnvironment env, String csrPem, String otp) {
        String csrB64 = Base64.getEncoder().encodeToString(csrPem.getBytes(StandardCharsets.UTF_8));
        return post(env, "/compliance", Map.of("csr", csrB64), null, null, Map.of("OTP", otp));
    }

    public ZatcaResponse complianceInvoice(ZatcaEnvironment env, String token, String secret, String hash, String uuid, String xml) {
        return post(env, "/compliance/invoices", invoiceBody(hash, uuid, xml), token, secret, null);
    }

    public ZatcaResponse productionCsid(ZatcaEnvironment env, String token, String secret, String complianceRequestId) {
        return post(env, "/production/csids", Map.of("compliance_request_id", complianceRequestId), token, secret, null);
    }

    public ZatcaResponse clear(ZatcaEnvironment env, String token, String secret, String hash, String uuid, String xml) {
        return post(env, "/invoices/clearance/single", invoiceBody(hash, uuid, xml), token, secret, Map.of("Clearance-Status", "1"));
    }

    public ZatcaResponse report(ZatcaEnvironment env, String token, String secret, String hash, String uuid, String xml) {
        return post(env, "/invoices/reporting/single", invoiceBody(hash, uuid, xml), token, secret, Map.of("Clearance-Status", "0"));
    }

    private static Map<String, String> invoiceBody(String hash, String uuid, String xml) {
        String xmlB64 = Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
        return Map.of("invoiceHash", hash, "uuid", uuid, "invoice", xmlB64);
    }
}
