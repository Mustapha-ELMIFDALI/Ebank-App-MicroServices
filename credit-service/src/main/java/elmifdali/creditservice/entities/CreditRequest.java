package elmifdali.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "credit_request", indexes = {
        @Index(name = "idx_credit_client", columnList = "clientId"),
        @Index(name = "idx_credit_created", columnList = "createdAt")
})
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class CreditRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 32)
    private String reference;
    // Keycloak subject of the client: the verified identity, never a value typed by the client
    @Column(nullable = false, length = 64)
    private String clientId;
    private String clientName;
    private String clientEmail;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false)
    private int durationMonths;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private CreditStatus status;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private Channel channel;
    @Column(length = 500)
    private String reason;
    private String decidedBy;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant decidedAt;
    // A decision is written once: the version stops two advisors from deciding at the same moment
    @Version
    private long version;
}
