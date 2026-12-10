package elmifdali.notificationservice.service;

import elmifdali.notificationservice.entities.Notification;
import elmifdali.notificationservice.events.CreditEvent;
import elmifdali.notificationservice.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.listener.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:notification-idempotency"})
class NotificationServiceTests {
    @Autowired
    NotificationService service;
    @Autowired
    NotificationRepository repository;

    @Test
    void theSameEventGivesOneNotification() {
        CreditEvent event = decision(UUID.randomUUID().toString(), "sub-amina");
        assertThat(service.record(event)).isTrue();
        assertThat(service.record(event)).isFalse();
        assertThat(repository.findByClientIdOrderByCreatedAtDesc("sub-amina"))
                .filteredOn(n -> n.getEventId().equals(event.eventId())).hasSize(1)
                .first().extracting(Notification::getMessage).isEqualTo("Your credit request CR-20261210-ABCDEF was refused.");
    }

    @Test
    void aClientSeesAndMarksOnlyTheirOwnNotifications() {
        service.record(decision(UUID.randomUUID().toString(), "sub-youssef"));
        Notification theirs = service.mine("sub-youssef").getFirst();
        assertThat(service.mine("sub-nobody")).isEmpty();
        assertThatThrownBy(() -> service.markSeen(theirs.getId(), "sub-nobody")).isInstanceOf(ResponseStatusException.class);
        assertThat(service.markSeen(theirs.getId(), "sub-youssef").isSeen()).isTrue();
    }

    private static CreditEvent decision(String eventId, String clientId) {
        return new CreditEvent(eventId, "CREDIT_DECIDED", Instant.now(), "CR-20261210-ABCDEF", clientId, "Client",
                new BigDecimal("50000.00"), 24, "REFUSED", "TELEGRAM", "Income too low",
                Instant.parse("2026-12-10T08:00:00Z"), Instant.parse("2026-12-10T10:00:00Z"));
    }
}
