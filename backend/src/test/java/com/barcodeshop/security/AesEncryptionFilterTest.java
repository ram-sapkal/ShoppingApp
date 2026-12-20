package com.barcodeshop.security;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.security.crypto.AesEncryptionFilter;
import com.barcodeshop.security.crypto.AesGcmService;
import com.barcodeshop.security.crypto.EncryptedEnvelope;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AesEncryptionFilterTest {

    private AesGcmService aesGcmService;
    private AesEncryptionFilter filter;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        AppSecurityProperties props = new AppSecurityProperties();
        props.getAes().setKeyId("v1");
        props.getAes().setKeyBase64(Base64.getEncoder().encodeToString(key));
        aesGcmService = new AesGcmService(props);
        filter = new AesEncryptionFilter(aesGcmService, mapper, props);
    }

    @Test
    void rejectsPlaintextPostAndReturnsEncryptedError() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req.setContentType(MediaType.APPLICATION_JSON_VALUE);
        req.setContent("{\"email\":\"plain@example.com\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, (r, s) -> fail("Filter chain must NOT execute for plaintext request"));

        assertEquals(400, res.getStatus());
        EncryptedEnvelope resEnv = mapper.readValue(res.getContentAsByteArray(), EncryptedEnvelope.class);
        String decryptedError = new String(
                aesGcmService.decryptResponse("POST", "/api/v1/auth/login", 400, resEnv),
                StandardCharsets.UTF_8);
        assertTrue(decryptedError.contains("INVALID_ENCRYPTED_PAYLOAD"));
    }

    @Test
    void rejectsPlaintextQueryParamsAndReturnsEncryptedError() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/catalog/products");
        req.setQueryString("q=nike");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, (r, s) -> fail("Filter chain must NOT execute for unencrypted query params"));

        assertEquals(400, res.getStatus());
        EncryptedEnvelope resEnv = mapper.readValue(res.getContentAsByteArray(), EncryptedEnvelope.class);
        String decryptedError = new String(
                aesGcmService.decryptResponse("GET", "/api/v1/catalog/products", 400, resEnv),
                StandardCharsets.UTF_8);
        assertTrue(decryptedError.contains("UNENCRYPTED_QUERY_REJECTED"));
    }

    @Test
    void decryptsValidEncryptedPostAndEncryptsResponse() throws Exception {
        String plainReq = "{\"barcode\":\"123456\"}";
        EncryptedEnvelope env = aesGcmService.encryptForRequest(
                "POST", "/api/v1/admin/products", plainReq.getBytes(StandardCharsets.UTF_8));

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/admin/products");
        req.setContentType(MediaType.APPLICATION_JSON_VALUE);
        req.setContent(mapper.writeValueAsBytes(env));
        MockHttpServletResponse res = new MockHttpServletResponse();

        AtomicReference<String> seenBody = new AtomicReference<>();
        FilterChain chain = (r, s) -> {
            seenBody.set(new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            jakarta.servlet.http.HttpServletResponse resp = (jakarta.servlet.http.HttpServletResponse) s;
            resp.setStatus(201);
            resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
            resp.getOutputStream().write("{\"created\":true}".getBytes(StandardCharsets.UTF_8));
        };

        filter.doFilter(req, res, chain);

        assertEquals(plainReq, seenBody.get());
        assertEquals(201, res.getStatus());
        assertFalse(res.getContentAsString().contains("created"), "Response must NOT contain plaintext");
        EncryptedEnvelope resEnv = mapper.readValue(res.getContentAsByteArray(), EncryptedEnvelope.class);
        String decryptedRes = new String(
                aesGcmService.decryptResponse("POST", "/api/v1/admin/products", 201, resEnv),
                StandardCharsets.UTF_8);
        assertEquals("{\"created\":true}", decryptedRes);
    }

    @Test
    void decryptsEncryptedQueryHeaderForGetRequests() throws Exception {
        EncryptedEnvelope qEnv = aesGcmService.encryptForRequest(
                "GET", "/api/v1/catalog/products", "q=shoes&page=2".getBytes(StandardCharsets.UTF_8));
        String headerVal = Base64.getEncoder().encodeToString(mapper.writeValueAsBytes(qEnv));

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/catalog/products");
        req.addHeader(AesEncryptionFilter.ENCRYPTED_QUERY_HEADER, headerVal);
        MockHttpServletResponse res = new MockHttpServletResponse();

        AtomicReference<String> qParam = new AtomicReference<>();
        AtomicReference<String> pageParam = new AtomicReference<>();
        FilterChain chain = (r, s) -> {
            qParam.set(r.getParameter("q"));
            pageParam.set(r.getParameter("page"));
            jakarta.servlet.http.HttpServletResponse resp = (jakarta.servlet.http.HttpServletResponse) s;
            resp.setStatus(200);
            resp.getOutputStream().write("{\"items\":[]}".getBytes(StandardCharsets.UTF_8));
        };

        filter.doFilter(req, res, chain);

        assertEquals("shoes", qParam.get());
        assertEquals("2", pageParam.get());
        EncryptedEnvelope resEnv = mapper.readValue(res.getContentAsByteArray(), EncryptedEnvelope.class);
        String decrypted = new String(
                aesGcmService.decryptResponse("GET", "/api/v1/catalog/products", 200, resEnv),
                StandardCharsets.UTF_8);
        assertEquals("{\"items\":[]}", decrypted);
    }
}
