package elmifdali.notificationservice.events;

import java.math.BigDecimal;
import java.time.Instant;

// Same shape as the event published by credit-service
public record CreditEvent(String eventId, String type, Instant occurredAt, String reference, String clientId,
                          String clientName, BigDecimal amount, int durationMonths, String status, String channel,
                          String reason, Instant createdAt, Instant decidedAt) {
}
