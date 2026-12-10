package elmifdali.creditservice.events;

import elmifdali.creditservice.entities.OutboxEvent;
import elmifdali.creditservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

// Sends the saved events in order. An event leaves the outbox only once Kafka has acknowledged it,
// so a broker outage delays the events but never loses them. A crash between the send and the update
// can send an event twice: consumers deduplicate on eventId.
@Component
@ConditionalOnProperty(name = "credit.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private final OutboxEventRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private boolean brokerDown;

    public OutboxRelay(OutboxEventRepository outbox, KafkaTemplate<String, String> kafka) {
        this.outbox = outbox;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${credit.outbox.interval:1000}")
    public void relay() {
        for (OutboxEvent event : outbox.findBySentAtIsNullOrderByCreatedAtAsc(Limit.of(100))) {
            try {
                kafka.send(event.getTopic(), event.getMessageKey(), event.getPayload()).get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                if (!brokerDown) log.warn("Kafka is unavailable, {} stays in the outbox: {}", event.getEventId(), e.getMessage());
                brokerDown = true;
                return; // keep the order: retry from this event on the next run
            }
            event.setSentAt(Instant.now());
            outbox.save(event);
            if (brokerDown) log.info("Kafka is reachable again, sending the waiting events");
            brokerDown = false;
            log.info("Published {} {} for {}", event.getTopic(), event.getEventId(), event.getMessageKey());
        }
    }
}
