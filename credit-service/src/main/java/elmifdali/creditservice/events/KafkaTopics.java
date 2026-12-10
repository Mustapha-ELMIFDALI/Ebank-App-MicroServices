package elmifdali.creditservice.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopics {
    private final String created;
    private final String decided;

    public KafkaTopics(@Value("${credit.topics.created}") String created, @Value("${credit.topics.decided}") String decided) {
        this.created = created;
        this.decided = decided;
    }

    public String created() {
        return created;
    }

    public String decided() {
        return decided;
    }

    @Bean
    NewTopic createdTopic() {
        return TopicBuilder.name(created).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic decidedTopic() {
        return TopicBuilder.name(decided).partitions(3).replicas(1).build();
    }
}
