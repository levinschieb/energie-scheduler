package at.jku.ce.scheduler.ui;

/**
 * Startklasse für IntelliJ (Rechtsklick → Run). Umgeht den Fehler
 * „JavaFX runtime components are missing“, der auftritt, wenn man MainApp direkt startet.
 */
public class Launcher {
    public static void main(String[] args) {
        MainApp.main(args);
    }
}
