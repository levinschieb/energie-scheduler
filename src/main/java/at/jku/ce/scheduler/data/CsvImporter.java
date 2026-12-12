package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.DayData;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.TreeMap;

/** Liest pv_daten.csv und tarif.csv (aus Excel exportiert). */
public class CsvImporter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Lädt die mitgelieferten Daten aus src/main/resources/data. */
    public static Dataset loadDefault() {
        try {
            return load(resource("/data/pv_daten.csv"), resource("/data/tarif.csv"));
        } catch (IOException e) {
            throw new IllegalStateException("Daten konnten nicht gelesen werden", e);
        }
    }

    public static Dataset load(InputStream pvCsv, InputStream tarifCsv) throws IOException {
        TreeMap<LocalDate, double[]> tariffs = new TreeMap<>();
        for (String[] r : rows(tarifCsv)) {
            tariffs.put(LocalDate.parse(r[0], DATE), new double[]{num(r[1]), num(r[2]), num(r[3])});
        }

        TreeMap<LocalDate, DayData> measured = new TreeMap<>();
        double[] sum = new double[13];
        int[] count = new int[13];
        for (String[] r : rows(pvCsv)) {
            LocalDate date = LocalDate.parse(r[0], DATE);
            double consumption = num(r[2]);
            sum[date.getMonthValue()] += consumption;
            count[date.getMonthValue()]++;
            double[] t = tariffs.get(date);
            if (t != null) {
                measured.put(date, new DayData(date, num(r[1]), consumption, t[0], t[1], t[2]));
            }
        }
        double[] monthly = new double[13];
        for (int m = 1; m <= 12; m++) {
            monthly[m] = count[m] > 0 ? sum[m] / count[m] : 0;
        }
        return new Dataset(measured, tariffs, monthly);
    }

    private static List<String[]> rows(InputStream in) throws IOException {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return br.lines().skip(1)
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
