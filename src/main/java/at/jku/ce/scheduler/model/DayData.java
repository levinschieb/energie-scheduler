package at.jku.ce.scheduler.model;

import java.time.LocalDate;

/**
 * Tageswerte aus den CSV-Dateien (pv_daten.csv + tarif.csv).
 *
 * @param pvWh             PV-Erzeugung des Tages in Wh
 * @param consumptionWh    Gesamtverbrauch des Haushalts in Wh
 * @param energyPriceCt    Energiepreis inkl. MwSt. in ct/kWh
 * @param gridFeeCt        Netztarif inkl. MwSt. in ct/kWh
 * @param feedInEurPerKwh  Einspeisevergütung in €/kWh
 */
public record DayData(LocalDate date, double pvWh, double consumptionWh,
                      double energyPriceCt, double gridFeeCt, double feedInEurPerKwh) {
}
