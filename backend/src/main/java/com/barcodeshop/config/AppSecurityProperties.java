package com.barcodeshop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.security")
public class AppSecurityProperties {

    private Aes aes = new Aes();
    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private RateLimit rateLimit = new RateLimit();
    private Auth auth = new Auth();
    private Image image = new Image();
    private BootstrapAdmin bootstrapAdmin = new BootstrapAdmin();

    public Aes getAes() { return aes; }
    public void setAes(Aes aes) { this.aes = aes; }
    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }
    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }
    public RateLimit getRateLimit() { return rateLimit; }
    public void setRateLimit(RateLimit rateLimit) { this.rateLimit = rateLimit; }
    public Auth getAuth() { return auth; }
    public void setAuth(Auth auth) { this.auth = auth; }
    public Image getImage() { return image; }
    public void setImage(Image image) { this.image = image; }
    public BootstrapAdmin getBootstrapAdmin() { return bootstrapAdmin; }
    public void setBootstrapAdmin(BootstrapAdmin bootstrapAdmin) { this.bootstrapAdmin = bootstrapAdmin; }

    public static class Aes {
        private String keyId = "v1";
        private String keyBase64 = "";
        private String previousKeys = "";
        private long maxClockSkewSeconds = 300;
        private int maxEncryptedBodyBytes = 6 * 1024 * 1024;
        private long nonceCacheMaxSize = 100_000;

        public String getKeyId() { return keyId; }
        public void setKeyId(String keyId) { this.keyId = keyId; }
        public String getKeyBase64() { return keyBase64; }
        public void setKeyBase64(String keyBase64) { this.keyBase64 = keyBase64; }
        public String getPreviousKeys() { return previousKeys; }
        public void setPreviousKeys(String previousKeys) { this.previousKeys = previousKeys; }
        public long getMaxClockSkewSeconds() { return maxClockSkewSeconds; }
        public void setMaxClockSkewSeconds(long maxClockSkewSeconds) { this.maxClockSkewSeconds = maxClockSkewSeconds; }
        public int getMaxEncryptedBodyBytes() { return maxEncryptedBodyBytes; }
        public void setMaxEncryptedBodyBytes(int maxEncryptedBodyBytes) { this.maxEncryptedBodyBytes = maxEncryptedBodyBytes; }
        public long getNonceCacheMaxSize() { return nonceCacheMaxSize; }
        public void setNonceCacheMaxSize(long nonceCacheMaxSize) { this.nonceCacheMaxSize = nonceCacheMaxSize; }
    }

    public static class Jwt {
        private String secretBase64 = "";
        private String issuer = "barcode-shop-api";
        private String audience = "barcode-shop-clients";
        private long accessTokenMinutes = 15;
        private long refreshTokenDays = 7;

        public String getSecretBase64() { return secretBase64; }
        public void setSecretBase64(String secretBase64) { this.secretBase64 = secretBase64; }
        public String getIssuer() { return issuer; }
        public void setIssuer(String issuer) { this.issuer = issuer; }
        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
        public long getAccessTokenMinutes() { return accessTokenMinutes; }
        public void setAccessTokenMinutes(long accessTokenMinutes) { this.accessTokenMinutes = accessTokenMinutes; }
        public long getRefreshTokenDays() { return refreshTokenDays; }
        public void setRefreshTokenDays(long refreshTokenDays) { this.refreshTokenDays = refreshTokenDays; }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(String allowedOrigins) { this.allowedOrigins = allowedOrigins; }

        public List<String> getAllowedOriginList() {
            return List.of(allowedOrigins.split(",")).stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }

    public static class RateLimit {
        private int generalPerMinute = 120;
        private int authPerMinute = 10;
        private int uploadPerMinute = 20;
        private long maxTrackedClients = 50_000;

        public int getGeneralPerMinute() { return generalPerMinute; }
        public void setGeneralPerMinute(int generalPerMinute) { this.generalPerMinute = generalPerMinute; }
        public int getAuthPerMinute() { return authPerMinute; }
        public void setAuthPerMinute(int authPerMinute) { this.authPerMinute = authPerMinute; }
        public int getUploadPerMinute() { return uploadPerMinute; }
        public void setUploadPerMinute(int uploadPerMinute) { this.uploadPerMinute = uploadPerMinute; }
        public long getMaxTrackedClients() { return maxTrackedClients; }
        public void setMaxTrackedClients(long maxTrackedClients) { this.maxTrackedClients = maxTrackedClients; }
    }

    public static class Auth {
        private int maxFailedAttempts = 5;
        private long lockoutMinutes = 15;

        public int getMaxFailedAttempts() { return maxFailedAttempts; }
        public void setMaxFailedAttempts(int maxFailedAttempts) { this.maxFailedAttempts = maxFailedAttempts; }
        public long getLockoutMinutes() { return lockoutMinutes; }
        public void setLockoutMinutes(long lockoutMinutes) { this.lockoutMinutes = lockoutMinutes; }
    }

    public static class Image {
        private int maxDecodedBytes = 2 * 1024 * 1024;
        private int maxDimensionPx = 4096;
        private int targetFullMaxPx = 1200;
        private int targetThumbMaxPx = 320;

        public int getMaxDecodedBytes() { return maxDecodedBytes; }
        public void setMaxDecodedBytes(int maxDecodedBytes) { this.maxDecodedBytes = maxDecodedBytes; }
        public int getMaxDimensionPx() { return maxDimensionPx; }
        public void setMaxDimensionPx(int maxDimensionPx) { this.maxDimensionPx = maxDimensionPx; }
        public int getTargetFullMaxPx() { return targetFullMaxPx; }
        public void setTargetFullMaxPx(int targetFullMaxPx) { this.targetFullMaxPx = targetFullMaxPx; }
        public int getTargetThumbMaxPx() { return targetThumbMaxPx; }
        public void setTargetThumbMaxPx(int targetThumbMaxPx) { this.targetThumbMaxPx = targetThumbMaxPx; }
    }

    public static class BootstrapAdmin {
        private String name = "Store Admin";
        private String email = "";
        private String password = "";

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }
}
