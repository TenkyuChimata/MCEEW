package jp.wolfx.mceew.message;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Objects;

/**
 * Identifies Wolfx wire messages and parses real-time EEW payloads on demand.
 */
public final class WolfxMessageRouter {
    public enum MessageType {
        JMA_EEW,
        JMA_EARTHQUAKE_LIST,
        SICHUAN_EEW,
        FUJIAN_EEW,
        CWA_EEW,
        CENC_EEW,
        CHONGQING_EEW,
        CENC_EARTHQUAKE_LIST,
        HEARTBEAT,
        UNKNOWN,
        JMA_TSUNAMI,
        JMA_SPECIAL_EQ
    }

    public static final class RoutedMessage {
        private final MessageType type;
        private final String wireType;
        private final JsonObject payload;

        private RoutedMessage(MessageType type, String wireType, JsonObject payload) {
            this.type = type;
            this.wireType = wireType;
            this.payload = payload;
        }

        public MessageType getType() {
            return type;
        }

        String getWireType() {
            return wireType;
        }

        public JsonObject getPayload() {
            return payload;
        }
    }

    public RoutedMessage route(String message) {
        JsonObject payload = JsonParser.parseString(message).getAsJsonObject();
        String wireType = payload.get("type").getAsString();
        return new RoutedMessage(messageType(wireType), wireType, payload);
    }

    public RealtimeEewEvent parseRealtime(RoutedMessage message) {
        Objects.requireNonNull(message, "message");
        switch (message.getType()) {
            case JMA_EEW:
                return new JmaEewEvent(message.getPayload());
            case SICHUAN_EEW:
                return new RegionalEewEvent(message.getPayload(), RegionalEewEvent.Source.SICHUAN);
            case FUJIAN_EEW:
                return new FujianEewEvent(message.getPayload());
            case CWA_EEW:
                return new RegionalEewEvent(message.getPayload(), RegionalEewEvent.Source.CWA);
            case CENC_EEW:
                return new RegionalEewEvent(message.getPayload(), RegionalEewEvent.Source.CENC);
            case CHONGQING_EEW:
                return new RegionalEewEvent(message.getPayload(), RegionalEewEvent.Source.CHONGQING);
            default:
                throw new IllegalArgumentException(
                        "Not a real-time EEW message: " + message.getWireType());
        }
    }

    static MessageType messageType(String wireType) {
        switch (wireType) {
            case "jma_eew":
                return MessageType.JMA_EEW;
            case "jma_eqlist":
                return MessageType.JMA_EARTHQUAKE_LIST;
            case "sc_eew":
                return MessageType.SICHUAN_EEW;
            case "fj_eew":
                return MessageType.FUJIAN_EEW;
            case "cwa_eew":
                return MessageType.CWA_EEW;
            case "cenc_eew":
                return MessageType.CENC_EEW;
            case "cq_eew":
                return MessageType.CHONGQING_EEW;
            case "cenc_eqlist":
                return MessageType.CENC_EARTHQUAKE_LIST;
            case "jma_tsunami":
                return MessageType.JMA_TSUNAMI;
            case "jma_special_eq":
                return MessageType.JMA_SPECIAL_EQ;
            case "heartbeat":
                return MessageType.HEARTBEAT;
            default:
                return MessageType.UNKNOWN;
        }
    }
}
