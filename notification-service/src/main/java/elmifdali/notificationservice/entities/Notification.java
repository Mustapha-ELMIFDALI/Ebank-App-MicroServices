package elmifdali.notificationservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "notification", indexes = @Index(name = "idx_notification_client", columnList = "clientId, createdAt"))
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // The Kafka event this notification comes from. Unique: the same event received twice gives one notification
    @Column(nullable = false, unique = true, length = 36)
    private String eventId;
    @Column(nullable = false, length = 64)
    private String clientId;
    @Column(nullable = false, length = 32)
    private String reference;
    @Column(nullable = false, length = 16)
    private String status;
    @Column(length = 500)
    private String reason;
    @Column(nullable = false, length = 300)
    private String message;
    @Column(nullable = false)
    private Instant createdAt;
    private boolean seen;
}
