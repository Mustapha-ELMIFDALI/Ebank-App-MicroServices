package elmifdali.creditservice.mcp;

import elmifdali.creditservice.telegram.TelegramLink;
import elmifdali.creditservice.telegram.TelegramLinkService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

// Only ebank-bot reaches /mcp, with its Keycloak service account. telegramUserId is the sender id
// that Telegram gives the bot, never a value typed in the chat.
@Component
public class TelegramMcpTools {
    private final TelegramLinkService links;

    public TelegramMcpTools(TelegramLinkService links) {
        this.links = links;
    }

    public record LinkedClient(boolean linked, String clientName) {
    }

    @McpTool(name = "linkTelegramAccount", description = "Link a Telegram account to the E-Bank client who created the one-time code in the web application")
    public LinkedClient linkTelegramAccount(
            @McpToolParam(description = "The one-time code shown in E-Bank, page Credit") String code,
            @McpToolParam(description = "The numeric Telegram user id of the sender") String telegramUserId) {
        TelegramLink link = links.link(code, telegramUserId);
        return new LinkedClient(true, link.getClientName());
    }

    @McpTool(name = "getTelegramLink", description = "Tell whether a Telegram account is linked to an E-Bank client, and to whom")
    public LinkedClient getTelegramLink(@McpToolParam(description = "The numeric Telegram user id of the sender") String telegramUserId) {
        return links.linkOf(telegramUserId).map(link -> new LinkedClient(true, link.getClientName()))
                .orElse(new LinkedClient(false, null));
    }
}
