package App.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns the Authorization header into an Owner.
 *
 * Demo tokens are issued by the server and never stored: "demo_" + 24 random bytes + "." + an HMAC
 * of those bytes under DEMO_TOKEN_SECRET. A token the server did not sign is refused, so nobody can
 * mint calendars without going through the rate-limited demo endpoint. The owner id is a hash of the
 * token, so only whoever holds the token can reach that calendar.
 *
 * Anything else is treated as a Google access token and checked with Google's tokeninfo
 * endpoint: it must be live, issued to THIS app's client id (so a token minted for another
 * app is refused), and carry the calendar scope. Results are cached until the token expires.
 */
@Component
public class OwnerResolver {

    private static final String DEMO_PREFIX = "demo_";
    private static final String CALENDAR_SCOPE = "https://www.googleapis.com/auth/calendar.events";

    private final String googleClientId;
    private final byte[] demoSecret;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final SecureRandom random = new SecureRandom();
    private final Map<String, CachedGoogleOwner> googleCache = new ConcurrentHashMap<>();

    private record CachedGoogleOwner(String ownerId, Instant expiresAt) {}

    public OwnerResolver(@Value("${lifesync.google.client-id}") String googleClientId,
                         @Value("${lifesync.demo-token-secret}") String demoSecret) {
        this.googleClientId = googleClientId;
        if (demoSecret.length() >= 32) {
            this.demoSecret = demoSecret.getBytes(StandardCharsets.UTF_8);
        } else {
            // Local runs and tests: a random key, so demo sessions end when the server restarts.
            this.demoSecret = new byte[32];
            random.nextBytes(this.demoSecret);
        }
    }

    public boolean googleEnabled() {
        return !googleClientId.isBlank();
    }

    public String newDemoToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return DEMO_PREFIX + id + "." + sign(id);
    }

    private boolean validDemoToken(String token) {
        String body = token.substring(DEMO_PREFIX.length());
        int dot = body.indexOf('.');
        if (dot <= 0 || body.length() > 200) {
            return false;
        }
        byte[] expected = sign(body.substring(0, dot)).getBytes(StandardCharsets.UTF_8);
        byte[] given = body.substring(dot + 1).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, given);
    }

    private String sign(String id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(demoSecret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(id.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Owner resolve(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("Missing sign-in. Start the demo or sign in with Google.");
        }
        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (token.startsWith(DEMO_PREFIX)) {
            if (!validDemoToken(token)) {
                throw new UnauthorizedException("This demo session has ended. Start a new demo.");
            }
            return Owner.demo("demo:" + sha256(token).substring(0, 40));
        }
        if (!googleEnabled()) {
            throw new UnauthorizedException("Google sign-in is not enabled on this server.");
        }
        return Owner.google(googleOwnerId(token), token);
    }

    private String googleOwnerId(String token) {
        String key = sha256(token);
        CachedGoogleOwner cached = googleCache.get(key);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.ownerId();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(
                            "https://oauth2.googleapis.com/tokeninfo?access_token="
                                    + URLEncoder.encode(token, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new UnauthorizedException("Your Google session has expired. Please sign in again.");
            }
            JsonObject info = JsonParser.parseString(response.body()).getAsJsonObject();
            String audience = info.has("aud") ? info.get("aud").getAsString() : "";
            String scope = info.has("scope") ? info.get("scope").getAsString() : "";
            if (!googleClientId.equals(audience)) {
                throw new UnauthorizedException("This Google token was not issued to LifeSync.");
            }
            if (!(" " + scope + " ").contains(" " + CALENDAR_SCOPE + " ")) {
                throw new UnauthorizedException("LifeSync needs permission to manage your calendar events.");
            }
            String subject = info.has("sub") ? info.get("sub").getAsString() : null;
            if (subject == null) {
                throw new UnauthorizedException("Google did not return an account id. Please sign in again.");
            }
            long expiresIn = info.has("expires_in") ? info.get("expires_in").getAsLong() : 300;
            String ownerId = "google:" + subject;
            if (googleCache.size() > 5_000) {
                googleCache.clear();
            }
            googleCache.put(key, new CachedGoogleOwner(ownerId, Instant.now().plusSeconds(expiresIn)));
            return ownerId;
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            throw new UnauthorizedException("Could not check your Google sign-in. Please try again.");
        }
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
