package elmifdali.creditservice.events;

import elmifdali.creditservice.entities.CreditRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// The message sent to Kafka. eventId is unique: a consumer that sees it twice must ignore the second copy
public record CreditEvent(String eventId, String type, Instant occurredAt, String reference, String clientId,
                          String clientName, BigDecimal amount, int durationMonths, String status, String channel,
                          String reason, Instant createdAt, Instant decidedAt) {
    public static final String CREATED = "CREDIT_CREATED";
    public static final String DECIDED = "CREDIT_DECIDED";

    public static CreditEvent of(String type, CreditRequest request) {
        return new CreditEvent(UUID.randomUUID().toString(), type, Instant.now(), request.getReference(),
                request.getClientId(), request.getClientName(), request.getAmount(), request.getDurationMonths(),
                request.getStatus().name(), request.getChannel().name(), request.getReason(),
                request.getCreatedAt(), request.getDecidedAt());
    }
}
