package com.erp.api.shared;

public interface Notifier {
    void notifyUser(long userId, String subject, String body, String link);
}
