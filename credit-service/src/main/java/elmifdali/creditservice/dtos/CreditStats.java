package elmifdali.creditservice.dtos;

import java.time.LocalDate;

// averageDecisionSeconds is null when no request of the period has been decided
public record CreditStats(LocalDate from, LocalDate to, long pending, long accepted, long refused, long total,
                          Long averageDecisionSeconds) {
}
