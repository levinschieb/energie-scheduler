package at.jku.ce.scheduler.model;

/**
 * Ein planbarer Verbraucher.
 *
 * @param id        technische ID, kommt in die URL (z. B. "wallbox")
 * @param name      Anzeigename
 * @param powerKw   Leistung in kW
 * @param durationH Laufzeit in Stunden (aufgerundet geplant)
 */
public record Device(String id, String name, double powerKw, double durationH) {

    /** Die vier Geräte aus MS 1 (Richtwerte). */
    public static java.util.List<Device> defaults() {
        return java.util.List.of(
                new Device("wallbox", "Wallbox (E-Auto laden)", 11.0, 2.0),
                new Device("boiler", "Warmwasserboiler", 3.0, 2.0),
                new Device("trockner", "Wäschetrockner", 2.0, 1.5),
                new Device("waschmaschine", "Waschmaschine", 1.0, 1.5));
    }
}
