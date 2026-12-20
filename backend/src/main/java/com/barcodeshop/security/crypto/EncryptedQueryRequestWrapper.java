package com.barcodeshop.security.crypto;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Exposes decrypted query string parameters from the X-Encrypted-Query header as normal servlet parameters.
 */
public class EncryptedQueryRequestWrapper extends HttpServletRequestWrapper {

    private final Map<String, String[]> decryptedParams;
    private final String decryptedQueryString;

    public EncryptedQueryRequestWrapper(HttpServletRequest request, String queryString) {
        super(request);
        this.decryptedQueryString = queryString == null ? "" : queryString;
        this.decryptedParams = parseQueryString(this.decryptedQueryString);
    }

    @Override
    public String getQueryString() {
        return decryptedQueryString;
    }

    @Override
    public String getParameter(String name) {
        String[] values = decryptedParams.get(name);
        return (values != null && values.length > 0) ? values[0] : null;
    }

    @Override
    public Map<String, String[]> getParameterMap() {
        return Collections.unmodifiableMap(decryptedParams);
    }

    @Override
    public Enumeration<String> getParameterNames() {
        return Collections.enumeration(decryptedParams.keySet());
    }

    @Override
    public String[] getParameterValues(String name) {
        String[] values = decryptedParams.get(name);
        return values == null ? null : Arrays.copyOf(values, values.length);
    }

    private static Map<String, String[]> parseQueryString(String qs) {
        Map<String, List<String>> temp = new LinkedHashMap<>();
        if (qs == null || qs.isBlank()) {
            return Collections.emptyMap();
        }
        String cleaned = qs.startsWith("?") ? qs.substring(1) : qs;
        for (String pair : cleaned.split("&")) {
            if (pair.isEmpty()) continue;
            int idx = pair.indexOf('=');
            String rawKey = idx >= 0 ? pair.substring(0, idx) : pair;
            String rawVal = idx >= 0 ? pair.substring(idx + 1) : "";
            String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
            String val = URLDecoder.decode(rawVal, StandardCharsets.UTF_8);
            temp.computeIfAbsent(key, k -> new ArrayList<>()).add(val);
        }
        Map<String, String[]> result = new LinkedHashMap<>();
        temp.forEach((k, v) -> result.put(k, v.toArray(new String[0])));
        return result;
    }
}
