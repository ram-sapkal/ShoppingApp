package com.barcodeshop.security;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.exception.ApiException;
import com.barcodeshop.security.crypto.AesGcmService;
import com.barcodeshop.security.crypto.EncryptedEnvelope;
import com.barcodeshop.security.crypto.LocalCryptoDebugController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocalCryptoDebugControllerTest {

    private AesGcmService aesGcmService;
    private LocalCryptoDebugController controller;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        AppSecurityProperties props = new AppSecurityProperties();
        props.getAes().setKeyId("v1");
        props.getAes().setKeyBase64(Base64.getEncoder().encodeToString(key));
        aesGcmService = new AesGcmService(props);
        controller = new LocalCryptoDebugController(aesGcmService, mapper);
    }

    @Test
    void encryptsRequestAndQueryAndDecryptsResponseOnLoopback() throws Exception {
        MockHttpServletRequest loopback = new MockHttpServletRequest();
        loopback.setRemoteAddr("127.0.0.1");

        JsonNode payload = mapper.readTree("{\"email\":\"admin@shop.local\",\"password\":\"secret\"}");
        EncryptedEnvelope reqEnv = controller.encryptBody(
                new LocalCryptoDebugController.EncryptRequest("POST", "/api/v1/auth/login", payload),
                loopback).getBody();
        assertNotNull(reqEnv);
        String decryptedReq = new String(aesGcmService.decryptRequest("POST", "/api/v1/auth/login", reqEnv));
        assertTrue(decryptedReq.contains("admin@shop.local"));

        Map<String, String> qMap = controller.encryptQuery(
                new LocalCryptoDebugController.EncryptQueryRequest("GET", "/api/v1/catalog/products", "q=nike&page=1"),
                loopback).getBody();
        assertNotNull(qMap);
        assertEquals("X-Encrypted-Query", qMap.get("headerName"));
        EncryptedEnvelope qEnv = mapper.readValue(Base64.getDecoder().decode(qMap.get("headerValue")), EncryptedEnvelope.class);
        assertEquals("q=nike&page=1", new String(aesGcmService.decryptRequest("GET", "/api/v1/catalog/products", qEnv)));

        EncryptedEnvelope resEnv = aesGcmService.encryptForResponse(
                "POST", "/api/v1/auth/login", 200, "{\"ok\":true}".getBytes());
        Object decryptedRes = controller.decryptResponse(
                new LocalCryptoDebugController.DecryptResponseRequest("POST", "/api/v1/auth/login", 200, resEnv),
                loopback).getBody();
        assertInstanceOf(JsonNode.class, decryptedRes);
        assertTrue(((JsonNode) decryptedRes).get("ok").asBoolean());
    }

    @Test
    void rejectsNonLoopbackIp() throws Exception {
        MockHttpServletRequest remote = new MockHttpServletRequest();
        remote.setRemoteAddr("192.168.1.50");
        JsonNode payload = mapper.readTree("{\"a\":1}");

        ApiException ex = assertThrows(ApiException.class, () ->
                controller.encryptBody(
                        new LocalCryptoDebugController.EncryptRequest("POST", "/api/v1/auth/login", payload),
                        remote));
        assertEquals(403, ex.getStatus().value());
    }
}
