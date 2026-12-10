package elmifdali.creditservice.controllers;

import elmifdali.creditservice.dtos.*;
import elmifdali.creditservice.entities.Channel;
import elmifdali.creditservice.entities.CreditRequest;
import elmifdali.creditservice.entities.CreditStatus;
import elmifdali.creditservice.service.CreditService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/credits")
public class CreditRestController {
    private final CreditService credits;

    public CreditRestController(CreditService credits) {
        this.credits = credits;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditRequest submit(@Valid @RequestBody NewCreditRequest request, @AuthenticationPrincipal Jwt jwt) {
        return credits.submit(Callers.of(jwt), request, Channel.ANGULAR);
    }

    @GetMapping("/mine")
    public List<CreditRequest> mine(@AuthenticationPrincipal Jwt jwt) {
        return credits.mine(Callers.of(jwt));
    }

    @GetMapping
    public List<CreditRequest> all(@RequestParam(required = false) CreditStatus status,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        checkPeriod(from, to);
        return credits.all(status, from, to);
    }

    @GetMapping("/stats")
    public CreditStats stats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        checkPeriod(from, to);
        return credits.stats(from, to);
    }

    @GetMapping("/{reference}")
    public CreditRequest get(@PathVariable String reference, @AuthenticationPrincipal Jwt jwt) {
        return credits.get(reference, Callers.of(jwt));
    }

    @PostMapping("/{reference}/decision")
    public CreditRequest decide(@PathVariable String reference, @Valid @RequestBody DecisionRequest decision,
                                @AuthenticationPrincipal Jwt jwt) {
        return credits.decide(reference, decision, Callers.of(jwt));
    }

    @PostMapping("/{reference}/events/replay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> replay(@PathVariable String reference) {
        return Map.of("eventId", credits.replayDecision(reference));
    }

    private static void checkPeriod(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The start of the period is after its end");
        }
    }
}
