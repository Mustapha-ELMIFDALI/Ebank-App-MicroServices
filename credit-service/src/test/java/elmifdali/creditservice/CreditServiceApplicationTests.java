package elmifdali.creditservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"eureka.client.enabled=false", "credit.outbox.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:credit-test", "spring.kafka.admin.auto-create=false"})
class CreditServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
