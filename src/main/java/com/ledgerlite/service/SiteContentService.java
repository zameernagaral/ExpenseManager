package com.ledgerlite.service;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.LegalDocument;
import com.ledgerlite.repository.AppSettingsRepository;
import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.repository.LegalDocumentRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Public read-only content service for LoginView, AppShell header, and legal modals.
 * Equivalent to GET /api/v1/site and GET /api/v1/healthz.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class SiteContentService {

    private final AppSettingsRepository settingsRepository;
    private final LegalDocumentRepository legalDocumentRepository;
    private final DatabaseConnectionManager connectionManager;

    public SiteContentService(
            AppSettingsRepository settingsRepository,
            LegalDocumentRepository legalDocumentRepository,
            DatabaseConnectionManager connectionManager
    ) {
        this.settingsRepository = settingsRepository;
        this.legalDocumentRepository = legalDocumentRepository;
        this.connectionManager = connectionManager;
    }

    public Map<String, String> getPublicSettings() throws DatabaseOperationException {
        return settingsRepository.getAll();
    }

    public String getSetting(String key, String fallback) {
        try {
            return settingsRepository.get(key).orElse(fallback);
        } catch (DatabaseOperationException e) {
            return fallback;
        }
    }

    public List<LegalDocument> getLegalDocuments() throws DatabaseOperationException {
        return legalDocumentRepository.findAll();
    }

    public Optional<LegalDocument> getLegalDocument(String slug) throws DatabaseOperationException {
        return legalDocumentRepository.findBySlug(slug);
    }

    public DatabaseConnectionManager.DatabaseHealth healthCheck() throws DatabaseOperationException {
        return connectionManager.ping();
    }
}
