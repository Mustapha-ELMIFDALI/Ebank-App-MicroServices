package elmifdali.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

// Written in the same transaction as the request, then sent to Kafka by OutboxRelay
@Entity
@Table(name = "outbox_event", indexes = @Index(name = "idx_outbox_pending", columnList = "sentAt, createdAt"))
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class OutboxEvent {
    @Id @Column(length = 36)
    private String eventId;
    @Column(nullable = false)
    private String topic;
    // the request reference, used as the Kafka key so that every event of a request lands in the same partition
    @Column(nullable = false, length = 32)
    private String messageKey;
    @Lob @Column(nullable = false)
    private String payload;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant sentAt;
}
