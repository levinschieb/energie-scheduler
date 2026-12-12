package at.jku.ce.scheduler.data;

/**
 * Echte Stundenwerte eines Tages von Open-Meteo.
 *
 * @param radiationWm2 Globalstrahlung je Stunde in W/m² (= Wh/m² pro Stunde)
 * @param temperatureC Lufttemperatur in °C
 * @param cloudCoverPct Bewölkung in %
 * @param forecast     true = Vorhersage, false = gemessene/archivierte Werte
 */
public record Weather(double[] radiationWm2, double[] temperatureC, double[] cloudCoverPct, boolean forecast) {

    /** Tagessumme der Einstrahlung in kWh/m². */
    public double radiationKwhM2() {
        double sum = 0;
        for (double r : radiationWm2) {
            sum += r;
        }
        return sum / 1000;
    }

    public double maxTemperature() {
        double max = Double.NEGATIVE_INFINITY;
        for (double t : temperatureC) {
            max = Math.max(max, t);
        }
        return max;
    }

    public double meanCloudCover() {
        double sum = 0;
        for (double c : cloudCoverPct) {
            sum += c;
        }
        return sum / cloudCoverPct.length;
    }
}
