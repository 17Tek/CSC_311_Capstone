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
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Text messages: join, next, leave. Anything else gets forwarded to the partner.
// Binary messages are camera frames and also get forwarded.
@Component
public class SignalingHandler extends AbstractWebSocketHandler {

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

        String type = json.readTree(message.getPayload()).path("type").asString();
        switch (type) {
            case "join" -> matchmaking.joinQueue(session);
            case "next" -> {
                matchmaking.endCall(session);
                matchmaking.joinQueue(session);
            }
            case "leave" -> matchmaking.leave(session);
            default -> {
                WebSocketSession partner = matchmaking.getPartner(session);
                if (partner != null) MatchmakingService.send(partner, message);
            }
        }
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
