package elmifdali.creditservice.service;

import elmifdali.creditservice.dtos.*;
import elmifdali.creditservice.entities.*;
import elmifdali.creditservice.events.CreditEvent;
import elmifdali.creditservice.events.KafkaTopics;
import elmifdali.creditservice.repository.CreditRequestRepository;
import elmifdali.creditservice.repository.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.OptionalDouble;

@Service
public class CreditService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private final SecureRandom random = new SecureRandom();
    private final CreditRequestRepository requests;
    private final OutboxEventRepository outbox;
    private final KafkaTopics topics;
    private final JsonMapper json;
    private final ZoneId zone;
    private final Clock clock;

    public CreditService(CreditRequestRepository requests, OutboxEventRepository outbox, KafkaTopics topics,
                         JsonMapper json, @Value("${credit.time-zone:Africa/Casablanca}") ZoneId zone, Clock clock) {
        this.requests = requests;
        this.outbox = outbox;
        this.topics = topics;
        this.json = json;
        this.zone = zone;
        this.clock = clock;
    }

    // Both channels end here: the same rules, and the request belongs to the verified caller
    @Transactional
    public CreditRequest submit(Requester client, NewCreditRequest request, Channel channel) {
        CreditRequest saved = requests.save(CreditRequest.builder()
                .reference(newReference())
                .clientId(client.id())
                .clientName(client.name())
                .clientEmail(client.email())
                .amount(request.amount())
                .durationMonths(request.durationMonths())
                .status(CreditStatus.PENDING)
                .channel(channel)
                .createdAt(clock.instant())
                .build());
        record(topics.created(), CreditEvent.of(CreditEvent.CREATED, saved));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> mine(Requester client) {
        return requests.findByClientIdOrderByCreatedAtDesc(client.id());
    }

    @Transactional(readOnly = true)
    public CreditRequest get(String reference, Requester caller) {
        CreditRequest request = find(reference);
        if (!caller.advisor() && !request.getClientId().equals(caller.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This request belongs to another client");
        }
        return request;
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> all(CreditStatus status, LocalDate from, LocalDate to) {
        Instant start = start(from), end = end(to);
        return status == null
                ? requests.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(start, end)
                : requests.findByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(status, start, end);
    }

    @Transactional
    public CreditRequest decide(String reference, DecisionRequest decision, Requester advisor) {
        CreditRequest request = find(reference);
        if (request.getStatus() != CreditStatus.PENDING) throw alreadyDecided(request);
        request.setStatus(decision.decision() == DecisionRequest.Decision.ACCEPTED ? CreditStatus.ACCEPTED : CreditStatus.REFUSED);
        request.setReason(decision.reason().trim());
        request.setDecidedBy(advisor.name());
        request.setDecidedAt(clock.instant());
        CreditRequest saved;
        try {
            saved = requests.saveAndFlush(request);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw alreadyDecided(request); // another advisor decided first
        }
        record(topics.decided(), CreditEvent.of(CreditEvent.DECIDED, saved));
        return saved;
    }

    @Transactional(readOnly = true)
    public CreditStats stats(LocalDate from, LocalDate to) {
        List<CreditRequest> period = all(null, from, to);
        long pending = period.stream().filter(r -> r.getStatus() == CreditStatus.PENDING).count();
        long accepted = period.stream().filter(r -> r.getStatus() == CreditStatus.ACCEPTED).count();
        long refused = period.stream().filter(r -> r.getStatus() == CreditStatus.REFUSED).count();
        OptionalDouble average = period.stream().filter(r -> r.getDecidedAt() != null)
                .mapToLong(r -> Duration.between(r.getCreatedAt(), r.getDecidedAt()).toSeconds()).average();
        return new CreditStats(from, to, pending, accepted, refused, period.size(),
                average.isPresent() ? Math.round(average.getAsDouble()) : null);
    }

    // Demo tool: sends the stored decision event again, with the same eventId, to show that consumers ignore it
    @Transactional
    public String replayDecision(String reference) {
        OutboxEvent event = outbox.findFirstByMessageKeyAndTopicOrderByCreatedAtDesc(find(reference).getReference(), topics.decided())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "This request has not been decided yet"));
        event.setSentAt(null);
        return event.getEventId();
    }

    private void record(String topic, CreditEvent event) {
        outbox.save(OutboxEvent.builder()
                .eventId(event.eventId())
                .topic(topic)
                .messageKey(event.reference())
                .payload(json.writeValueAsString(event))
                .createdAt(event.occurredAt())
                .build());
    }

    private CreditRequest find(String reference) {
        return requests.findByReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No credit request has this reference"));
    }

    private String newReference() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder reference = new StringBuilder("CR-").append(LocalDate.now(clock.withZone(zone)).format(DAY)).append('-');
            for (int i = 0; i < 6; i++) reference.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            if (!requests.existsByReference(reference.toString())) return reference.toString();
        }
        throw new IllegalStateException("Could not draw a free reference");
    }

    private Instant start(LocalDate from) {
        return from == null ? Instant.EPOCH : from.atStartOfDay(zone).toInstant();
    }

    private Instant end(LocalDate to) {
        return to == null ? Instant.parse("9999-01-01T00:00:00Z") : to.plusDays(1).atStartOfDay(zone).toInstant();
    }

    private static ResponseStatusException alreadyDecided(CreditRequest request) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "This request was already " + request.getStatus().name().toLowerCase() + ": a decision cannot change");
    }
}
