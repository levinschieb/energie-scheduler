package at.jku.ce.scheduler;

import at.jku.ce.scheduler.logic.PriceOnlyScheduler;
import at.jku.ce.scheduler.logic.Scheduler;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.wot.ThingClient;
import at.jku.ce.scheduler.wot.ThingServer;

/**
 * Konsolen-Demo des ganzen Wegs: Server starten, Geräte über HTTP finden,
 * Startzeit berechnen, Gerät über die Action "start" einplanen.
 * Starten mit: mvn compile exec:java
 */
public class Demo {

    public static void main(String[] args) throws Exception {
        ThingServer server = new ThingServer(Device.defaults(), 8080);
        server.start();
        System.out.println("WoT-Server läuft auf " + server.baseUrl());

        ThingClient client = new ThingClient(server.baseUrl());
        System.out.println("Things: " + client.listThings());

        // Platzhalter-Preise (ct/kWh): nachts und mittags günstig, abends teuer
        double[] prices = new double[24];
        for (int h = 0; h < 24; h++) {
            prices[h] = (h < 6 || (h >= 11 && h <= 14)) ? 18 : (h >= 17 && h <= 21 ? 38 : 28);
        }

        Scheduler scheduler = new PriceOnlyScheduler();
        for (Device d : Device.defaults()) {
            int start = scheduler.planStartHour(d, prices, 24);
            client.start(d.id(), start);
            System.out.printf("%-18s Start %02d:00 -> Status %s%n", d.name(), start, client.status(d.id()));
        }
        server.stop();
    }
}
