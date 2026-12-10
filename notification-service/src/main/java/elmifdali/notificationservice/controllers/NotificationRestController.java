package elmifdali.notificationservice.controllers;

import elmifdali.notificationservice.entities.Notification;
import elmifdali.notificationservice.service.NotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/notifications")
public class NotificationRestController {
    private final NotificationService notifications;

    public NotificationRestController(NotificationService notifications) {
        this.notifications = notifications;
    }

    // Only the caller's own notifications, whoever asks
    @GetMapping("/mine")
    public List<Notification> mine(@AuthenticationPrincipal Jwt jwt) {
        return notifications.mine(jwt.getSubject());
    }

    @PostMapping("/{id}/seen")
    public Notification seen(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return notifications.markSeen(id, jwt.getSubject());
    }
}
