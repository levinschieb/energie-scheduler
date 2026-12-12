package at.jku.ce.scheduler.wot;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** Dünner HTTP-Client: So spricht der Scheduler die Geräte an (statt direkter Methodenaufrufe). */
public class ThingClient {

    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;

    public ThingClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String listThings() {
        return get("/things");
    }

    public String thingDescription(String id) {
        return get("/things/" + id);
    }

    /** Liefert "IDLE" oder "RUNNING". */
    public String status(String id) {
        String json = get("/things/" + id + "/properties/status");
        return json.replaceAll(".*\"status\"\\s*:\\s*\"([A-Z]+)\".*", "$1");
    }

    public void start(String id, int startHour) {
        post("/things/" + id + "/actions/start", "{\"startHour\":" + startHour + "}");
    }

    public void stop(String id) {
        post("/things/" + id + "/actions/stop", "{}");
    }

    private String get(String path) {
        return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).GET().build());
    }

    private String post(String path, String body) {
        return send(HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private String send(HttpRequest req) {
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 400) {
                throw new IllegalStateException("HTTP " + res.statusCode() + ": " + res.body());
            }
            return res.body();
        } catch (IOException e) {
            throw new IllegalStateException("Gerät nicht erreichbar: " + req.uri(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Unterbrochen", e);
        }
    }
}
