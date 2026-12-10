package elmifdali.notificationservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.listener.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:notification-test"})
class NotificationServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
