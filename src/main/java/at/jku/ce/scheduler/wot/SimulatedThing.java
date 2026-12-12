package at.jku.ce.scheduler.wot;

import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.DeviceState;

/**
 * Simuliertes Gerät hinter der WoT-Schnittstelle ("Thing").
 * Hier lebt der Zustand; der Server reicht Aufrufe nur durch.
 */
public class SimulatedThing {

    private final Device device;
    private DeviceState state = DeviceState.IDLE;
    private int startHour = -1;

    public SimulatedThing(Device device) {
        this.device = device;
    }

    public Device device() {
        return device;
    }

    public synchronized DeviceState state() {
        return state;
    }

    public synchronized int startHour() {
        return startHour;
    }

    /** Action "start": Gerät zur gegebenen Stunde (0-23) einplanen/starten. */
    public synchronized void start(int hour) {
        if (hour < 0 || hour > 23) {
            throw new IllegalArgumentException("startHour muss 0-23 sein");
        }
        this.state = DeviceState.RUNNING;
        this.startHour = hour;
    }

    /** Action "stop". */
    public synchronized void stop() {
        this.state = DeviceState.IDLE;
        this.startHour = -1;
    }
}
