package elmifdali.creditservice.telegram;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

public interface TelegramLinkCodeRepository extends JpaRepository<TelegramLinkCode, String> {
    @Modifying
    @Query("delete from TelegramLinkCode c where c.clientId = :clientId or c.expiresAt < :now")
    void deleteByClientIdOrExpired(String clientId, Instant now);
}
