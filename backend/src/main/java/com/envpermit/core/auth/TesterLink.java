package com.envpermit.core.auth;

import com.envpermit.core.user.User;
import com.envpermit.core.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Secret tester link (ADR-0004 tester company): /try#key logs in as one configured account without a password.
 * TESTER_LINK_KEY or TESTER_LINK_EMAIL empty = feature off. Off, wrong key or no such account all answer 404.
 * The key never reaches a log; only the outcome does.
 */
@RestController
class TesterLink {

    private static final Logger log = LoggerFactory.getLogger(TesterLink.class);

    private final byte[] keyHash; // null = off
    private final String email;
    private final UserRepository users;
    private final TokenService tokens;

    TesterLink(@Value("${app.tester-link.key:}") String key, @Value("${app.tester-link.email:}") String email,
               UserRepository users, TokenService tokens) {
        if (!key.isBlank() && key.length() < 32) {
            throw new IllegalStateException("TESTER_LINK_KEY must be at least 32 characters");
        }
        this.keyHash = key.isBlank() || email.isBlank() ? null : sha256(key);
        this.email = email.trim().toLowerCase();
        this.users = users;
        this.tokens = tokens;
    }

    record TesterLinkRequest(String key) {
    }

    @PostMapping("/api/auth/tester-link")
    ResponseEntity<AuthController.LoginResponse> login(@RequestBody TesterLinkRequest req) {
        if (keyHash == null) {
            return ResponseEntity.notFound().build();
        }
        // hashing first makes the comparison constant-time regardless of the guess's length
        if (req.key() == null || !MessageDigest.isEqual(keyHash, sha256(req.key()))) {
            log.warn("tester link login rejected: wrong key");
            return ResponseEntity.notFound().build();
        }
        // never the shared read-only demo login or a disabled account
        Optional<User> user = users.findByEmail(email)
                .filter(u -> !u.isDisabled() && !DemoReadOnly.EMAIL.equals(u.getEmail()));
        if (user.isEmpty()) {
            log.warn("tester link login rejected: configured account missing, disabled or demo");
            return ResponseEntity.notFound().build();
        }
        log.info("tester link login succeeded (user {})", user.get().getId());
        return ResponseEntity.ok(new AuthController.LoginResponse(tokens.issue(user.get()), user.get()));
    }

    private static byte[] sha256(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
