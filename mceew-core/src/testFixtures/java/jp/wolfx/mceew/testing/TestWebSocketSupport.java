package jp.wolfx.mceew.testing;

import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager;

public final class TestWebSocketSupport {
    private TestWebSocketSupport() {
    }

    public static final class RecordingConnector implements WebSocketConnectionManager.Connector {
        private final boolean autoOpen;
        private final List<Attempt> attempts = new ArrayList<>();

        public RecordingConnector(boolean autoOpen) {
            this.autoOpen = autoOpen;
        }

        @Override
        public CompletableFuture<WebSocket> connect(WebSocket.Listener listener) {
            Attempt attempt = new Attempt(listener, new RecordingWebSocket(listener));
            attempts.add(attempt);
            if (autoOpen) {
                attempt.open();
            }
            return attempt.connection;
        }

        public int connectionCount() {
            return attempts.size();
        }

        public Attempt attempt(int index) {
            return attempts.get(index);
        }
    }

    public static final class Attempt {
        private final WebSocket.Listener listener;
        private final RecordingWebSocket socket;
        private final CompletableFuture<WebSocket> connection = new CompletableFuture<>();
        private boolean opened;

        private Attempt(WebSocket.Listener listener, RecordingWebSocket socket) {
            this.listener = listener;
            this.socket = socket;
        }

        public void open() {
            if (opened) {
                return;
            }
            opened = true;
            listener.onOpen(socket);
            connection.complete(socket);
        }

        public void closeFromPeer(int statusCode, String reason) {
            CompletionStage<?> completion = listener.onClose(socket, statusCode, reason);
            completion.toCompletableFuture().join();
        }

        public void message(String payload) {
            listener.onText(socket, payload, true).toCompletableFuture().join();
        }

        public void fragment(String payload, int split) {
            listener.onText(socket, payload.substring(0, split), false)
                    .toCompletableFuture().join();
            listener.onText(socket, payload.substring(split), true)
                    .toCompletableFuture().join();
        }

        public RecordingWebSocket socket() {
            return socket;
        }
    }

    public static final class RecordingWebSocket implements WebSocket {
        private final WebSocket.Listener listener;
        private final List<String> textMessages = new ArrayList<>();
        private final AtomicInteger closeCalls = new AtomicInteger();
        private final AtomicInteger requestCalls = new AtomicInteger();
        private volatile boolean aborted;

        private RecordingWebSocket(WebSocket.Listener listener) {
            this.listener = listener;
        }

        @Override
        public CompletableFuture<WebSocket> sendText(CharSequence data, boolean last) {
            textMessages.add(data.toString());
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<WebSocket> sendBinary(ByteBuffer data, boolean last) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<WebSocket> sendPing(ByteBuffer message) {
            listener.onPong(this, message.asReadOnlyBuffer());
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<WebSocket> sendPong(ByteBuffer message) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<WebSocket> sendClose(int statusCode, String reason) {
            closeCalls.incrementAndGet();
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public void request(long n) {
            requestCalls.incrementAndGet();
        }

        @Override
        public String getSubprotocol() {
            return "";
        }

        @Override
        public boolean isOutputClosed() {
            return aborted || closeCalls.get() > 0;
        }

        @Override
        public boolean isInputClosed() {
            return aborted;
        }

        @Override
        public void abort() {
            aborted = true;
        }

        public List<String> textMessages() {
            return Collections.unmodifiableList(textMessages);
        }

        public int closeCalls() {
            return closeCalls.get();
        }

        public int requestCalls() {
            return requestCalls.get();
        }

        public boolean aborted() {
            return aborted;
        }
    }
}
