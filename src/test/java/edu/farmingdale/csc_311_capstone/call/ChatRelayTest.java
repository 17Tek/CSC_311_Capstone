package edu.farmingdale.csc_311_capstone.call;

import edu.farmingdale.csc_311_capstone.user.User;
import edu.farmingdale.csc_311_capstone.user.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketExtension;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Runs two fake users through the real SignalingHandler and MatchmakingService
class ChatRelayTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private MatchmakingService matchmaking;
    private SignalingHandler handler;
    private FakeSession alice;
    private FakeSession bob;

    @BeforeEach
    void setUp() throws Exception {
        UserService users = mock(UserService.class);
        when(users.findById(1L)).thenReturn(new User("alice", "hash", "Alice"));
        when(users.findById(2L)).thenReturn(new User("bob", "hash", "Bob \"the\" \\Builder"));

        matchmaking = new MatchmakingService();
        matchmaking.start();
        handler = new SignalingHandler(matchmaking, users);

        alice = connect("s1", 1);
        bob = connect("s2", 2);
    }

    @AfterEach
    void tearDown() {
        matchmaking.stop();
    }

    @Test
    void chatGoesToPartnerOnly() throws Exception {
        matchBoth();

        send(alice, "{\"type\":\"chat\",\"text\":\"  hey there  \"}");

        JsonNode received = last(bob);
        assertEquals("chat", received.path("type").asString());
        assertEquals("hey there", received.path("text").asString()); // trimmed
        assertEquals("matched", last(alice).path("type").asString()); // alice got nothing new
    }

    @Test
    void quotesAndBackslashesSurvive() throws Exception {
        matchBoth();
        String tricky = "she said \"hi\" \\o/ <b>";

        send(bob, json.writeValueAsString(Map.of("type", "chat", "text", tricky)));

        assertEquals(tricky, last(alice).path("text").asString());
    }

    @Test
    void matchedMessageIsValidJsonEvenWithWeirdName() throws Exception {
        matchBoth();
        // Bob's display name has quotes and a backslash; this used to break the JSON
        assertEquals("Bob \"the\" \\Builder", last(alice).path("partnerName").asString());
    }

    @Test
    void cannotFakeServerMessages() throws Exception {
        matchBoth();
        int before = bob.sent.size();

        send(alice, "{\"type\":\"matched\",\"partnerName\":\"Admin\"}");
        send(alice, "{\"type\":\"partner_left\"}");

        assertEquals(before, bob.sent.size());
    }

    @Test
    void chatIsIgnoredWhenNotMatched() throws Exception {
        send(alice, "{\"type\":\"chat\",\"text\":\"anyone?\"}");
        assertTrue(bob.sent.isEmpty());
    }

    @Test
    void blankAndBadMessagesAreIgnored() throws Exception {
        matchBoth();
        int before = bob.sent.size();

        send(alice, "{\"type\":\"chat\",\"text\":\"   \"}");
        send(alice, "{\"type\":\"chat\",\"text\":42}");
        send(alice, "{\"type\":\"chat\"}");
        send(alice, "this is not json");

        assertEquals(before, bob.sent.size());
        assertTrue(alice.isOpen()); // bad input doesn't kill the connection
    }

    @Test
    void longMessagesAreCut() throws Exception {
        matchBoth();

        send(alice, json.writeValueAsString(Map.of("type", "chat", "text", "x".repeat(2000))));

        assertEquals(SignalingHandler.MAX_CHAT_LENGTH, last(bob).path("text").asString().length());
    }

    @Test
    void noChatAfterNext() throws Exception {
        matchBoth();

        send(alice, "{\"type\":\"next\"}");
        assertEquals("partner_left", last(bob).path("type").asString());
        int before = bob.sent.size();

        send(alice, "{\"type\":\"chat\",\"text\":\"still there?\"}");
        assertEquals(before, bob.sent.size());
    }

    // --- helpers ---

    private FakeSession connect(String id, long userId) throws Exception {
        FakeSession s = new FakeSession(id, URI.create("ws://localhost/ws?userId=" + userId));
        handler.afterConnectionEstablished(s);
        return s;
    }

    private void send(FakeSession from, String payload) throws Exception {
        handler.handleMessage(from, new TextMessage(payload));
    }

    private void matchBoth() throws Exception {
        send(alice, "{\"type\":\"join\"}");
        send(bob, "{\"type\":\"join\"}");
        long deadline = System.currentTimeMillis() + 3000;
        while ((alice.sent.isEmpty() || bob.sent.isEmpty()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertEquals("matched", last(alice).path("type").asString());
        assertEquals("matched", last(bob).path("type").asString());
    }

    private JsonNode last(FakeSession s) {
        assertFalse(s.sent.isEmpty(), s.id + " received nothing");
        return json.readTree(s.sent.get(s.sent.size() - 1));
    }

    // Records what the server sends instead of using a real network connection
    static class FakeSession implements WebSocketSession {
        final String id;
        final URI uri;
        final Map<String, Object> attributes = new ConcurrentHashMap<>();
        final List<String> sent = new CopyOnWriteArrayList<>();
        volatile boolean open = true;
        int textLimit = 8192;
        int binaryLimit = 8192;

        FakeSession(String id, URI uri) { this.id = id; this.uri = uri; }

        @Override public String getId() { return id; }
        @Override public URI getUri() { return uri; }
        @Override public HttpHeaders getHandshakeHeaders() { return new HttpHeaders(); }
        @Override public Map<String, Object> getAttributes() { return attributes; }
        @Override public Principal getPrincipal() { return null; }
        @Override public InetSocketAddress getLocalAddress() { return null; }
        @Override public InetSocketAddress getRemoteAddress() { return null; }
        @Override public String getAcceptedProtocol() { return null; }
        @Override public void setTextMessageSizeLimit(int limit) { textLimit = limit; }
        @Override public int getTextMessageSizeLimit() { return textLimit; }
        @Override public void setBinaryMessageSizeLimit(int limit) { binaryLimit = limit; }
        @Override public int getBinaryMessageSizeLimit() { return binaryLimit; }
        @Override public List<WebSocketExtension> getExtensions() { return List.of(); }
        @Override public void sendMessage(WebSocketMessage<?> message) {
            if (message instanceof TextMessage t) sent.add(t.getPayload());
        }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
        @Override public void close(CloseStatus status) { open = false; }
    }
}