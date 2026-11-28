package campus_lostlink.controller;

import campus_lostlink.model.UserAccount;
import campus_lostlink.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REST Controller for Google Sign-In authentication and persistent user sessions.
 * Stores and retrieves Google user accounts in MySQL so users remain logged in
 * every time they visit the website and their Google display name is registered
 * on every report they post.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserAccountRepository userAccountRepository;

    @Value("${app.google.client-id:}")
    private String googleClientId;

    public AuthController(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    /**
     * Returns optional Google OAuth client configuration.
     */
    @GetMapping("/config")
    public Map<String, String> getAuthConfig() {
        return Map.of("googleClientId", googleClientId != null ? googleClientId.trim() : "");
    }

    /**
     * Sign in or register with a Google account (supports both Google Identity Services
     * JWT credentials and direct Google account email/name sign-in).
     */
    @PostMapping("/google")
    public Map<String, Object> signInWithGoogle(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        String name = payload.get("name");
        String picture = payload.getOrDefault("picture", "");
        String credentialJwt = payload.get("credential");

        // If a Google Identity Services JWT credential was provided, decode its payload
        if (credentialJwt != null && !credentialJwt.isBlank()) {
            try {
                String[] parts = credentialJwt.split("\\.");
                if (parts.length >= 2) {
                    byte[] decodedBytes = Base64.getUrlDecoder().decode(parts[1]);
                    String jsonPayload = new String(decodedBytes, StandardCharsets.UTF_8);
                    String jwtEmail = extractJsonStringField(jsonPayload, "email");
                    String jwtName = extractJsonStringField(jsonPayload, "name");
                    String jwtPic = extractJsonStringField(jsonPayload, "picture");
                    if (jwtEmail != null) email = jwtEmail;
                    if (jwtName != null) name = jwtName;
                    if (jwtPic != null) picture = jwtPic;
                }
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid Google sign-in credential token.");
            }
        }

        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("Please enter a valid Google email address.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String resolvedName = (name != null && !name.isBlank())
                ? name.trim()
                : deriveNameFromEmail(normalizedEmail);

        Optional<UserAccount> existingOpt = userAccountRepository.findByEmailIgnoreCase(normalizedEmail);
        UserAccount user;

        if (existingOpt.isPresent()) {
            user = existingOpt.get();
            if (name != null && !name.isBlank()) {
                user.setDisplayName(resolvedName);
            }
            if (picture != null && !picture.isBlank()) {
                user.setPictureUrl(picture);
            }
            if (user.getSessionToken() == null || user.getSessionToken().isBlank()) {
                user.setSessionToken("google-" + UUID.randomUUID());
            }
            user = userAccountRepository.save(user);
        } else {
            String token = "google-" + UUID.randomUUID();
            user = new UserAccount(normalizedEmail, resolvedName, picture, token);
            user = userAccountRepository.save(user);
        }

        return toUserResponse(user);
    }

    /**
     * Verify an existing persistent Google session token stored in the browser.
     */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUser(
            @RequestHeader(value = "X-Owner-Token", required = false) String token) {

        if (token == null || token.isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "Not signed in."));
        }

        return userAccountRepository.findBySessionToken(token.trim())
                .map(user -> ResponseEntity.ok(toUserResponse(user)))
                .orElseGet(() -> ResponseEntity.status(401).body(Map.of("error", "Session expired.")));
    }

    private Map<String, Object> toUserResponse(UserAccount user) {
        return Map.of(
                "userId", user.getUserId(),
                "email", user.getEmail(),
                "name", user.getDisplayName(),
                "picture", user.getPictureUrl() != null ? user.getPictureUrl() : "",
                "token", user.getSessionToken()
        );
    }

    private String extractJsonStringField(String json, String fieldName) {
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(fieldName) + "\"\\s*:\\s*\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String deriveNameFromEmail(String email) {
        String localPart = email.substring(0, email.indexOf('@'))
                .replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim();
        if (localPart.isEmpty()) {
            return "Google User";
        }
        String[] words = localPart.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (w.length() > 1) sb.append(w.substring(1));
            }
        }
        return sb.toString();
    }
}
