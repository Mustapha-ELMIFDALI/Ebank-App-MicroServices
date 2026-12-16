package elmifdali.creditservice.telegram;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

// Created by a client signed in on Angular, used once in Telegram with /link CODE
@Entity
@Table(name = "telegram_link_code", indexes = @Index(name = "idx_link_code_client", columnList = "clientId"))
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class TelegramLinkCode {
    @Id @Column(length = 16)
    private String code;
    @Column(nullable = false, length = 64)
    private String clientId;
    private String clientName;
    private String clientEmail;
    @Column(nullable = false)
    private Instant expiresAt;
}
