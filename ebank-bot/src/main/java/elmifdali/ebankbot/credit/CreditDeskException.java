package elmifdali.ebankbot.credit;

// A refusal of credit-service, with a message that can be shown to the client
public class CreditDeskException extends RuntimeException {
    public CreditDeskException(String message) {
        super(message);
    }
}
