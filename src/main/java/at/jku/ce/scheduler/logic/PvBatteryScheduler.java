package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;

/**
 * Algorithmus 2 (F5): probiert jede mögliche Startzeit, simuliert den ganzen Tag inkl. PV und
 * Speicher und nimmt die Startzeit mit den geringsten Tageskosten.
 */
public class PvBatteryScheduler implements Scheduler {

    private final EnergySimulator simulator;

    public PvBatteryScheduler(EnergySimulator simulator) {
        this.simulator = simulator;
    }

    @Override
    public String name() {
        return "Algorithmus 2 (PV + Speicher)";
    }

    @Override
    public int planStartHour(Device device, HourlyProfile profile, int earliestHour, int finishByHour) {
        int last = Scheduler.lastStart(device, earliestHour, finishByHour);
        int best = earliestHour;
        double bestCost = Double.MAX_VALUE;
        for (int start = earliestHour; start <= last; start++) {
            double cost = simulator.simulate(profile, device, start).costEur();
            if (cost < bestCost - 1e-9) {
                bestCost = cost;
                best = start;
            }
        }
        return best;
    }
}
