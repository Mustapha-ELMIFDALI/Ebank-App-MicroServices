package elmifdali.ebankbot.telegram;

import elmifdali.ebankbot.agents.EBankAgent;
import elmifdali.ebankbot.credit.CreditDesk;
import elmifdali.ebankbot.credit.CreditDeskException;
import org.springframework.ai.chat.prompt.Prompt;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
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
    private final CreditConversation conversation;

    TelegramDialog(Set<String> allowedUsers, EBankAgent agent, CreditDesk credit) {
        this(allowedUsers, agent, credit, Clock.systemUTC());
    }

    TelegramDialog(Set<String> allowedUsers, EBankAgent agent, CreditDesk credit, Clock clock) {
        this.allowedUsers = allowedUsers;
        this.agent = agent;
        this.credit = credit;
        this.conversation = new CreditConversation(clock);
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
            if (command.equals("/credit")) return startCredit(userId, argument);
            if (command.equals("/annuler")) return cancel(userId);
            if (command.equals("/mesdemandes") || command.equals("/suivi")) return myRequests(userId);
            Optional<CreditConversation.Draft> draft = conversation.draft(userId);
            if (draft.isPresent() && !command.startsWith("/")) return continueCredit(userId, draft.get(), message);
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
        return """
                Commandes :
                /credit : demander un crédit (exemple : /credit 50000 24)
                /mesdemandes : voir le statut de vos demandes
                /annuler : abandonner la demande en cours
                /aide : cette aide""";
    }

    // ---- credit request: amount, duration, summary, then an explicit "oui" ----

    private String startCredit(String userId, String argument) {
        Optional<String> name = linked(userId);
        if (name.isEmpty()) return NOT_LINKED;
        CreditConversation.Draft draft = conversation.start();
        conversation.save(userId, draft);
        if (argument.isBlank()) return "Nouvelle demande de crédit pour " + name.get() + ".\n\n" + askAmount();
        // "/credit 50000 24": both answers at once
        String[] parts = argument.split("\\s+(?=\\d+\\s*(mois|ans?)?\\s*$)", 2);
        String reply = continueCredit(userId, draft, parts[0]);
        Optional<CreditConversation.Draft> next = conversation.draft(userId);
        if (parts.length == 2 && next.isPresent() && next.get().step() == CreditConversation.Step.DURATION) {
            return continueCredit(userId, next.get(), parts[1]);
        }
        return reply;
    }

    private String continueCredit(String userId, CreditConversation.Draft draft, String text) {
        return switch (draft.step()) {
            case AMOUNT -> {
                Optional<BigDecimal> amount = CreditConversation.amountOf(text);
                if (amount.isEmpty() || !CreditConversation.inRange(amount.get())) {
                    yield "Montant non valide. " + askAmount();
                }
                conversation.save(userId, draft.next(CreditConversation.Step.DURATION, amount.get(), null, conversation.now()));
                yield "Montant : " + CreditConversation.mad(amount.get()) + ".\nSur combien de mois ? Entre 3 et 360 (exemple : 24 ou 2 ans).";
            }
            case DURATION -> {
                Optional<Integer> months = CreditConversation.monthsOf(text);
                if (months.isEmpty() || !CreditConversation.inRange(months.get())) {
                    yield "Durée non valide. Indiquez un nombre de mois entre 3 et 360.";
                }
                conversation.save(userId, draft.next(CreditConversation.Step.CONFIRM, draft.amount(), months.get(), conversation.now()));
                yield summary(draft.amount(), months.get());
            }
            case CONFIRM -> {
                if (CreditConversation.isNo(text)) yield cancel(userId);
                if (!CreditConversation.isYes(text)) {
                    yield "Répondez « oui » pour envoyer la demande, ou « non » pour l'annuler.";
                }
                // the only place where a request is sent, and only with the Telegram id of the sender
                conversation.forget(userId);
                String reference = credit.submitCreditRequest(userId, draft.amount(), draft.months());
                yield "Demande enregistrée. Référence : " + reference + "\nStatut : en attente de la décision d'un conseiller."
                        + "\nVous la retrouvez dans E-Bank, page Credit.";
            }
        };
    }

    // ---- extension: the status of the client's own requests ----

    private String myRequests(String userId) {
        if (linked(userId).isEmpty()) return NOT_LINKED;
        List<Map<String, Object>> requests = credit.myCreditRequests(userId);
        if (requests.isEmpty()) return "Vous n'avez encore aucune demande de crédit. Envoyez /credit pour en faire une.";
        StringBuilder text = new StringBuilder("Vos demandes de crédit (" + requests.size() + ") :");
        for (Map<String, Object> r : requests.subList(0, Math.min(10, requests.size()))) {
            text.append("\n\n").append(r.get("reference")).append(" (").append(channelOf(r.get("channel"))).append(")")
                    .append("\n").append(CreditConversation.mad(new BigDecimal(String.valueOf(r.get("amount")))))
                    .append(" sur ").append(r.get("durationMonths")).append(" mois")
                    .append("\nStatut : ").append(statusOf(r.get("status")));
            if (r.get("reason") != null) text.append("\nMotif : ").append(r.get("reason"));
        }
        if (requests.size() > 10) text.append("\n\nLes autres sont dans E-Bank, page Credit.");
        return text.toString();
    }

    static String statusOf(Object status) {
        return switch (String.valueOf(status)) {
            case "PENDING" -> "en attente";
            case "ACCEPTED" -> "acceptée";
            case "REFUSED" -> "refusée";
            default -> String.valueOf(status).toLowerCase(Locale.ROOT);
        };
    }

    private static String channelOf(Object channel) {
        return "TELEGRAM".equals(String.valueOf(channel)) ? "Telegram" : "web";
    }

    private String cancel(String userId) {
        boolean had = conversation.draft(userId).isPresent();
        conversation.forget(userId);
        return had ? "Demande annulée. Rien n'a été envoyé." : "Aucune demande en cours.";
    }

    private static String askAmount() {
        return "Quel montant souhaitez-vous emprunter ? Entre 1 000 et 2 000 000 MAD (exemple : 50000).";
    }

    static String summary(BigDecimal amount, int months) {
        return "Récapitulatif de votre demande :\n- Montant : " + CreditConversation.mad(amount)
                + "\n- Durée : " + months + " mois\n\nRépondez « oui » pour l'envoyer, ou « non » pour l'annuler.";
    }

    private Optional<String> linked(String userId) {
        return credit.linkedClient(userId);
    }
}
