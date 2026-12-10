package elmifdali.creditservice.service;

import elmifdali.creditservice.dtos.*;
import elmifdali.creditservice.entities.*;
import elmifdali.creditservice.events.KafkaTopics;
import elmifdali.creditservice.repository.CreditRequestRepository;
import elmifdali.creditservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CreditServiceTests {
    private final CreditRequestRepository requests = mock(CreditRequestRepository.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T13:00:00Z"), ZoneOffset.UTC);
    private final CreditService service = new CreditService(requests, outbox, new KafkaTopics("credit.created", "credit.decided"),
            JsonMapper.builder().build(), ZoneId.of("Africa/Casablanca"), clock);
    private final Requester amina = new Requester("sub-amina", "Amina", "amina@example.com", false);
    private final Requester youssef = new Requester("sub-youssef", "Youssef", "youssef@example.com", false);
    private final Requester advisor = new Requester("sub-advisor", "Karim", "karim@example.com", true);

    @Test
    void savesAPendingRequestForTheCallerAndRecordsTheEvent() {
        when(requests.save(any())).thenAnswer(call -> call.getArgument(0));
        CreditRequest saved = service.submit(amina, new NewCreditRequest(new BigDecimal("50000.00"), 24), Channel.ANGULAR);

        assertThat(saved.getStatus()).isEqualTo(CreditStatus.PENDING);
        assertThat(saved.getClientId()).isEqualTo("sub-amina");
        assertThat(saved.getReference()).matches("CR-20261210-[A-Z2-9]{6}");
        ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getTopic()).isEqualTo("credit.created");
        assertThat(event.getValue().getMessageKey()).isEqualTo(saved.getReference());
        assertThat(event.getValue().getPayload()).contains("CREDIT_CREATED", "\"channel\":\"ANGULAR\"", event.getValue().getEventId());
    }

    @Test
    void anotherClientCannotReadTheRequest() {
        when(requests.findByReference("CR-1")).thenReturn(Optional.of(pending()));
        assertThatThrownBy(() -> service.get("CR-1", youssef)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        assertThat(service.get("CR-1", amina).getReference()).isEqualTo("CR-1");
        assertThat(service.get("CR-1", advisor).getReference()).isEqualTo("CR-1");
    }

    @Test
    void decidesOnceAndRecordsTheDecision() {
        CreditRequest request = pending();
        when(requests.findByReference("CR-1")).thenReturn(Optional.of(request));
        when(requests.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        CreditRequest decided = service.decide("CR-1", new DecisionRequest(DecisionRequest.Decision.REFUSED, "  Income too low "), advisor);
        assertThat(decided.getStatus()).isEqualTo(CreditStatus.REFUSED);
        assertThat(decided.getReason()).isEqualTo("Income too low");
        assertThat(decided.getDecidedAt()).isEqualTo(clock.instant());
        verify(outbox).save(argThat(event -> event.getTopic().equals("credit.decided")));

        assertThatThrownBy(() -> service.decide("CR-1", new DecisionRequest(DecisionRequest.Decision.ACCEPTED, "Changed my mind"), advisor))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThat(request.getStatus()).isEqualTo(CreditStatus.REFUSED);
    }

    @Test
    void countsByStatusAndAveragesTheDecisionDelay() {
        CreditRequest waiting = pending();
        CreditRequest accepted = decided(CreditStatus.ACCEPTED, Duration.ofHours(2));
        CreditRequest refused = decided(CreditStatus.REFUSED, Duration.ofHours(4));
        when(requests.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(any(), any()))
                .thenReturn(List.of(waiting, accepted, refused));

        CreditStats stats = service.stats(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(stats.pending()).isEqualTo(1);
        assertThat(stats.accepted()).isEqualTo(1);
        assertThat(stats.refused()).isEqualTo(1);
        assertThat(stats.averageDecisionSeconds()).isEqualTo(3 * 3600);
        // the period is read in Casablanca time, end day included
        verify(requests).findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
                Instant.parse("2026-11-30T23:00:00Z"), Instant.parse("2026-12-31T23:00:00Z"));
    }

    @Test
    void noAverageWithoutDecisions() {
        when(requests.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(any(), any())).thenReturn(List.of(pending()));
        assertThat(service.stats(null, null).averageDecisionSeconds()).isNull();
    }

    private CreditRequest pending() {
        return CreditRequest.builder().reference("CR-1").clientId("sub-amina").clientName("Amina")
                .amount(new BigDecimal("50000.00")).durationMonths(24).status(CreditStatus.PENDING)
                .channel(Channel.TELEGRAM).createdAt(Instant.parse("2026-12-10T08:00:00Z")).build();
    }

    private CreditRequest decided(CreditStatus status, Duration delay) {
        CreditRequest request = pending();
        request.setStatus(status);
        request.setDecidedAt(request.getCreatedAt().plus(delay));
        return request;
    }
}
