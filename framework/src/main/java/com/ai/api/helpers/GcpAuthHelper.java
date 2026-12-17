package com.ai.api.helpers;

import com.ai.api.utils.ConfigLoader;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;

public class GcpAuthHelper {

    private static volatile GoogleCredentials baseCredentials;
    private static volatile String detectedProjectId;

    public static synchronized GoogleCredentials getBaseCredentials() throws IOException {
        if (baseCredentials != null) {
            return baseCredentials;
        }

        String envCredPath = System.getenv("GOOGLE_APPLICATION_CREDENTIALS");
        if (envCredPath != null && !envCredPath.trim().isEmpty()) {
            File credFile = new File(envCredPath.trim());
            if (!credFile.exists()) {
                throw new IOException("GOOGLE_APPLICATION_CREDENTIALS file not found: " + envCredPath);
            }
            try (InputStream in = new FileInputStream(credFile)) {
                baseCredentials = GoogleCredentials.fromStream(in);
                extractProjectId(baseCredentials);
                return baseCredentials;
            }
        }

        String resourcePath = ConfigLoader.getInstance().getString("google.sheet.credentials.path", "service-account.json");
        try (InputStream in = GcpAuthHelper.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in != null) {
                baseCredentials = GoogleCredentials.fromStream(in);
                extractProjectId(baseCredentials);
                return baseCredentials;
            }
        }

        try {
            baseCredentials = GoogleCredentials.getApplicationDefault();
            extractProjectId(baseCredentials);
            return baseCredentials;
        } catch (IOException e) {
            throw new IOException(
                    "GCP credentials not found. Add framework/src/main/resources/" + resourcePath
                            + " or set GOOGLE_APPLICATION_CREDENTIALS.",
                    e
            );
        }
    }

    public static GoogleCredentials getScopedCredentials(Collection<String> scopes) throws IOException {
        return getBaseCredentials().createScoped(scopes);
    }

    public static String resolveProjectId() throws IOException {
        String configured = ConfigLoader.getInstance().getString("googleCloudProjectId");
        if (configured != null && !configured.isEmpty() && !configured.startsWith("YOUR_")) {
            return configured;
        }
        getBaseCredentials();
        if (detectedProjectId != null && !detectedProjectId.isEmpty()) {
            return detectedProjectId;
        }
        String envProject = System.getenv("GOOGLE_CLOUD_PROJECT");
        if (envProject != null && !envProject.trim().isEmpty()) {
            return envProject.trim();
        }
        throw new IllegalStateException("GCP project ID not set in config.properties or service-account.json.");
    }

    private static void extractProjectId(GoogleCredentials creds) {
        if (creds instanceof ServiceAccountCredentials) {
            detectedProjectId = ((ServiceAccountCredentials) creds).getProjectId();
        }
    }
}
