package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.Tariff;

import java.util.prefs.Preferences;

/**
 * Speichert den Standardtarif dauerhaft auf dem Rechner (Java Preferences),
 * damit er nach einem Neustart der App erhalten bleibt.
 */
public class TariffSettings {

    private static final String ENERGY = "standardtarif.energie";
    private static final String GRID = "standardtarif.netz";
    private static final String FEED_IN = "standardtarif.einspeisung";

    private final Preferences prefs = Preferences.userNodeForPackage(TariffSettings.class);

    /** Gespeicherter Standardtarif oder fallback, falls noch keiner gespeichert ist. */
    public Tariff load(Tariff fallback) {
        try {
            return new Tariff(prefs.getDouble(ENERGY, fallback.energyCt()),
                    prefs.getDouble(GRID, fallback.gridCt()),
                    prefs.getDouble(FEED_IN, fallback.feedInCt()));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public void save(Tariff t) {
        prefs.putDouble(ENERGY, t.energyCt());
        prefs.putDouble(GRID, t.gridCt());
        prefs.putDouble(FEED_IN, t.feedInCt());
    }
}
