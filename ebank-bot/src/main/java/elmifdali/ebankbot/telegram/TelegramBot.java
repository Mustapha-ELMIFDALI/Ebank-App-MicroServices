package elmifdali.ebankbot.telegram;

import elmifdali.ebankbot.agents.EBankAgent;
import elmifdali.ebankbot.channels.ChannelText;
import elmifdali.ebankbot.credit.CreditDesk;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendChatAction;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.Set;

// Created only when TELEGRAM_BOT_TOKEN has a value
@Component
@ConditionalOnExpression("!'${telegram.bot.token:}'.isBlank()")
public class TelegramBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final int MESSAGE_LIMIT = 4096;

    private final String token;
    private final TelegramDialog dialog;
    private final TelegramClient client;
    private TelegramBotsLongPollingApplication polling;

    @Autowired
    public TelegramBot(@Value("${telegram.bot.token}") String token,
                       @Value("${telegram.bot.allowed-users:}") Set<String> allowedUsers,
                       EBankAgent agent, CreditDesk credit) {
        this(token, allowedUsers, agent, credit, new OkHttpTelegramClient(token));
    }

    TelegramBot(String token, Set<String> allowedUsers, EBankAgent agent, CreditDesk credit, TelegramClient client) {
        this.token = token;
        // the agent knows every customer: only the ids of TELEGRAM_ALLOWED_USERS talk to it.
        // Linked clients use the credit commands, for their own requests only.
        this.dialog = new TelegramDialog(allowedUsers, agent, credit);
        this.client = client;
    }

    @PostConstruct
    void subscribe() {
        try {
            polling = new TelegramBotsLongPollingApplication();
            polling.registerBot(token, this);
            log.info("Telegram bot is listening");
        } catch (Exception e) {
            // a bad token must not stop the web chatbot
            log.error("Telegram is disabled, check TELEGRAM_BOT_TOKEN ({})", e.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void unsubscribe() throws Exception {
        if (polling != null) polling.close();
    }

    @Override
    public void consume(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) return;
        var message = update.getMessage();
        String chatId = String.valueOf(message.getChatId());
        try {
            client.execute(SendChatAction.builder().chatId(chatId).action("typing").build());
            String userId = String.valueOf(message.getFrom().getId());
            send(chatId, dialog.answer(userId, chatId, message.getText()));
        } catch (Exception e) {
            log.error("Telegram message not handled ({})", e.getClass().getSimpleName());
        }
    }

    private void send(String chatId, String text) throws TelegramApiException {
        for (String part : ChannelText.split(ChannelText.plain(text), MESSAGE_LIMIT)) {
            client.execute(SendMessage.builder().chatId(chatId).text(part).build());
        }
    }
}
