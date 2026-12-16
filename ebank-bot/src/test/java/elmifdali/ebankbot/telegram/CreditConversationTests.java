package elmifdali.ebankbot.telegram;

import elmifdali.ebankbot.agents.EBankAgent;
import elmifdali.ebankbot.credit.CreditDesk;
import elmifdali.ebankbot.credit.CreditDeskException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CreditConversationTests {
    private final EBankAgent agent = mock(EBankAgent.class);
    private final CreditDesk credit = mock(CreditDesk.class);
    private final MovableClock clock = new MovableClock();
    private TelegramDialog dialog;

    @BeforeEach
    void linkedClient() {
        when(credit.linkedClient("7")).thenReturn(Optional.of("Amina Alaoui"));
        when(credit.submitCreditRequest(any(), any(), anyInt())).thenReturn("CR-20261216-ABCD23");
        dialog = new TelegramDialog(Set.of(), agent, credit, clock);
    }

    private String say(String text) {
        return dialog.answer("7", "42", text);
    }

    @Test
    void collectsTheAmountAndTheDurationThenWaitsForOui() {
        assertThat(say("/credit")).contains("Amina Alaoui", "Quel montant");
        assertThat(say("50 000")).contains("50 000,00 MAD", "combien de mois");
        assertThat(say("24 mois")).contains("Récapitulatif", "50 000,00 MAD", "24 mois", "« oui »");
        verify(credit, never()).submitCreditRequest(any(), any(), anyInt());

        assertThat(say("Oui")).contains("Demande enregistrée", "CR-20261216-ABCD23");
        verify(credit).submitCreditRequest("7", new BigDecimal("50000"), 24);
        // the draft is gone: a second "oui" sends nothing
        say("oui");
        verify(credit, times(1)).submitCreditRequest(any(), any(), anyInt());
    }

    @Test
    void acceptsBothAnswersInTheCommand() {
        assertThat(say("/credit 75000 3 ans")).contains("Récapitulatif", "75 000,00 MAD", "36 mois");
        say("oui");
        verify(credit).submitCreditRequest("7", new BigDecimal("75000"), 36);
    }

    @Test
    void anythingButOuiIsNotAConfirmation() {
        say("/credit 50000 24");
        assertThat(say("ok")).contains("Répondez « oui »");
        assertThat(say("peut-être")).contains("Répondez « oui »");
        verify(credit, never()).submitCreditRequest(any(), any(), anyInt());
    }

    @Test
    void nonOrAnnulerSendsNothing() {
        say("/credit 50000 24");
        assertThat(say("non")).contains("Rien n'a été envoyé");
        say("/credit 50000");
        assertThat(say("/annuler")).contains("Rien n'a été envoyé");
        assertThat(say("oui")).doesNotContain("Demande enregistrée");
        verify(credit, never()).submitCreditRequest(any(), any(), anyInt());
    }

    @Test
    void anInterruptedConversationExpiresWithoutARequest() {
        say("/credit 50000 24");
        clock.advance(CreditConversation.LIFETIME.plusSeconds(1));
        assertThat(say("oui")).doesNotContain("Demande enregistrée");
        verify(credit, never()).submitCreditRequest(any(), any(), anyInt());
    }

    @Test
    void refusesValuesOutsideTheRules() {
        say("/credit");
        assertThat(say("500")).contains("Montant non valide");
        assertThat(say("3 000 000")).contains("Montant non valide");
        assertThat(say("deux mille")).contains("Montant non valide");
        say("50000");
        assertThat(say("400")).contains("Durée non valide");
        assertThat(say("2")).contains("Durée non valide");
    }

    @Test
    void anUnlinkedTelegramAccountCannotStart() {
        when(credit.linkedClient("8")).thenReturn(Optional.empty());
        assertThat(dialog.answer("8", "43", "/credit 50000 24")).contains("/link CODE");
        verify(credit, never()).submitCreditRequest(any(), any(), anyInt());
    }

    @Test
    void showsTheRefusalOfCreditService() {
        when(credit.submitCreditRequest(any(), any(), anyInt())).thenThrow(new CreditDeskException(
                "This Telegram account is not linked to an E-Bank client"));
        say("/credit 50000 24");
        assertThat(say("oui")).contains("not linked");
    }

    @Test
    void readsAmountsAndDurationsTheWayPeopleWriteThem() {
        assertThat(CreditConversation.amountOf("50000")).contains(new BigDecimal("50000"));
        assertThat(CreditConversation.amountOf("50 000 MAD")).contains(new BigDecimal("50000"));
        assertThat(CreditConversation.amountOf("50.000")).contains(new BigDecimal("50000"));
        assertThat(CreditConversation.amountOf("1234,56")).contains(new BigDecimal("1234.56"));
        assertThat(CreditConversation.amountOf("50k")).contains(new BigDecimal("50000"));
        assertThat(CreditConversation.monthsOf("24")).contains(24);
        assertThat(CreditConversation.monthsOf("2 ans")).contains(24);
        assertThat(CreditConversation.isYes("Oui !")).isTrue();
        assertThat(CreditConversation.isYes("ouii")).isFalse();
    }

    @Test
    void listsTheStatusOfTheClientsOwnRequests() {
        when(credit.myCreditRequests("7")).thenReturn(List.of(
                Map.of("reference", "CR-20261216-TTTTT2", "status", "REFUSED", "amount", 50000, "durationMonths", 24,
                        "channel", "TELEGRAM", "reason", "Revenus insuffisants"),
                Map.of("reference", "CR-20261215-WWWWW3", "status", "PENDING", "amount", 12000.5, "durationMonths", 12, "channel", "ANGULAR")));
        assertThat(say("/mesdemandes")).contains("(2)", "CR-20261216-TTTTT2 (Telegram)", "50 000,00 MAD sur 24 mois",
                "Statut : refusée", "Motif : Revenus insuffisants", "CR-20261215-WWWWW3 (web)", "12 000,50 MAD", "Statut : en attente");
        verify(credit).myCreditRequests("7");
    }

    @Test
    void anUnlinkedAccountHasNoRequestsToTrack() {
        when(credit.linkedClient("8")).thenReturn(Optional.empty());
        assertThat(dialog.answer("8", "43", "/mesdemandes")).contains("/link CODE");
        verify(credit, never()).myCreditRequests(any());
    }

    static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-16T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
