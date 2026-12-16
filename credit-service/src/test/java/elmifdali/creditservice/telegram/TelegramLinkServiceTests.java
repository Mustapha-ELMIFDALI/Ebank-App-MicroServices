package elmifdali.creditservice.telegram;

import elmifdali.creditservice.dtos.Requester;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"eureka.client.enabled=false", "credit.outbox.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:telegram-link-test", "spring.kafka.admin.auto-create=false"})
class TelegramLinkServiceTests {
    @Autowired
    TelegramLinkService service;
    @Autowired
    TelegramLinkCodeRepository codes;
    @Autowired
    TelegramLinkRepository links;

    private static Requester client() {
        String id = UUID.randomUUID().toString();
        return new Requester(id, "Amina Alaoui", "amina@example.com", false);
    }

    @Test
    void aCodeLinksTheTelegramAccountOnce() {
        Requester amina = client();
        String code = service.newCode(amina).getCode();
        assertThat(code).matches("[A-Z2-9]{8}");

        TelegramLink link = service.link(code.toLowerCase(), "1001");
        assertThat(link.getClientId()).isEqualTo(amina.id());
        assertThat(service.clientOf("1001").id()).isEqualTo(amina.id());
        assertThatThrownBy(() -> service.link(code, "1002")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    }

    @Test
    void anExpiredCodeIsRefusedAndSpent() {
        Requester amina = client();
        Clock later = Clock.offset(Clock.systemUTC(), Duration.ofMinutes(11));
        TelegramLinkService afterTenMinutes = new TelegramLinkService(codes, links, Duration.ofMinutes(10), later);
        String code = service.newCode(amina).getCode();
        assertThatThrownBy(() -> afterTenMinutes.link(code, "2001")).hasMessageContaining("410");
        assertThat(codes.findById(code)).isEmpty();
        assertThat(service.linkOf("2001")).isEmpty();
    }

    @Test
    void aNewCodeReplacesThePreviousOne() {
        Requester amina = client();
        String first = service.newCode(amina).getCode();
        String second = service.newCode(amina).getCode();
        assertThat(codes.findById(first)).isEmpty();
        assertThat(codes.findById(second)).isPresent();
    }

    @Test
    void oneTelegramAccountPerClientAndOneClientPerTelegramAccount() {
        Requester amina = client(), youssef = client();
        service.link(service.newCode(amina).getCode(), "3001");
        service.link(service.newCode(amina).getCode(), "3002");
        assertThat(service.linkOf("3001")).isEmpty();
        assertThat(service.clientOf("3002").id()).isEqualTo(amina.id());

        service.link(service.newCode(youssef).getCode(), "3002");
        assertThat(service.clientOf("3002").id()).isEqualTo(youssef.id());
        assertThat(service.linkOfClient(amina.id())).isEmpty();
    }

    @Test
    void anUnlinkedTelegramAccountHasNoClient() {
        assertThatThrownBy(() -> service.clientOf("4001")).hasMessageContaining("403");
        assertThatThrownBy(() -> service.link("ABCDEFGH", "not-a-number")).hasMessageContaining("400");
        Requester amina = client();
        service.link(service.newCode(amina).getCode(), "4002");
        service.unlink(amina.id());
        assertThat(service.linkOf("4002")).isEmpty();
    }
}
