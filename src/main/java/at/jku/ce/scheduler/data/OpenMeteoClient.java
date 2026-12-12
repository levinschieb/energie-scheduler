package at.jku.ce.scheduler.data;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Holt echte Stundenwerte (Strahlung, Temperatur, Bewölkung) für Linz von Open-Meteo.
 * Kostenlos, ohne API-Key. Ältere Tage über die Archiv-API, die letzten 92 Tage und die
 * nächsten 16 Tage über die Forecast-API. Ergebnisse werden pro Tag zwischengespeichert.
 */
public class OpenMeteoClient implements WeatherSource {

    public static final double LINZ_LAT = 48.3069;
    public static final double LINZ_LON = 14.2858;

    private static final String VARS = "shortwave_radiation,temperature_2m,cloud_cover";
    private static final int FORECAST_PAST_DAYS = 92;
    private static final int FORECAST_DAYS = 16;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<LocalDate, Weather> cache = new ConcurrentHashMap<>();
    private final double lat;
    private final double lon;

    public OpenMeteoClient() {
        this(LINZ_LAT, LINZ_LON);
    }

    public OpenMeteoClient(double lat, double lon) {
        this.lat = lat;
        this.lon = lon;
    }

    /** Ältester bzw. jüngster Tag, den die Forecast-API liefert. */
    public static LocalDate forecastFrom() {
        return LocalDate.now().minusDays(FORECAST_PAST_DAYS);
    }

    public static LocalDate forecastTo() {
        return LocalDate.now().plusDays(FORECAST_DAYS - 1);
    }

    @Override
    public Weather fetch(LocalDate date) throws IOException {
        Weather cached = cache.get(date);
        if (cached != null) {
            return cached;
        }
        boolean useForecastApi = !date.isBefore(forecastFrom());
        if (date.isAfter(forecastTo())) {
            throw new IOException("Für " + date + " gibt es noch keine Wettervorhersage (max. 16 Tage)");
        }
        String url = useForecastApi
                ? String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                + "&hourly=%s&timezone=Europe%%2FVienna&start_date=%s&end_date=%s", lat, lon, VARS, date, date)
                : String.format(Locale.US, "https://archive-api.open-meteo.com/v1/archive?latitude=%.4f&longitude=%.4f"
                + "&hourly=%s&timezone=Europe%%2FVienna&start_date=%s&end_date=%s", lat, lon, VARS, date, date);

        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).GET().build();
        HttpResponse<String> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Abfrage abgebrochen", e);
        }
        if (res.statusCode() != 200) {
            throw new IOException("Open-Meteo antwortet mit HTTP " + res.statusCode());
        }
        boolean isForecast = useForecastApi && !date.isBefore(LocalDate.now());
        Weather w = parse(res.body(), date, isForecast);
        cache.put(date, w);
        return w;
    }

    /** Liest die drei Stunden-Arrays und ordnet sie über das Zeitfeld den Stunden 0–23 zu. */
    static Weather parse(String json, LocalDate date, boolean forecast) throws IOException {
        int hourlyStart = json.indexOf("\"hourly\":{");
        if (hourlyStart < 0) {
            throw new IOException("Unerwartete Antwort von Open-Meteo");
        }
        String hourly = json.substring(hourlyStart);
        String[] times = array(hourly, "time");
        String[] rad = array(hourly, "shortwave_radiation");
        String[] temp = array(hourly, "temperature_2m");
        String[] cloud = array(hourly, "cloud_cover");

        double[] r = new double[24], t = new double[24], c = new double[24];
        int[] count = new int[24];
        String prefix = "\"" + date;
        for (int i = 0; i < times.length; i++) {
            if (!times[i].startsWith(prefix)) {
                continue;
            }
            int hour = Integer.parseInt(times[i].substring(prefix.length() + 1, prefix.length() + 3));
            r[hour] += num(rad[i]);      // Zeitumstellung: doppelte Stunde aufsummieren
            t[hour] = num(temp[i]);
            c[hour] = num(cloud[i]);
            count[hour]++;
        }
        int filled = 0;
        for (int n : count) {
            filled += n > 0 ? 1 : 0;
        }
        if (filled < 23) {
            throw new IOException("Open-Meteo hat für " + date + " keine vollständigen Stundenwerte");
        }
        return new Weather(r, t, c, forecast);
    }

    private static String[] array(String json, String key) throws IOException {
        Matcher m = Pattern.compile("\"" + key + "\":\\[([^\\]]*)\\]").matcher(json);
        if (!m.find()) {
            throw new IOException("Feld " + key + " fehlt in der Antwort");
        }
        return m.group(1).split(",");
    }

    private static double num(String s) {
        String v = s.trim();
        return v.isEmpty() || v.equals("null") ? 0 : Double.parseDouble(v);
    }
}
