package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;

/** Algorithmus 1 (F4): günstigstes zusammenhängendes Fenster nur nach Netzstrompreis (Sliding Window). */
public class PriceOnlyScheduler implements Scheduler {

    @Override
    public String name() {
        return "Algorithmus 1 (nur Preis)";
    }

    @Override
    public int planStartHour(Device device, HourlyProfile profile, int earliestHour, int finishByHour) {
        int last = Scheduler.lastStart(device, earliestHour, finishByHour);
        double[] load = EnergySimulator.deviceLoad(device, 0);
        int best = earliestHour;
        double bestCost = Double.MAX_VALUE;
        for (int start = earliestHour; start <= last; start++) {
            double cost = 0;
            for (int i = 0; start + i < 24 && load[i] > 0; i++) {
                cost += load[i] * profile.priceCt()[start + i];
            }
            if (cost < bestCost) {
                bestCost = cost;
                best = start;
            }
        }
        return best;
    }
}
