package com.gnurt.erp.modules.notifications.application;

import com.gnurt.erp.modules.notifications.api.dto.NotificationDtos.NotificationDto;
import com.gnurt.erp.modules.notifications.domain.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Server-Sent Events (SSE) registry pushing notifications in real time (issue #109).
 * Heartbeat comments are sent every 30 seconds to keep proxies from closing idle streams.
 */
@Service
public class NotificationSseService implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(NotificationSseService.class);
    private static final long HEARTBEAT_SECONDS = 30L;

    private final Map<UUID, List<Subscriber>> subscribers = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "notification-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    public NotificationSseService() {
        scheduler.scheduleAtFixedRate(this::heartbeat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    public SseEmitter subscribe(UUID userId, Set<String> roles) {
        SseEmitter emitter = new SseEmitter(30L * 60L * 1000L);
        Subscriber subscriber = new Subscriber(userId, roles, emitter);
        subscribers.computeIfAbsent(userId, key -> new CopyOnWriteArrayList<>()).add(subscriber);
        Runnable cleanup = () -> remove(userId, subscriber);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(error -> cleanup.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException ex) {
            cleanup.run();
        }
        return emitter;
    }

    /** Pushes a notification to every subscriber addressed by user id or role. */
    public void push(Notification notification) {
        if (subscribers.isEmpty()) {
            return;
        }
        NotificationDto dto = new NotificationDto(notification.getId(), notification.getSeverity(),
                notification.getTitle(), notification.getBody(), notification.getEntityType(),
                notification.getEntityId(), notification.isRead(), notification.getReadAt(),
                notification.getCreatedAt());
        for (List<Subscriber> list : subscribers.values()) {
            for (Subscriber subscriber : list) {
                boolean matches = (notification.getRecipientUserId() != null
                        && notification.getRecipientUserId().equals(subscriber.userId()))
                        || (notification.getRoleCode() != null
                        && subscriber.roles().contains(notification.getRoleCode()));
                if (matches) {
                    send(subscriber, dto);
                }
            }
        }
    }

    private void send(Subscriber subscriber, NotificationDto dto) {
        try {
            subscriber.emitter().send(SseEmitter.event().name("notification").data(dto));
        } catch (Exception ex) {
            log.debug("Removing broken SSE subscriber: {}", ex.getMessage());
            remove(subscriber.userId(), subscriber);
        }
    }

    private void heartbeat() {
        for (List<Subscriber> list : subscribers.values()) {
            for (Subscriber subscriber : list) {
                try {
                    subscriber.emitter().send(SseEmitter.event().comment("heartbeat"));
                } catch (Exception ex) {
                    remove(subscriber.userId(), subscriber);
                }
            }
        }
    }

    private void remove(UUID userId, Subscriber subscriber) {
        List<Subscriber> list = subscribers.get(userId);
        if (list != null) {
            list.remove(subscriber);
            if (list.isEmpty()) {
                subscribers.remove(userId);
            }
        }
    }

    @Override
    public void destroy() {
        scheduler.shutdownNow();
        subscribers.values().forEach(list -> list.forEach(subscriber -> {
            try {
                subscriber.emitter().complete();
            } catch (Exception ignored) {
                // stream already closed
            }
        }));
        subscribers.clear();
    }

    private record Subscriber(UUID userId, Set<String> roles, SseEmitter emitter) {
    }
}
