package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.DayData;

import java.time.LocalDate;
import java.util.NavigableMap;

/**
 * Alle CSV-Daten.
 *
 * @param measured            Tage mit gemessenem PV-Ertrag und Verbrauch (inkl. Tarif)
 * @param tariffs             Tarif je Tag: {Energiepreis ct, Netzpreis ct, Einspeisung €/kWh}
 * @param monthlyConsumptionWh Durchschnittsverbrauch je Monat (Index 1–12), für Tage ohne Messwerte
 */
public record Dataset(NavigableMap<LocalDate, DayData> measured,
                      NavigableMap<LocalDate, double[]> tariffs,
                      double[] monthlyConsumptionWh) {
}
