package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.DayData;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Liest pv_daten.csv und tarif.csv (aus Excel exportiert) und verbindet sie über das Datum. */
public class CsvImporter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Lädt die mitgelieferten Beispieldaten aus src/main/resources/data. */
    public static TreeMap<LocalDate, DayData> loadDefault() {
        try {
            return load(resource("/data/pv_daten.csv"), resource("/data/tarif.csv"));
        } catch (IOException e) {
            throw new IllegalStateException("Beispieldaten konnten nicht gelesen werden", e);
        }
    }

    /** Nur Tage, für die es PV- UND Tarifdaten gibt, kommen ins Ergebnis. */
    public static TreeMap<LocalDate, DayData> load(InputStream pvCsv, InputStream tarifCsv) throws IOException {
        Map<LocalDate, double[]> tarif = new HashMap<>();
        for (String[] r : rows(tarifCsv)) {
            tarif.put(LocalDate.parse(r[0], DATE),
                    new double[]{num(r[1]), num(r[2]), num(r[3])});
        }
        TreeMap<LocalDate, DayData> days = new TreeMap<>();
        for (String[] r : rows(pvCsv)) {
            LocalDate date = LocalDate.parse(r[0], DATE);
            double[] t = tarif.get(date);
            if (t != null) {
                days.put(date, new DayData(date, num(r[1]), num(r[2]), t[0], t[1], t[2]));
            }
        }
        return days;
    }

    private static java.util.List<String[]> rows(InputStream in) throws IOException {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return br.lines().skip(1)                 // Kopfzeile überspringen
                    .filter(l -> !l.isBlank())
                    .map(l -> l.split(";"))
                    .toList();
        }
    }

    private static double num(String s) {
        return Double.parseDouble(s.trim().replace(',', '.'));
    }

    private static InputStream resource(String path) throws IOException {
        InputStream in = CsvImporter.class.getResourceAsStream(path);
        if (in == null) {
            throw new IOException("Ressource fehlt: " + path);
        }
        return in;
    }
}
