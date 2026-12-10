package elmifdali.notificationservice.service;

import elmifdali.notificationservice.entities.Notification;
import elmifdali.notificationservice.events.CreditEvent;
import elmifdali.notificationservice.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    // Idempotent: a replayed or redelivered event finds its eventId already stored
    public boolean record(CreditEvent event) {
        if (event.eventId() == null || event.clientId() == null || event.reference() == null || event.status() == null) {
            log.error("Skipped an incomplete event {}", event.eventId());
            return false;
        }
        if (notifications.existsByEventId(event.eventId())) {
            log.info("Duplicate event {} for {} ignored", event.eventId(), event.reference());
            return false;
        }
        try {
            notifications.saveAndFlush(Notification.builder()
                    .eventId(event.eventId())
                    .clientId(event.clientId())
                    .reference(event.reference())
                    .status(event.status())
                    .reason(event.reason())
                    .message(messageOf(event))
                    .createdAt(event.decidedAt() != null ? event.decidedAt() : Instant.now())
                    .build());
        } catch (DataIntegrityViolationException e) {
            // two copies arrived at the same moment: the unique constraint kept one
            log.info("Duplicate event {} for {} ignored", event.eventId(), event.reference());
            return false;
        }
        log.info("Notification created for {} from event {}", event.reference(), event.eventId());
        return true;
    }

    @Transactional(readOnly = true)
    public List<Notification> mine(String clientId) {
        return notifications.findByClientIdOrderByCreatedAtDesc(clientId);
    }

    @Transactional
    public Notification markSeen(long id, String clientId) {
        Notification notification = notifications.findById(id)
                .filter(n -> n.getClientId().equals(clientId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        notification.setSeen(true);
        return notification;
    }

    static String messageOf(CreditEvent event) {
        String outcome = switch (event.status()) {
            case "ACCEPTED" -> "was accepted";
            case "REFUSED" -> "was refused";
            default -> "changed to " + event.status().toLowerCase();
        };
        return "Your credit request " + event.reference() + " " + outcome + ".";
    }
}
