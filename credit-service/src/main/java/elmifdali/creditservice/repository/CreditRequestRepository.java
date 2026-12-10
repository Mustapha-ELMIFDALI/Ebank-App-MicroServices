package elmifdali.creditservice.repository;

import elmifdali.creditservice.entities.CreditRequest;
import elmifdali.creditservice.entities.CreditStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {
    Optional<CreditRequest> findByReference(String reference);

    boolean existsByReference(String reference);

    List<CreditRequest> findByClientIdOrderByCreatedAtDesc(String clientId);

    List<CreditRequest> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(Instant from, Instant to);

    List<CreditRequest> findByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            CreditStatus status, Instant from, Instant to);
}
