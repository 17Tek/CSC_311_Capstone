package edu.farmingdale.csc_311_capstone.call;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;

// Pairs up waiting users. A background thread pulls two people off the queue at a time.
@Service
public class MatchmakingService {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final BlockingDeque<WebSocketSession> waiting = new LinkedBlockingDeque<>();
    private final Map<String, WebSocketSession> partners = new ConcurrentHashMap<>(); // session id -> partner session
    private Thread matchmaker;

    @PostConstruct
    void start() {
        matchmaker = new Thread(this::matchLoop, "matchmaker");
        matchmaker.setDaemon(true);
        matchmaker.start();
    }

    @PreDestroy
    void stop() {
        matchmaker.interrupt();
    }

    private void matchLoop() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                WebSocketSession a = waiting.take();
                if (!a.isOpen()) continue;

                WebSocketSession b = waiting.take();
                // someone may have disconnected while we were waiting
                if (!b.isOpen()) { waiting.putFirst(a); continue; }
                if (!a.isOpen()) { waiting.putFirst(b); continue; }

                pair(a, b);
            }
        } catch (InterruptedException e) {
            // shutting down
        }
    }

    private void pair(WebSocketSession a, WebSocketSession b) {
        partners.put(a.getId(), b);
        partners.put(b.getId(), a);
        // JsonMapper escapes the names, so quotes or backslashes can't break the message
        send(a, JSON.writeValueAsString(Map.of("type", "matched", "partnerName", nameOf(b))));
        send(b, JSON.writeValueAsString(Map.of("type", "matched", "partnerName", nameOf(a))));
    }

    public void joinQueue(WebSocketSession session) {
        if (!waiting.contains(session) && !partners.containsKey(session.getId())) {
            waiting.add(session);
        }
    }

    public void leave(WebSocketSession session) {
        waiting.remove(session);
        endCall(session);
    }

    public void endCall(WebSocketSession session) {
        WebSocketSession partner = partners.remove(session.getId());
        if (partner != null) {
            partners.remove(partner.getId());
            send(partner, "{\"type\":\"partner_left\"}");
        }
    }

    public WebSocketSession getPartner(WebSocketSession session) {
        return partners.get(session.getId());
    }

    public int waitingCount() { return waiting.size(); }

    public int activeCallCount() { return partners.size() / 2; }

    static void send(WebSocketSession session, String json) {
        send(session, new TextMessage(json));
    }

    static void send(WebSocketSession session, WebSocketMessage<?> message) {
        try {
            if (session.isOpen()) session.sendMessage(message);
        } catch (IOException e) {
            System.err.println("Could not send to " + session.getId() + ": " + e.getMessage());
        }
    }

    private static String nameOf(WebSocketSession session) {
        return String.valueOf(session.getAttributes().get("displayName"));
    }
}