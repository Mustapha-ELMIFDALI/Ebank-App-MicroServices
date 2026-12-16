package elmifdali.creditservice.telegram;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

// One Telegram account for one E-Bank client: the identity the bot works for
@Entity
@Table(name = "telegram_link")
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class TelegramLink {
    @Id @Column(length = 32)
    private String telegramUserId;
    @Column(nullable = false, unique = true, length = 64)
    private String clientId;
    private String clientName;
    private String clientEmail;
    @Column(nullable = false)
    private Instant linkedAt;
}
