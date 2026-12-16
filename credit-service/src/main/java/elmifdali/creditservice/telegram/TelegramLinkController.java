package elmifdali.creditservice.telegram;

import elmifdali.creditservice.controllers.Callers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

// Used by Angular: the client is the one in the Keycloak token, never one sent in the request
@RestController
@RequestMapping("/telegram")
public class TelegramLinkController {
    private final TelegramLinkService links;
    private final String botUsername;

    public TelegramLinkController(TelegramLinkService links, @Value("${telegram.bot.username:}") String botUsername) {
        this.links = links;
        this.botUsername = botUsername;
    }

    public record LinkCode(String code, Instant expiresAt, String botUsername) {
    }

    public record LinkStatus(boolean linked, Instant linkedAt, String botUsername) {
    }

    @PostMapping("/link-code")
    @ResponseStatus(HttpStatus.CREATED)
    public LinkCode newCode(@AuthenticationPrincipal Jwt jwt) {
        TelegramLinkCode code = links.newCode(Callers.of(jwt));
        return new LinkCode(code.getCode(), code.getExpiresAt(), botUsername);
    }

    @GetMapping("/link")
    public LinkStatus status(@AuthenticationPrincipal Jwt jwt) {
        return links.linkOfClient(jwt.getSubject())
                .map(link -> new LinkStatus(true, link.getLinkedAt(), botUsername))
                .orElse(new LinkStatus(false, null, botUsername));
    }

    @PostMapping("/unlink")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt) {
        links.unlink(jwt.getSubject());
    }
}
