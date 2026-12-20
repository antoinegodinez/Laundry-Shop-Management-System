package com.lsms.auth;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Salted password hashing (NFR-003). New passwords use BCrypt.
 * Accounts migrated from the old Flask app still have werkzeug "pbkdf2:sha256:ITER$SALT$HEX" hashes;
 * those are verified here and upgraded to BCrypt on the next successful login.
 */
@Service
public class PasswordService {
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

    public String hash(String raw) {
        return bcrypt.encode(raw);
    }

    public boolean matches(String raw, String stored) {
        if (raw == null || stored == null) return false;
        if (stored.startsWith("pbkdf2:")) return matchesWerkzeug(raw, stored);
        return bcrypt.matches(raw, stored);
    }

    public boolean isLegacy(String stored) {
        return stored != null && stored.startsWith("pbkdf2:");
    }

    private boolean matchesWerkzeug(String raw, String stored) {
        try {
            String[] parts = stored.split("\\$");            // method, salt, hex
            String[] method = parts[0].split(":");           // pbkdf2, sha256, iterations
            if (parts.length != 3 || !"sha256".equals(method[1])) return false;
            int iterations = method.length > 2 ? Integer.parseInt(method[2]) : 260000;
            byte[] salt = parts[1].getBytes(StandardCharsets.UTF_8);
            byte[] expected = HexFormat.of().parseHex(parts[2]);
            PBEKeySpec spec = new PBEKeySpec(raw.toCharArray(), salt, iterations, expected.length * 8);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }
}
