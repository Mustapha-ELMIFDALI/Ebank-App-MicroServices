package elmifdali.creditservice.repository;

import elmifdali.creditservice.entities.OutboxEvent;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findBySentAtIsNullOrderByCreatedAtAsc(Limit limit);

    Optional<OutboxEvent> findFirstByMessageKeyAndTopicOrderByCreatedAtDesc(String messageKey, String topic);
}
