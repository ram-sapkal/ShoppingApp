package com.barcodeshop.service;

import com.barcodeshop.domain.entity.SecurityAuditLog;
import com.barcodeshop.repository.SecurityAuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuditLogService {

    private final SecurityAuditLogRepository repository;

    public AuditLogService(SecurityAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(UUID userId, String action, String resource, String ipAddress, String outcome, String details) {
        SecurityAuditLog entry = new SecurityAuditLog();
        entry.setUserId(userId);
        entry.setAction(sanitize(action, 100));
        entry.setResource(sanitize(resource, 200));
        entry.setIpAddress(sanitize(ipAddress, 64));
        entry.setOutcome(outcome);
        entry.setDetails(sanitize(details, 500));
        repository.save(entry);
    }

    private static String sanitize(String value, int maxLen) {
        if (value == null) return null;
        // Strip CR/LF to prevent log injection
        String cleaned = value.replace("\r", " ").replace("\n", " ");
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen) : cleaned;
    }
}
