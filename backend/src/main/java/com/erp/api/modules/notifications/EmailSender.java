package com.erp.api.modules.notifications;

import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class EmailSender {
    private final NotificationRepository repo;
    private final AppUserRepository users;
    private final JavaMailSender mailSender;
    private final String fromAddress;

    public EmailSender(
            NotificationRepository repo,
            AppUserRepository users,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${erp.smtp.from:erp@localhost}") String fromAddress
    ) {
        this.repo = repo;
        this.users = users;
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void send(long notificationId) {
        Notification n = repo.findById(notificationId).orElse(null);
        if (n == null || mailSender == null) return;
        try {
            String to = users.findById(n.getUserId()).map(AppUser::getEmail).orElse(null);
            if (to == null || to.isBlank()) throw new IllegalStateException("User has no email address.");
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(fromAddress);
            msg.setTo(to);
            msg.setSubject(n.getSubject());
            msg.setText(n.getBody());
            mailSender.send(msg);
            n.setEmailedAt(Instant.now());
            n.setEmailError(null);
            repo.save(n);
        } catch (Exception ex) {
            recordError(notificationId, ex);
        }
    }

    public void recordError(long notificationId, Exception ex) {
        Notification n = repo.findById(notificationId).orElse(null);
        if (n == null) return;
        String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        n.setEmailError(msg.length() > 500 ? msg.substring(0, 500) : msg);
        repo.save(n);
    }
}
