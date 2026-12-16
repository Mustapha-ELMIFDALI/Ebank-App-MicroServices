package elmifdali.creditservice.mcp;

import elmifdali.creditservice.dtos.NewCreditRequest;
import elmifdali.creditservice.entities.Channel;
import elmifdali.creditservice.entities.CreditRequest;
import elmifdali.creditservice.service.CreditService;
import elmifdali.creditservice.telegram.TelegramLinkService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

// Credit tools of the Telegram channel. The bot calls submitCreditRequest only after the client answered
// "oui" to the summary. The client is the one linked to the Telegram account, never one named in the chat.
@Component
public class CreditMcpTools {
    private final CreditService credits;
    private final TelegramLinkService links;
    private final Validator validator;

    public CreditMcpTools(CreditService credits, TelegramLinkService links, Validator validator) {
        this.credits = credits;
        this.links = links;
        this.validator = validator;
    }

    public record SubmittedRequest(String reference, String status, BigDecimal amount, int durationMonths, Instant createdAt) {
    }

    @McpTool(name = "submitCreditRequest", description = "Record the credit request of the E-Bank client linked to this Telegram account. Call it only after the client confirmed the summary")
    public SubmittedRequest submitCreditRequest(
            @McpToolParam(description = "The numeric Telegram user id of the sender") String telegramUserId,
            @McpToolParam(description = "Amount in MAD, from 1000 to 2000000, at most 2 decimals") BigDecimal amount,
            @McpToolParam(description = "Duration in months, from 3 to 360") Integer durationMonths) {
        NewCreditRequest request = new NewCreditRequest(amount, durationMonths);
        // the same rules as the web form
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String detail = violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .map(TelegramWords::of).collect(Collectors.joining(", "));
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
        }
        CreditRequest saved = credits.submit(links.clientOf(telegramUserId), request, Channel.TELEGRAM);
        return new SubmittedRequest(saved.getReference(), saved.getStatus().name(), saved.getAmount(),
                saved.getDurationMonths(), saved.getCreatedAt());
    }

    public record TrackedRequest(String reference, String status, BigDecimal amount, int durationMonths, String channel,
                                 String reason, Instant createdAt, Instant decidedAt) {
    }

    public record MyRequests(String clientName, List<TrackedRequest> requests) {
    }

    // Extension "suivi des demandes via Telegram": the linked client's own requests, from both channels
    @McpTool(name = "getMyCreditRequests", description = "List the credit requests of the E-Bank client linked to this Telegram account, newest first, with their status and the advisor's reason")
    public MyRequests getMyCreditRequests(@McpToolParam(description = "The numeric Telegram user id of the sender") String telegramUserId) {
        var client = links.clientOf(telegramUserId);
        List<TrackedRequest> mine = credits.mine(client).stream()
                .map(r -> new TrackedRequest(r.getReference(), r.getStatus().name(), r.getAmount(), r.getDurationMonths(),
                        r.getChannel().name(), r.getReason(), r.getCreatedAt(), r.getDecidedAt()))
                .toList();
        return new MyRequests(client.name(), mine);
    }

    // "amount must be at least 1000 MAD" reads as "Le montant must be..." otherwise
    static final class TelegramWords {
        private TelegramWords() {
        }

        static String of(ConstraintViolation<?> violation) {
            String field = violation.getPropertyPath().toString();
            return (field.equals("amount") ? "amount" : "durationMonths") + " " + violation.getMessage();
        }
    }
}
