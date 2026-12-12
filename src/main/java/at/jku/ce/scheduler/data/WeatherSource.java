package at.jku.ce.scheduler.data;

import java.io.IOException;
import java.time.LocalDate;

/** Liefert echte Wetterdaten für einen Tag. Im Test durch eine Attrappe ersetzbar. */
public interface WeatherSource {

    Weather fetch(LocalDate date) throws IOException;
}
