package elmifdali.ebankbot.telegram;

import elmifdali.ebankbot.agents.EBankAgent;
import elmifdali.ebankbot.credit.CreditDesk;
import elmifdali.ebankbot.credit.CreditDeskException;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

// What the bot answers to one Telegram message. The sender id is the one Telegram put in the update.
class TelegramDialog {
    static final String NOT_LINKED = """
            Ce compte Telegram n'est pas encore lié à E-Bank.
            1. Connectez-vous à E-Bank, page Credit, et cliquez sur « Link Telegram ».
            2. Envoyez ici : /link CODE""";

    private final Set<String> allowedUsers;
    private final EBankAgent agent;
    private final CreditDesk credit;

    TelegramDialog(Set<String> allowedUsers, EBankAgent agent, CreditDesk credit) {
        this.allowedUsers = allowedUsers;
        this.agent = agent;
        this.credit = credit;
    }

    String answer(String userId, String chatId, String text) {
        String message = text.strip();
        String command = message.split("\\s+", 2)[0].toLowerCase(Locale.ROOT).replaceFirst("@.*$", "");
        String argument = message.contains(" ") ? message.substring(message.indexOf(' ') + 1).strip() : "";
        try {
            // "Open Telegram" in E-Bank sends /start CODE
            if ((command.equals("/link") || command.equals("/start")) && !argument.isEmpty()) return link(argument, userId);
            if (command.equals("/link")) return "Envoyez le code affiché dans E-Bank : /link CODE";
            if (command.equals("/start") || command.equals("/aide") || command.equals("/help")) return help(userId);
            if (allowedUsers.contains(userId)) return agent.chat(new Prompt(message), "telegram:" + chatId);
            return linked(userId).isPresent() ? help(userId) : NOT_LINKED + "\n\nVotre identifiant Telegram est " + userId + ".";
        } catch (CreditDeskException e) {
            return e.getMessage();
        }
    }

    private String link(String code, String userId) {
        String name = credit.linkAccount(code, userId);
        return "Votre compte Telegram est maintenant lié à E-Bank, au nom de " + name + ".\n\n" + commands();
    }

    private String help(String userId) {
        Optional<String> name = linked(userId);
        String start = "Bonjour, je suis l'assistant E-Bank.";
        if (name.isEmpty()) return start + "\n\n" + NOT_LINKED;
        String agentLine = allowedUsers.contains(userId) ? "\nPosez aussi vos questions sur les clients et les comptes." : "";
        return start + " Compte lié : " + name.get() + ".\n\n" + commands() + agentLine;
    }

    static String commands() {
        return "Commandes :\n/aide : cette aide";
    }

    private Optional<String> linked(String userId) {
        return credit.linkedClient(userId);
    }
}
