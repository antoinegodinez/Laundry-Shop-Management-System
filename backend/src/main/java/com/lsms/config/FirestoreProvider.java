package com.lsms.config;

import com.google.api.core.ApiFuture;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import com.lsms.common.AppException;
import com.lsms.common.DatabaseUnavailableException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Connects to Cloud Firestore with the Firebase Admin SDK (service account).
 * If the connection cannot be made, the app still starts; every database call then returns
 * HTTP 503 and /api/health reports firestore: DOWN.
 */
@Component
public class FirestoreProvider {
    private static final Logger log = LoggerFactory.getLogger(FirestoreProvider.class);

    @Value("${lsms.firebase.credentials-path}")
    private String credentialsPath;
    @Value("${lsms.firebase.project-id:}")
    private String projectId;
    @Value("${lsms.firebase.timeout-seconds:5}")
    private long timeoutSeconds;

    private Firestore firestore;
    private String initError;

    @PostConstruct
    void init() {
        try {
            Path path = Path.of(credentialsPath);
            if (!Files.exists(path)) {
                initError = "Service account file not found (check FIREBASE_CREDENTIALS_PATH).";
                log.error("Firestore not initialised: {}", initError);
                return;
            }
            try (InputStream in = new FileInputStream(path.toFile())) {
                FirebaseOptions.Builder options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(in));
                if (projectId != null && !projectId.isBlank()) {
                    options.setProjectId(projectId);
                }
                FirebaseApp app = FirebaseApp.getApps().isEmpty()
                        ? FirebaseApp.initializeApp(options.build())
                        : FirebaseApp.getInstance();
                firestore = FirestoreClient.getFirestore(app);
                log.info("Firestore client initialised.");
            }
        } catch (Exception e) {
            initError = "Could not initialise Firestore: " + e.getClass().getSimpleName();
            log.error(initError);
        }
    }

    public Firestore db() {
        if (firestore == null) {
            throw new DatabaseUnavailableException(initError == null ? "Firestore not initialised" : initError, null);
        }
        return firestore;
    }

    /** Waits for a Firestore call with a timeout and converts failures into clear exceptions. */
    public <T> T await(ApiFuture<T> future) {
        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new DatabaseUnavailableException("Firestore call timed out after " + timeoutSeconds + "s", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DatabaseUnavailableException("Interrupted while waiting for Firestore", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            // Business errors thrown inside a transaction come back wrapped; unwrap them.
            while (cause != null) {
                if (cause instanceof AppException app) throw app;
                if (cause instanceof DatabaseUnavailableException db) throw db;
                cause = cause.getCause();
            }
            throw new DatabaseUnavailableException("Firestore error: " + e.getCause(), e);
        }
    }

    /** Runs code inside a Firestore transaction (all writes succeed together or none do). */
    public <T> T transaction(Transaction.Function<T> work) {
        return await(db().runTransaction(work));
    }

    /** Reads inside a transaction (Firestore requires all reads before writes). */
    public <T> T txGet(ApiFuture<T> future) {
        return await(future);
    }

    public boolean isConfigured() {
        return firestore != null;
    }
}
