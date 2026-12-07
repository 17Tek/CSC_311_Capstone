package edu.farmingdale.csc_311_capstone.call;

import edu.farmingdale.csc_311_capstone.user.User;
import edu.farmingdale.csc_311_capstone.user.UserService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator.OverflowStrategy;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Text messages: join, next, leave, chat. Unknown types are ignored, so a client
// can't send fake server messages (like "matched") to its partner.
// Binary messages are camera frames and get forwarded to the partner.
@Component
public class SignalingHandler extends AbstractWebSocketHandler {

    static final int MAX_CHAT_LENGTH = 500;

    private final MatchmakingService matchmaking;
    private final UserService userService;
    private final JsonMapper json = JsonMapper.builder().build();

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public SignalingHandler(MatchmakingService matchmaking, UserService userService) {
        this.matchmaking = matchmaking;
        this.userService = userService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        String userId = UriComponentsBuilder.fromUri(raw.getUri()).build().getQueryParams().getFirst("userId");
        try {
            User user = userService.findById(Long.parseLong(userId));
            raw.getAttributes().put("displayName", user.getDisplayName());
        } catch (Exception e) {
            raw.close(CloseStatus.POLICY_VIOLATION.withReason("Unknown user"));
            return;
        }
        // default limit is 8 KB, frames are bigger than that
        raw.setBinaryMessageSizeLimit(1024 * 1024);

        // makes sending thread-safe, and drops old frames if the client is too slow
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(
                raw, 5000, 1024 * 1024, OverflowStrategy.DROP);
        sessions.put(raw.getId(), session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage message) {
        WebSocketSession session = sessions.get(raw.getId());
        if (session == null) return;

        JsonNode msg;
        try {
            msg = json.readTree(message.getPayload());
        } catch (JacksonException e) {
            return; // not valid JSON, ignore it
        }

        switch (msg.path("type").asString()) {
            case "join" -> matchmaking.joinQueue(session);
            case "next" -> {
                matchmaking.endCall(session);
                matchmaking.joinQueue(session);
            }
            case "leave" -> matchmaking.leave(session);
            case "chat" -> relayChat(session, msg.path("text"));
            default -> { } // unknown type, ignore
        }
    }

    // Builds a fresh message instead of forwarding the client's JSON as-is
    private void relayChat(WebSocketSession session, JsonNode textNode) {
        WebSocketSession partner = matchmaking.getPartner(session);
        if (partner == null || !textNode.isString()) return;

        String text = textNode.asString().strip();
        if (text.isEmpty()) return;
        if (text.length() > MAX_CHAT_LENGTH) text = text.substring(0, MAX_CHAT_LENGTH);

        MatchmakingService.send(partner, json.writeValueAsString(Map.of("type", "chat", "text", text)));
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession raw, BinaryMessage frame) {
        WebSocketSession session = sessions.get(raw.getId());
        if (session == null) return;
        WebSocketSession partner = matchmaking.getPartner(session);
        if (partner != null) MatchmakingService.send(partner, frame);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        WebSocketSession session = sessions.remove(raw.getId());
        if (session != null) matchmaking.leave(session);
    }

    public int onlineCount() { return sessions.size(); }
}