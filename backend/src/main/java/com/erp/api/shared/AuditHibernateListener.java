package com.erp.api.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Table;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.*;
import org.hibernate.internal.SessionFactoryImpl;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.*;

@Component
public class AuditHibernateListener implements PreInsertEventListener, PreUpdateEventListener,
        PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    private static final Set<String> MASKED = Set.of(
            "passwordHash", "securityStamp", "concurrencyStamp", "totpSecret",
            "recoveryCodesJson", "accountNumber", "iban", "ibanHash"
    );

    private final EntityManagerFactory emf;
    private final CurrentUser currentUser;
    private final ObjectMapper mapper;

    public AuditHibernateListener(EntityManagerFactory emf, CurrentUser currentUser, ObjectMapper mapper) {
        this.emf = emf;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @PostConstruct
    public void register() {
        SessionFactoryImpl sf = emf.unwrap(SessionFactoryImpl.class);
        EventListenerRegistry reg = sf.getServiceRegistry().getService(EventListenerRegistry.class);
        if (reg != null) {
            reg.getEventListenerGroup(EventType.PRE_INSERT).appendListener(this);
            reg.getEventListenerGroup(EventType.PRE_UPDATE).appendListener(this);
            reg.getEventListenerGroup(EventType.POST_INSERT).appendListener(this);
            reg.getEventListenerGroup(EventType.POST_UPDATE).appendListener(this);
            reg.getEventListenerGroup(EventType.POST_DELETE).appendListener(this);
        }
    }

    @Override
    public boolean onPreInsert(PreInsertEvent event) {
        if (event.getEntity() instanceof AuditableEntity ent) {
            Instant now = Instant.now();
            Long uid = currentUser.getId();
            if (ent.getCreatedAt() == null) ent.setCreatedAt(now);
            if (ent.getCreatedBy() == null) ent.setCreatedBy(uid);
            setState(event.getPersister(), event.getState(), "createdAt", ent.getCreatedAt());
            setState(event.getPersister(), event.getState(), "createdBy", ent.getCreatedBy());
        }
        return false;
    }

    @Override
    public boolean onPreUpdate(PreUpdateEvent event) {
        if (event.getEntity() instanceof AuditableEntity ent) {
            Instant now = Instant.now();
            Long uid = currentUser.getId();
            ent.setUpdatedAt(now);
            ent.setUpdatedBy(uid);
            setState(event.getPersister(), event.getState(), "updatedAt", now);
            setState(event.getPersister(), event.getState(), "updatedBy", uid);
        }
        return false;
    }

    @Override
    public void onPostInsert(PostInsertEvent event) {
        writeAudit(event.getSession(), event.getPersister(), event.getEntity(), event.getId(), "CREATE", null, event.getState());
    }

    @Override
    public void onPostUpdate(PostUpdateEvent event) {
        writeAudit(event.getSession(), event.getPersister(), event.getEntity(), event.getId(), "UPDATE", event.getOldState(), event.getState());
    }

    @Override
    public void onPostDelete(PostDeleteEvent event) {
        writeAudit(event.getSession(), event.getPersister(), event.getEntity(), event.getId(), "DELETE", event.getDeletedState(), null);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    private void writeAudit(EventSource session, EntityPersister persister, Object entity, Object id, String action, Object[] oldState, Object[] newState) {
        if (entity.getClass().getSimpleName().equals("AuditLog")) return;
        String table = tableName(entity.getClass());
        String recordId = String.valueOf(id);
        String beforeJson = oldState == null ? null : snapshot(persister, oldState);
        String afterJson = newState == null ? null : snapshot(persister, newState);
        Long uid = currentUser.getId();
        String ip = currentUser.getIp();
        Instant now = Instant.now();

        session.doWork(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO platform_audit_log (table_name, record_id, action, before_json, after_json, user_id, ip, at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, table);
                ps.setString(2, recordId);
                ps.setString(3, action);
                if (beforeJson == null) ps.setNull(4, Types.VARCHAR); else ps.setString(4, beforeJson);
                if (afterJson == null) ps.setNull(5, Types.VARCHAR); else ps.setString(5, afterJson);
                if (uid == null) ps.setNull(6, Types.BIGINT); else ps.setLong(6, uid);
                if (ip == null) ps.setNull(7, Types.VARCHAR); else ps.setString(7, ip);
                ps.setTimestamp(8, Timestamp.from(now));
                ps.executeUpdate();
            }
        });
    }

    private String snapshot(EntityPersister persister, Object[] state) {
        String[] names = persister.getPropertyNames();
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < names.length && i < state.length; i++) {
            String name = names[i];
            if (MASKED.contains(name)) {
                map.put(name, "***");
                continue;
            }
            Object val = state[i];
            if (val instanceof Collection<?> || val instanceof Map<?, ?>) continue;
            if (val instanceof AuditableEntity ae) {
                map.put(name, ae.getId());
            } else {
                map.put(name, val);
            }
        }
        try {
            return mapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static void setState(EntityPersister persister, Object[] state, String prop, Object val) {
        String[] names = persister.getPropertyNames();
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(prop)) {
                state[i] = val;
                return;
            }
        }
    }

    private static String tableName(Class<?> cls) {
        Table t = cls.getAnnotation(Table.class);
        return (t != null && !t.name().isEmpty()) ? t.name() : cls.getSimpleName();
    }
}
