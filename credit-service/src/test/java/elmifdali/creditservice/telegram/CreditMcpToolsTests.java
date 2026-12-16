package elmifdali.creditservice.telegram;

import elmifdali.creditservice.dtos.Requester;
import elmifdali.creditservice.entities.Channel;
import elmifdali.creditservice.entities.CreditStatus;
import elmifdali.creditservice.mcp.CreditMcpTools;
import elmifdali.creditservice.repository.CreditRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"eureka.client.enabled=false", "credit.outbox.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:credit-mcp-test", "spring.kafka.admin.auto-create=false"})
class CreditMcpToolsTests {
    @Autowired
    CreditMcpTools tools;
    @Autowired
    TelegramLinkService links;
    @Autowired
    CreditRequestRepository requests;

    @Test
    void recordsTheRequestForTheLinkedClientWithTheTelegramChannel() {
        Requester amina = new Requester(UUID.randomUUID().toString(), "Amina Alaoui", "amina@example.com", false);
        links.link(links.newCode(amina).getCode(), "5001");

        var submitted = tools.submitCreditRequest("5001", new BigDecimal("50000"), 24);
        var saved = requests.findByReference(submitted.reference()).orElseThrow();
        assertThat(saved.getClientId()).isEqualTo(amina.id());
        assertThat(saved.getChannel()).isEqualTo(Channel.TELEGRAM);
        assertThat(saved.getStatus()).isEqualTo(CreditStatus.PENDING);
    }

    @Test
    void refusesAnUnlinkedTelegramAccountAndCreatesNothing() {
        long before = requests.count();
        assertThatThrownBy(() -> tools.submitCreditRequest("5999", new BigDecimal("50000"), 24))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        assertThat(requests.count()).isEqualTo(before);
    }

    @Test
    void appliesTheRulesOfTheWebForm() {
        Requester amina = new Requester(UUID.randomUUID().toString(), "Amina Alaoui", "amina@example.com", false);
        links.link(links.newCode(amina).getCode(), "5002");
        long before = requests.count();
        assertThatThrownBy(() -> tools.submitCreditRequest("5002", new BigDecimal("10"), 24)).hasMessageContaining("at least 1000");
        assertThatThrownBy(() -> tools.submitCreditRequest("5002", new BigDecimal("5000"), 400)).hasMessageContaining("at most 360");
        assertThat(requests.count()).isEqualTo(before);
    }
}
