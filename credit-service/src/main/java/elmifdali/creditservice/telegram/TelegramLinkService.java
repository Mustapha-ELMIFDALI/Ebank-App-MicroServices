package elmifdali.creditservice.telegram;

import elmifdali.creditservice.dtos.Requester;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
public class TelegramLinkService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final TelegramLinkCodeRepository codes;
    private final TelegramLinkRepository links;
    private final Duration validity;
    private final Clock clock;

    public TelegramLinkService(TelegramLinkCodeRepository codes, TelegramLinkRepository links,
                               @Value("${telegram.link.code-validity:10m}") Duration validity, Clock clock) {
        this.codes = codes;
        this.links = links;
        this.validity = validity;
        this.clock = clock;
    }

    // A new code replaces the previous one of the same client
    @Transactional
    public TelegramLinkCode newCode(Requester client) {
        Instant now = clock.instant();
        codes.deleteByClientIdOrExpired(client.id(), now);
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 8; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return codes.save(TelegramLinkCode.builder()
                .code(code.toString())
                .clientId(client.id())
                .clientName(client.name())
                .clientEmail(client.email())
                .expiresAt(now.plus(validity))
                .build());
    }

    // The code is spent even when it is too late, so that it can never be tried again
    @Transactional
    public TelegramLink link(String rawCode, String telegramUserId) {
        if (telegramUserId == null || !telegramUserId.matches("\\d{1,20}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown Telegram user");
        }
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        TelegramLinkCode found = codes.findById(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "This code does not exist or was already used"));
        codes.delete(found);
        codes.flush();
        if (found.getExpiresAt().isBefore(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.GONE, "This code has expired: create a new one in E-Bank");
        }
        // one Telegram account per client, one client per Telegram account
        links.deleteByClientId(found.getClientId());
        links.findById(telegramUserId).ifPresent(links::delete);
        links.flush();
        return links.save(TelegramLink.builder()
                .telegramUserId(telegramUserId)
                .clientId(found.getClientId())
                .clientName(found.getClientName())
                .clientEmail(found.getClientEmail())
                .linkedAt(clock.instant())
                .build());
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> linkOf(String telegramUserId) {
        return telegramUserId == null ? Optional.empty() : links.findById(telegramUserId);
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> linkOfClient(String clientId) {
        return links.findByClientId(clientId);
    }

    @Transactional
    public void unlink(String clientId) {
        links.deleteByClientId(clientId);
    }

    // The verified client behind a Telegram account, refused when the account is not linked
    @Transactional(readOnly = true)
    public Requester clientOf(String telegramUserId) {
        TelegramLink link = linkOf(telegramUserId).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                "This Telegram account is not linked to an E-Bank client. Create a code in E-Bank, page Credit, then send /link CODE"));
        return new Requester(link.getClientId(), link.getClientName(), link.getClientEmail(), false);
    }
}
