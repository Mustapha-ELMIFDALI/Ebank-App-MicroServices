package elmifdali.notificationservice.events;

import elmifdali.notificationservice.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class DecisionListener {
    private static final Logger log = LoggerFactory.getLogger(DecisionListener.class);
    private final NotificationService notifications;
    private final JsonMapper json;

    public DecisionListener(NotificationService notifications, JsonMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    // The offset is committed after the notification is saved: a consumer stopped before that reads the event again
    @KafkaListener(topics = "${notification.topics.decided}", groupId = "${spring.kafka.consumer.group-id}")
    public void onDecision(ConsumerRecord<String, String> record) {
        CreditEvent event;
        try {
            event = json.readValue(record.value(), CreditEvent.class);
        } catch (JacksonException e) {
            log.error("Skipped an unreadable event at {}-{}@{}", record.topic(), record.partition(), record.offset());
            return; // retrying would never succeed
        }
        notifications.record(event);
    }
}
