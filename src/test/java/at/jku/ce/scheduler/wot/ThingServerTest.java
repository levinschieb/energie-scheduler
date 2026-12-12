package at.jku.ce.scheduler.wot;

import at.jku.ce.scheduler.model.Device;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThingServerTest {

    private ThingServer server;
    private ThingClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new ThingServer(Device.defaults(), 0);
        server.start();
        client = new ThingClient(server.baseUrl());
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void listetAlleVierGeraete() {
        String json = client.listThings();
        for (Device d : Device.defaults()) {
            assertTrue(json.contains("\"" + d.id() + "\""), d.id());
        }
    }

    @Test
    void thingDescriptionEnthaeltPlatzhalterErsetzt() {
        String td = client.thingDescription("wallbox");
        assertTrue(td.contains("https://www.w3.org/2022/wot/td/v1.1"));
        assertTrue(td.contains(server.baseUrl() + "/things/wallbox/actions/start"));
        assertFalse(td.contains("{{"));
    }

    @Test
    void startUndStopAendernStatus() {
        assertEquals("IDLE", client.status("boiler"));
        client.start("boiler", 12);
        assertEquals("RUNNING", client.status("boiler"));
        assertEquals(12, server.thing("boiler").startHour());
        client.stop("boiler");
        assertEquals("IDLE", client.status("boiler"));
    }

    @Test
    void ungueltigeStartstundeLiefert400() {
        assertThrows(IllegalStateException.class, () -> client.start("boiler", 99));
    }

    @Test
    void unbekanntesGeraetLiefert404() {
        assertThrows(IllegalStateException.class, () -> client.status("toaster"));
    }
}
