package com.erp.api.modules.notifications;

import com.erp.api.shared.Notifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Service
@Primary
public class NotificationService implements Notifier {
    private final NotificationRepository repo;
    private final EmailSender emailSender;
    private final String smtpHost;

    public NotificationService(
            NotificationRepository repo,
            EmailSender emailSender,
            @Value("${spring.mail.host:}") String smtpHost
    ) {
        this.repo = repo;
        this.emailSender = emailSender;
        this.smtpHost = smtpHost;
    }

    @Override
    public void notifyUser(long userId, String subject, String body, String link) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setSubject(subject);
        n.setBody(body);
        n.setLink(link);
        repo.save(n);
        if (smtpHost == null || smtpHost.isBlank()) return;
        emailSender.send(n.getId());
    }
}
