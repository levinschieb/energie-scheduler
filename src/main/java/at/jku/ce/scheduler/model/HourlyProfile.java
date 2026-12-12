package at.jku.ce.scheduler.model;

/**
 * 24 Stundenwerte eines Tages.
 *
 * @param priceCt      Netzstrompreis je Stunde in ct/kWh (Energie + Netz)
 * @param pvKwh        PV-Erzeugung je Stunde in kWh
 * @param baseLoadKwh  Grundlast je Stunde in kWh (nicht verschiebbare Verbraucher)
 * @param feedInCt     Einspeisevergütung in ct/kWh
 */
public record HourlyProfile(double[] priceCt, double[] pvKwh, double[] baseLoadKwh, double feedInCt) {
}
