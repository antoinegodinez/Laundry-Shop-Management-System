package com.lsms.common;

import com.lsms.config.FirestoreProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Public health check: is the API up, and can it reach Firestore right now? */
@RestController
public class HealthController {
    private final FirestoreProvider fs;

    public HealthController(FirestoreProvider fs) {
        this.fs = fs;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("api", "UP");
        String firestore;
        try {
            fs.await(fs.db().collection("counters").document("orders").get());
            firestore = "UP";
        } catch (RuntimeException e) {
            firestore = "DOWN";
        }
        body.put("firestore", firestore);
        return body;
    }
}
