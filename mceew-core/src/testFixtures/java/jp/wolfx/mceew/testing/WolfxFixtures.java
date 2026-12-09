package jp.wolfx.mceew.testing;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public final class WolfxFixtures {
    private WolfxFixtures() {
    }

    public static String fixture(String name) {
        return read("/websocket/current-schema/" + name + ".json");
    }

    public static JsonObject currentReport(String name) {
        JsonObject report = JsonParser.parseString(fixture(name)).getAsJsonObject();
        if (name.equals("jma_eew")) {
            report.addProperty("AnnouncedTime", now("Asia/Tokyo", "yyyy/MM/dd HH:mm:ss"));
        } else {
            String zone = name.equals("cwa_eew") ? "Asia/Taipei" : "Asia/Shanghai";
            report.addProperty("ReportTime", now(zone, "yyyy-MM-dd HH:mm:ss"));
        }
        return report;
    }

    /** A distinct event even when several notifications are sent in the same second. */
    public static String freshFixture(String name) {
        JsonObject report = currentReport(name);
        report.addProperty("EventID", UUID.randomUUID().toString());
        return report.toString();
    }

    public static JsonObject recordedReport(String name) {
        return recordedReport(name, name.equals("cwa_eew") ? name : "jma_eew");
    }

    public static JsonObject recordedReport(String name, String wireType) {
        JsonObject report = JsonParser.parseString(read("/wolfx/" + name + ".json")).getAsJsonObject();
        // HTTP samples lack the WebSocket envelope's discriminator.
        if (!report.has("type")) {
            report.addProperty("type", wireType);
        }
        return report;
    }

    private static String now(String zone, String pattern) {
        return ZonedDateTime.now(ZoneId.of(zone)).format(DateTimeFormatter.ofPattern(pattern));
    }

    private static String read(String path) {
        try (InputStream stream = WolfxFixtures.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalArgumentException("Missing test fixture " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(path, e);
        }
    }
}
