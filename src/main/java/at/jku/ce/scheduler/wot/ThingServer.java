package at.jku.ce.scheduler.wot;

import at.jku.ce.scheduler.model.Device;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Minimaler WoT-Server (nur localhost, ohne Auth, ohne Events).
 *
 * <pre>
 * GET  /things                              Liste aller Things
 * GET  /things/{id}                         Thing Description (JSON)
 * GET  /things/{id}/properties/status       {"status":"IDLE|RUNNING"}
 * GET  /things/{id}/properties/power        {"power":11.0}
 * POST /things/{id}/actions/start           Body {"startHour":15}
 * POST /things/{id}/actions/stop
 * </pre>
 */
public class ThingServer {

    private static final Pattern START_HOUR = Pattern.compile("\"startHour\"\\s*:\\s*(\\d+)");

    private final Map<String, SimulatedThing> things = new LinkedHashMap<>();
    private final HttpServer server;
    private final String baseUrl;

    /** port 0 = beliebigen freien Port nehmen (praktisch für Tests). */
    public ThingServer(List<Device> devices, int port) throws IOException {
        for (Device d : devices) {
            things.put(d.id(), new SimulatedThing(d));
        }
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        this.baseUrl = "http://localhost:" + server.getAddress().getPort();
        this.server.createContext("/things", this::handle);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public String baseUrl() {
        return baseUrl;
    }

    public SimulatedThing thing(String id) {
        return things.get(id);
    }

    private void handle(HttpExchange ex) throws IOException {
        try {
            String[] p = ex.getRequestURI().getPath().split("/");
            // p = ["", "things", id, kind, name]
            String method = ex.getRequestMethod();

            if (p.length == 2 && method.equals("GET")) {
                send(ex, 200, listJson());
                return;
            }
            SimulatedThing thing = p.length >= 3 ? things.get(p[2]) : null;
            if (thing == null) {
                send(ex, 404, error("Thing nicht gefunden"));
                return;
            }
            if (p.length == 3 && method.equals("GET")) {
                send(ex, 200, thingDescription(thing.device()));
            } else if (p.length == 5 && method.equals("GET") && p[3].equals("properties")) {
                readProperty(ex, thing, p[4]);
            } else if (p.length == 5 && method.equals("POST") && p[3].equals("actions")) {
                invokeAction(ex, thing, p[4]);
            } else {
                send(ex, 404, error("Unbekannter Endpunkt"));
            }
        } catch (IllegalArgumentException e) {
            send(ex, 400, error(e.getMessage()));
        } catch (RuntimeException e) {
            send(ex, 500, error("Interner Fehler"));
        }
    }

    private void readProperty(HttpExchange ex, SimulatedThing t, String name) throws IOException {
        switch (name) {
            case "status" -> send(ex, 200, "{\"status\":\"" + t.state() + "\"}");
            case "power" -> send(ex, 200, "{\"power\":" + t.device().powerKw() + "}");
            default -> send(ex, 404, error("Unbekannte Property"));
        }
    }

    private void invokeAction(HttpExchange ex, SimulatedThing t, String name) throws IOException {
        String body = new String(readAll(ex.getRequestBody()), StandardCharsets.UTF_8);
        switch (name) {
            case "start" -> {
                Matcher m = START_HOUR.matcher(body);
                if (!m.find()) {
                    throw new IllegalArgumentException("Body braucht {\"startHour\": 0-23}");
                }
                t.start(Integer.parseInt(m.group(1)));
                send(ex, 200, "{\"status\":\"" + t.state() + "\"}");
            }
            case "stop" -> {
                t.stop();
                send(ex, 200, "{\"status\":\"" + t.state() + "\"}");
            }
            default -> send(ex, 404, error("Unbekannte Action"));
        }
    }

    private String listJson() {
        return things.values().stream()
                .map(t -> "{\"id\":\"" + t.device().id() + "\",\"title\":\"" + t.device().name()
                        + "\",\"href\":\"" + baseUrl + "/things/" + t.device().id() + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private String thingDescription(Device d) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/things/thing-template.json")) {
            if (in == null) {
                throw new IOException("thing-template.json fehlt");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("{{BASE}}", baseUrl)
                    .replace("{{ID}}", d.id())
                    .replace("{{TITLE}}", d.name())
                    .replace("{{POWER}}", String.valueOf(d.powerKw()));
        }
    }

    private static String error(String msg) {
        return "{\"error\":\"" + msg.replace("\"", "'") + "\"}";
    }

    private static byte[] readAll(InputStream in) throws IOException {
        return in.readAllBytes();
    }

    private static void send(HttpExchange ex, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (var out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
