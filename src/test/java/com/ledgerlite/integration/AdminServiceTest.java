package com.ledgerlite.integration;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.exception.AuthenticationException;
import com.ledgerlite.model.DataDeletionRequest;
import com.ledgerlite.model.LegalDocument;
import com.ledgerlite.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class AdminServiceTest {

    private ServiceRegistry bootstrapTemp(Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        return ServiceRegistry.bootstrap(config);
    }

    @Test
    void adminManagesUsersSettingsLegalDocsDeletionRequestsAndDemoReset(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            // Admin logs in and creates a new student
            reg.getAuthService().login("admin", "admin123");
            User kiran = reg.getAdminService().createStudentAccount("kiran", "Kiran Rao", "kiran123", 1_000_000L);
            assertNotNull(kiran.getId());

            // Update app_settings & legal_documents
            reg.getAdminService().updateSetting("app_title", "LEDGERLITE PRO");
            reg.getAdminService().updateSetting("warning_threshold_pct", "75");
            LegalDocument updatedPrivacy = reg.getAdminService().updateLegalDocument(
                    "privacy", "Updated Privacy Notice", "All student data remains 100% local."
            );
            assertEquals("Updated Privacy Notice", updatedPrivacy.title());
            assertEquals("LEDGERLITE PRO", reg.getSiteContentService().getSetting("app_title", ""));

            // Deactivating Kiran blocks login
            assertTrue(reg.getAdminService().toggleUserActive(kiran.getId(), false));
            reg.getAuthService().logout();
            assertThrows(AuthenticationException.class, () -> reg.getAuthService().login("kiran", "kiran123"));

            // Reactivate Kiran -> Kiran submits a self-serve data deletion request
            reg.getAuthService().login("admin", "admin123");
            assertTrue(reg.getAdminService().toggleUserActive(kiran.getId(), true));
            reg.getAuthService().logout();

            reg.getAuthService().login("kiran", "kiran123");
            DataDeletionRequest req = reg.getAuthService().requestDataDeletion("Graduated from college");
            assertEquals("PENDING", req.status());
            reg.getAuthService().logout();

            // Admin resolves deletion request -> soft-deletes Kiran
            reg.getAuthService().login("admin", "admin123");
            List<DataDeletionRequest> requests = reg.getAdminService().listDataDeletionRequests();
            assertEquals(1, requests.size());
            assertFalse(reg.getAdminService().resolveDataDeletionRequest(req.id(), kiran.getId() + 1, "COMPLETED"));
            assertTrue(reg.getAdminService().resolveDataDeletionRequest(req.id(), kiran.getId(), "COMPLETED"));
            assertFalse(reg.getAdminService().resolveDataDeletionRequest(req.id(), kiran.getId(), "DISMISSED"));

            // Verify audit logs recorded admin actions
            assertTrue(reg.getAdminService().listAuditLogs(50).size() >= 5);

            // 1-click Reset & Reseed Viva Demo Data restores clean state & keeps admin logged in
            reg.getAdminService().resetAndReseedDemo();
            assertEquals("LEDGERLITE", reg.getSiteContentService().getSetting("app_title", ""));
            assertEquals(2, reg.getAdminService().listUsers().size());
            assertTrue(reg.getAdminService().getDatabaseHealth().connected());
        } finally {
            reg.shutdown();
        }
    }
}
