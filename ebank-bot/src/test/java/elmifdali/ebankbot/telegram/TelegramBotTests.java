package elmifdali.ebankbot.telegram;

import elmifdali.ebankbot.agents.EBankAgent;
import elmifdali.ebankbot.credit.CreditDesk;
import elmifdali.ebankbot.credit.CreditDeskException;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TelegramBotTests {
    private final EBankAgent agent = mock(EBankAgent.class);
    private final CreditDesk credit = mock(CreditDesk.class);
    private final TelegramClient client = mock(TelegramClient.class);

    private Update update(String text) {
        Update update = mock(Update.class, RETURNS_DEEP_STUBS);
        when(update.hasMessage()).thenReturn(true);
        when(update.getMessage().hasText()).thenReturn(true);
        when(update.getMessage().getText()).thenReturn(text);
        when(update.getMessage().getChatId()).thenReturn(42L);
        when(update.getMessage().getFrom().getId()).thenReturn(7L);
        return update;
    }

    @Test
    void sendsTheAnswerOfTheAgentToAnAllowedUser() throws Exception {
        when(agent.chat(any(), eq("telegram:42"))).thenReturn("Trois clients");
        new TelegramBot("token", Set.of("7"), agent, credit, client).consume(update("Liste des clients"));
        verify(client).execute(eq(SendMessage.builder().chatId("42").text("Trois clients").build()));
    }

    @Test
    void refusesEveryoneWhileTheAllowListIsEmpty() {
        when(credit.linkedClient("7")).thenReturn(Optional.empty());
        new TelegramBot("token", Set.of(), agent, credit, client).consume(update("Liste des clients"));
        verifyNoInteractions(agent);
    }

    @Test
    void aLinkedClientDoesNotReachTheAgent() {
        when(credit.linkedClient("7")).thenReturn(Optional.of("Amina Alaoui"));
        String answer = new TelegramDialog(Set.of("99"), agent, credit).answer("7", "42", "Liste des clients");
        assertThat(answer).contains("Amina Alaoui");
        verifyNoInteractions(agent);
    }

    @Test
    void linksWithTheSenderIdGivenByTelegram() {
        when(credit.linkAccount("ABCD2345", "7")).thenReturn("Amina Alaoui");
        TelegramDialog dialog = new TelegramDialog(Set.of(), agent, credit);
        assertThat(dialog.answer("7", "42", "/link ABCD2345")).contains("lié à E-Bank", "Amina Alaoui");
        assertThat(dialog.answer("7", "42", "/start ABCD2345")).contains("Amina Alaoui");
        verify(credit, times(2)).linkAccount("ABCD2345", "7");
    }

    @Test
    void showsTheRefusalOfCreditService() {
        when(credit.linkAccount(any(), any())).thenThrow(new CreditDeskException("This code has expired: create a new one in E-Bank"));
        assertThat(new TelegramDialog(Set.of(), agent, credit).answer("7", "42", "/link OLDCODE1")).contains("expired");
    }

    @Test
    void explainsHowToLinkAnUnknownUser() {
        when(credit.linkedClient("7")).thenReturn(Optional.empty());
        assertThat(new TelegramDialog(Set.of(), agent, credit).answer("7", "42", "/start")).contains("/link CODE");
    }
}
