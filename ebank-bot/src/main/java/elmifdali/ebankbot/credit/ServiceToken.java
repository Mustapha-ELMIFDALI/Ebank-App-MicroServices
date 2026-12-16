package elmifdali.ebankbot.credit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

// Access token of the ebank-bot service account (client credentials), renewed shortly before it expires
@Component
public class ServiceToken {
    private final RestClient http = RestClient.create();
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock = Clock.systemUTC();
    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public ServiceToken(@Value("${credit.keycloak.token-uri}") String tokenUri,
                        @Value("${credit.keycloak.client-id}") String clientId,
                        @Value("${credit.keycloak.client-secret}") String clientSecret) {
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String value() {
        if (clientSecret.isBlank()) throw new IllegalStateException("EBANK_BOT_CLIENT_SECRET is empty: run scripts/start-all.ps1 once");
        if (token == null || clock.instant().isAfter(expiresAt.minusSeconds(30))) {
            LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            Map<?, ?> answer = http.post().uri(tokenUri).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(Map.class);
            if (answer == null || !(answer.get("access_token") instanceof String value)) {
                throw new IllegalStateException("Keycloak gave no token to ebank-bot");
            }
            token = value;
            long seconds = answer.get("expires_in") instanceof Number n ? n.longValue() : 60;
            expiresAt = clock.instant().plusSeconds(seconds);
        }
        return token;
    }
}
