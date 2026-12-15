package com.erp.api.shared;

import org.springframework.stereotype.Component;

@Component
public class NullNotifier implements Notifier {
    @Override
    public void notifyUser(long userId, String subject, String body, String link) {
        // Replaced by @Primary NotificationsModule notifier when active
    }
}
