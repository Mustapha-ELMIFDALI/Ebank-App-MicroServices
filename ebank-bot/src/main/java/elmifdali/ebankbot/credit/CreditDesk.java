package elmifdali.ebankbot.credit;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// The MCP tools of credit-service, called by the Telegram bot's code. The MCP client is built here and
// is not a Spring bean on purpose: the Gemini agent never receives these tools, so it can neither link an
// account nor submit a request on its own. The Telegram user id always comes from the update Telegram sent.
@Component
public class CreditDesk {
    private static final Logger log = LoggerFactory.getLogger(CreditDesk.class);
    static final String UNAVAILABLE = "Le service de crédit est momentanément indisponible. Réessayez dans un instant.";

    private final String url;
    private final ServiceToken token;
    private final JsonMapper json = JsonMapper.builder().build();
    private McpSyncClient client;

    public CreditDesk(@Value("${credit.mcp.url}") String url, ServiceToken token) {
        this.url = url;
        this.token = token;
    }

    public String linkAccount(String code, String telegramUserId) {
        Map<String, Object> answer = call("linkTelegramAccount", Map.of("code", code, "telegramUserId", telegramUserId));
        return String.valueOf(answer.get("clientName"));
    }

    // Empty when the account is not linked
    public Optional<String> linkedClient(String telegramUserId) {
        Map<String, Object> answer = call("getTelegramLink", Map.of("telegramUserId", telegramUserId));
        return Boolean.TRUE.equals(answer.get("linked")) ? Optional.of(String.valueOf(answer.get("clientName"))) : Optional.empty();
    }

    // Called only after the client answered "oui" to the summary
    public String submitCreditRequest(String telegramUserId, BigDecimal amount, int durationMonths) {
        Map<String, Object> answer = call("submitCreditRequest",
                Map.of("telegramUserId", telegramUserId, "amount", amount, "durationMonths", durationMonths));
        return String.valueOf(answer.get("reference"));
    }

    // The linked client's own requests, newest first (extension: tracking from Telegram)
    public List<Map<String, Object>> myCreditRequests(String telegramUserId) {
        Map<String, Object> answer = call("getMyCreditRequests", Map.of("telegramUserId", telegramUserId));
        if (!(answer.get("requests") instanceof List<?> list)) return List.of();
        return list.stream().filter(Map.class::isInstance).map(item -> copy((Map<?, ?>) item)).toList();
    }

    Map<String, Object> call(String tool, Map<String, Object> arguments) {
        McpSchema.CallToolResult result;
        try {
            result = connection().callTool(new McpSchema.CallToolRequest(tool, arguments));
        } catch (RuntimeException first) {
            // credit-service restarted or the session ended: one new connection, then give up
            reset();
            try {
                result = connection().callTool(new McpSchema.CallToolRequest(tool, arguments));
            } catch (RuntimeException e) {
                reset();
                log.error("credit-service MCP tool {} failed ({}: {})", tool, e.getClass().getSimpleName(), e.getMessage());
                throw new CreditDeskException(UNAVAILABLE);
            }
        }
        String text = result.content() == null ? "" : result.content().stream()
                .filter(c -> c instanceof McpSchema.TextContent)
                .map(c -> ((McpSchema.TextContent) c).text()).findFirst().orElse("");
        if (Boolean.TRUE.equals(result.isError())) throw new CreditDeskException(refusal(text));
        if (result.structuredContent() instanceof Map<?, ?> map) return copy(map);
        return copy(json.readValue(text, Map.class));
    }

    // "403 FORBIDDEN \"reason\"" from a ResponseStatusException keeps only the reason
    static String refusal(String text) {
        int start = text.indexOf('"'), end = text.lastIndexOf('"');
        return start >= 0 && end > start ? text.substring(start + 1, end) : (text.isBlank() ? UNAVAILABLE : text);
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> copy = new LinkedHashMap<>();
        map.forEach((k, v) -> copy.put(String.valueOf(k), v));
        return copy;
    }

    private synchronized McpSyncClient connection() {
        if (client == null) {
            HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(url)
                    .httpRequestCustomizer((request, method, uri, body, context) ->
                            request.header("Authorization", "Bearer " + token.value()))
                    .build();
            McpSyncClient fresh = McpClient.sync(transport)
                    .requestTimeout(Duration.ofSeconds(20))
                    .clientInfo(new McpSchema.Implementation("ebank-bot-telegram", "1.0"))
                    .build();
            fresh.initialize();
            client = fresh;
        }
        return client;
    }

    private synchronized void reset() {
        if (client != null) {
            try {
                client.closeGracefully();
            } catch (RuntimeException ignored) {
                // already gone
            }
            client = null;
        }
    }
}
