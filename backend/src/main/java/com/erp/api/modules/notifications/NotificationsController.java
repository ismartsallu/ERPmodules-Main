package com.erp.api.modules.notifications;

import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.NotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationsController {
    private final NotificationRepository repo;
    private final CurrentUser currentUser;

    public NotificationsController(NotificationRepository repo, CurrentUser currentUser) {
        this.repo = repo;
        this.currentUser = currentUser;
    }

    public record NotificationDto(long id, String subject, String body, String link, boolean isRead, Instant createdAt) {}

    public record NotificationListResponse(List<NotificationDto> items, long unread) {}

    private long uid() {
        Long id = currentUser.getId();
        if (id == null) throw new ForbiddenException();
        return id;
    }

    @GetMapping({"", "/"})
    public NotificationListResponse list(@RequestParam(required = false) Boolean unreadOnly) {
        long u = uid();
        List<Notification> rows = Boolean.TRUE.equals(unreadOnly)
                ? repo.findTop50ByUserIdAndIsReadFalseOrderByCreatedAtDesc(u)
                : repo.findTop50ByUserIdOrderByCreatedAtDesc(u);
        List<NotificationDto> items = rows.stream()
                .map(n -> new NotificationDto(n.getId(), n.getSubject(), n.getBody(), n.getLink(), n.isRead(), n.getCreatedAt()))
                .toList();
        return new NotificationListResponse(items, repo.countByUserIdAndIsReadFalse(u));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable long id) {
        Notification n = repo.findByIdAndUserId(id, uid()).orElseThrow(NotFoundException::new);
        if (!n.isRead()) {
            n.setRead(true);
            repo.save(n);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> markAllRead() {
        List<Notification> unread = repo.findByUserIdAndIsReadFalse(uid());
        if (!unread.isEmpty()) {
            unread.forEach(n -> n.setRead(true));
            repo.saveAll(unread);
        }
        return ResponseEntity.noContent().build();
    }
}
