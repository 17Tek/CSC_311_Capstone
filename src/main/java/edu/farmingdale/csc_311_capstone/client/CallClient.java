package edu.farmingdale.csc_311_capstone.client;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

// Handles talking to the server: HTTP for login/register, WebSocket for the call
public class CallClient {

    // Called from network threads, so use Platform.runLater for UI updates
    public interface Listener {
        void onMatched(String partnerName);
        void onPartnerLeft();
        void onChat(String text);
        void onPartnerFrame(byte[] jpeg);
        void onDisconnected(String reason);

        default void onPartnerAudio(byte[] audio) {}
    }

    public record LoggedInUser(long id, String displayName) { }

    // The server cuts off anything longer than this
    public static final int MAX_CHAT_LENGTH = 500;

    private final String serverUrl;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private WebSocket socket;

    // WebSocket can only send one message at a time
    private CompletableFuture<WebSocket> lastSend = CompletableFuture.completedFuture(null);

    public CallClient(String serverUrl) {
        this.serverUrl = serverUrl;
    }

    public LoggedInUser login(String username, String password) throws IOException, InterruptedException {
        return postUser("/api/users/login", Map.of("username", username, "password", password));
    }

    public LoggedInUser register(String username, String password) throws IOException, InterruptedException {
        return postUser("/api/users/register",
                Map.of("username", username, "password", password, "displayName", username));
    }

    private LoggedInUser postUser(String path, Map<String, String> body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(serverUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        switch (response.statusCode()) {
            case 200 -> { }
            case 401 -> throw new IOException("Wrong username or password");
            case 409 -> throw new IOException("Username already taken");
            default -> throw new IOException("Server error (" + response.statusCode() + ")");
        }
        JsonNode user = json.readTree(response.body());
        return new LoggedInUser(user.path("id").asLong(), user.path("displayName").asString());
    }

    public void connect(long userId, Listener listener) {
        String wsUrl = serverUrl.replaceFirst("^http", "ws") + "/ws?userId=" + userId;
        socket = http.newWebSocketBuilder()
                .buildAsync(URI.create(wsUrl), new SocketListener(listener))
                .join();
    }

    public boolean isConnected() {
        return socket != null && !socket.isOutputClosed();
    }

    public void findPartner() { sendText("{\"type\":\"join\"}"); }
    public void next()        { sendText("{\"type\":\"next\"}"); }
    public void leave()       { sendText("{\"type\":\"leave\"}"); }

    // JsonMapper escapes quotes etc. so any text is safe to send
    public void sendChat(String text) {
        sendText(json.writeValueAsString(Map.of("type", "chat", "text", text)));
    }

    // Skip the frame if the last one is still sending, so we don't fall behind
    public synchronized void sendFrame(byte[] jpeg) {
        if (!isConnected() || !lastSend.isDone()) return;
        lastSend = socket.sendBinary(ByteBuffer.wrap(jpeg), true);
    }
    public synchronized void sendAudio(byte[] audio) {
        if (!isConnected() || !lastSend.isDone()) return;

        ByteBuffer packet = ByteBuffer.allocate(audio.length + 1);

        packet.put((byte) 0x01);
        packet.put(audio);
        packet.flip();

        lastSend = socket.sendBinary(packet, true);
    }

    private synchronized void sendText(String message) {
        if (!isConnected()) return;
        lastSend = lastSend.handle((ws, error) -> null)
                .thenCompose(ignored -> socket.sendText(message, true));
    }

    public void disconnect() {
        if (isConnected()) socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
    }

    // Big messages can come in pieces, so buffer until last == true
    private class SocketListener implements WebSocket.Listener {
        private final Listener listener;
        private final ByteArrayOutputStream frameBuffer = new ByteArrayOutputStream();
        private final StringBuilder textBuffer = new StringBuilder();

        SocketListener(Listener listener) { this.listener = listener; }


        @Override
        public CompletionStage<?> onBinary(
                WebSocket ws, ByteBuffer data, boolean last) {

            byte[] chunk = new byte[data.remaining()];
            data.get(chunk);
            frameBuffer.writeBytes(chunk);

            if (last) {
                byte[] packet = frameBuffer.toByteArray();
                frameBuffer.reset();

                if (packet.length > 1 && packet[0] == 0x01) {

                    // Audio packet: remove the identification byte.
                    byte[] audio = java.util.Arrays.copyOfRange(
                            packet, 1, packet.length);

                    listener.onPartnerAudio(audio);

                } else if (packet.length > 1
                        && packet[0] == (byte) 0xFF
                        && packet[1] == (byte) 0xD8) {

                    // Existing JPEG camera frame.
                    listener.onPartnerFrame(packet);
                }
            }

            ws.request(1);
            return null;
        }


        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            textBuffer.append(data);
            if (last) {
                String text = textBuffer.toString();
                textBuffer.setLength(0);
                try {
                    JsonNode msg = json.readTree(text);
                    switch (msg.path("type").asString()) {
                        case "matched" -> listener.onMatched(msg.path("partnerName").asString());
                        case "partner_left" -> listener.onPartnerLeft();
                        case "chat" -> listener.onChat(msg.path("text").asString());
                        default -> { }
                    }
                } catch (JacksonException e) {
                    // a bad message shouldn't kill the connection, just skip it
                    System.err.println("Ignoring bad message from server: " + e.getMessage());
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
            listener.onDisconnected(reason);
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            listener.onDisconnected(error.getMessage());
        }
    }
}