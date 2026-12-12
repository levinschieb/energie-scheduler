package at.jku.ce.scheduler;

import at.jku.ce.scheduler.logic.PlanningService;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.wot.ThingClient;
import at.jku.ce.scheduler.wot.ThingServer;

import java.time.LocalDate;

/**
 * Konsolen-Demo ohne Oberfläche: Server starten, alle Geräte für einen Tag planen,
 * Algorithmen vergleichen, Geräte über WoT starten. Starten mit: mvn compile exec:java
 */
public class Demo {

    public static void main(String[] args) throws Exception {
        ThingServer server;
        try {
            server = new ThingServer(Device.defaults(), 8080);
        } catch (java.net.BindException e) {
            server = new ThingServer(Device.defaults(), 0);   // 8080 belegt (z. B. von der App): freien Port nehmen
        }
        server.start();
        ThingClient client = new ThingClient(server.baseUrl());
        System.out.println("WoT-Server: " + server.baseUrl() + "/things");

        PlanningService service = new PlanningService(Device.defaults(), client);
        LocalDate date = args.length > 0 ? LocalDate.parse(args[0]) : LocalDate.of(2026, 7, 15);
        System.out.println("Tag: " + date + "\n");

        for (Device d : service.devices()) {
            var p = service.plan(d, date, 24, 18);
            System.out.printf("%-18s Alg1 %02d:00 %6.2f €  |  Alg2 %02d:00 %6.2f €  |  fix 18:00 %6.2f €  |  WoT: %s%n",
                    d.name(), p.start1(), p.result1().costEur(), p.start2(), p.result2().costEur(),
                    p.fixedResult().costEur(), p.thingStatus());
        }
        server.stop();
    }
}
