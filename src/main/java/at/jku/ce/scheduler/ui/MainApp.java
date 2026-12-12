package at.jku.ce.scheduler.ui;

import at.jku.ce.scheduler.data.Weather;
import at.jku.ce.scheduler.logic.EnergySimulator;
import at.jku.ce.scheduler.logic.PlanningService;
import at.jku.ce.scheduler.logic.PlanningService.DayKind;
import at.jku.ce.scheduler.logic.PlanningService.Plan;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.wot.ThingClient;
import at.jku.ce.scheduler.wot.ThingServer;
import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Präsentationsschicht. Links die Eingabe, rechts die Antwort. Jede Änderung plant sofort neu
 * (im Hintergrund, weil Wetter-API und WoT übers Netz gehen). Keine Rechenlogik hier.
 */
public class MainApp extends Application {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN);
    private static final Locale DE = Locale.GERMAN;

    private ThingServer server;
    private PlanningService service;

    private final ToggleGroup deviceGroup = new ToggleGroup();
    private final DatePicker datePicker = new DatePicker();
    private final Label dayHint = new Label();
    private final Spinner<Integer> finishBy = new Spinner<>(1, 24, 24);
    private final CheckBox compareCheck = new CheckBox("Mit eigener Startzeit vergleichen");
    private final Spinner<Integer> fixedStart = new Spinner<>(0, 23, 18);

    private final Label dateLine = new Label();
    private final Label headline = new Label("Wähle links ein Gerät und einen Tag.");
    private final Label subline = new Label("Der Plan wird sofort berechnet.");
    private final Label saving = new Label();
    private final DayRibbon ribbon = new DayRibbon();
    private final VBox comparison = new VBox(10);
    private final Label weatherLine = new Label();
    private final Label wotLine = new Label();
    private final ProgressIndicator busy = new ProgressIndicator();

    private int requestId;

    @Override
    public void init() throws Exception {
        // WoT-Server mit den simulierten Geräten im selben Prozess (nur localhost, Port 8080)
        try {
            server = new ThingServer(Device.defaults(), 8080);
        } catch (java.net.BindException e) {
            server = new ThingServer(Device.defaults(), 0);   // 8080 belegt: freien Port nehmen
        }
        server.start();
        System.out.println("WoT-Server: " + server.baseUrl() + "/things");
        service = new PlanningService(Device.defaults(), new ThingClient(server.baseUrl()));
    }

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("app");
        root.setLeft(buildSidebar());
        root.setCenter(buildMain());

        Scene scene = new Scene(root, 1180, 760);
        scene.getStylesheets().add(getClass().getResource("/ui/style.css").toExternalForm());
        stage.setTitle("Energie-Scheduler");
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        stage.setScene(scene);
        stage.show();
        replan();
    }

    @Override
    public void stop() {
        server.stop();
    }

    // ---------- Eingabe ----------

    private VBox buildSidebar() {
        Label title = new Label("Energie-Scheduler");
        title.getStyleClass().add("app-title");
        Label tagline = new Label("Wann läuft welches Gerät am günstigsten?");
        tagline.getStyleClass().add("muted");
        tagline.setWrapText(true);

        VBox devices = new VBox(6);
        for (Device d : service.devices()) {
            ToggleButton b = new ToggleButton();
            b.setUserData(d);
            b.setToggleGroup(deviceGroup);
            b.getStyleClass().add("device");
            b.setMaxWidth(Double.MAX_VALUE);
            Label name = new Label(d.name());
            name.getStyleClass().add("device-name");
            Label spec = new Label(String.format(DE, "%.1f kW, %s", d.powerKw(), hours(d.durationH())));
            spec.getStyleClass().add("device-spec");
            b.setGraphic(new VBox(2, name, spec));
            devices.getChildren().add(b);
        }
        deviceGroup.selectToggle(deviceGroup.getToggles().get(0));
        // Auswahl darf nicht leer werden
        deviceGroup.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null) deviceGroup.selectToggle(old); else replan();
        });

        datePicker.setValue(service.defaultDate());
        datePicker.setShowWeekNumbers(false);
        datePicker.setMaxWidth(Double.MAX_VALUE);
        datePicker.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                boolean none = empty || service.kind(d) == DayKind.NONE;
                setDisable(none);
                getStyleClass().remove("forecast-day");
                if (!none && service.kind(d) == DayKind.WEATHER_ONLY) {
                    getStyleClass().add("forecast-day");
                }
            }
        });
        datePicker.valueProperty().addListener(o -> replan());
        dayHint.getStyleClass().add("hint");
        dayHint.setWrapText(true);

        finishBy.setMaxWidth(Double.MAX_VALUE);
        finishBy.valueProperty().addListener(o -> replan());

        fixedStart.setMaxWidth(Double.MAX_VALUE);
        fixedStart.disableProperty().bind(compareCheck.selectedProperty().not());
        fixedStart.valueProperty().addListener(o -> { if (compareCheck.isSelected()) replan(); });
        compareCheck.selectedProperty().addListener(o -> replan());
        compareCheck.setWrapText(true);

        Label data = new Label(String.format("Messwerte %s bis %s. Danach rechnet die App mit der "
                        + "Wettervorhersage für Linz.", shortDate(service.firstDate()), shortDate(service.lastMeasuredDate())));
        data.getStyleClass().add("hint");
        data.setWrapText(true);
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        VBox side = new VBox(
                new VBox(4, title, tagline),
                field("Gerät", devices),
                field("Tag", new VBox(6, datePicker, dayHint)),
                field("Spätestens fertig um", withSuffix(finishBy, "Uhr")),
                new VBox(8, compareCheck, withSuffix(fixedStart, "Uhr Start")),
                spacer, data);
        side.setSpacing(24);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(310);
        return side;
    }

    private static VBox field(String label, javafx.scene.Node control) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(8, l, control);
    }

    private static HBox withSuffix(javafx.scene.Node control, String suffix) {
        Label s = new Label(suffix);
        s.getStyleClass().add("muted");
        HBox.setHgrow(control, Priority.ALWAYS);
        HBox box = new HBox(10, control, s);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    // ---------- Ergebnis ----------

    private ScrollPane buildMain() {
        dateLine.getStyleClass().add("date-line");
        headline.getStyleClass().add("headline");
        headline.setWrapText(true);
        subline.getStyleClass().add("subline");
        subline.setWrapText(true);
        saving.getStyleClass().add("saving");
        saving.setVisible(false);
        saving.managedProperty().bind(saving.visibleProperty());

        busy.setMaxSize(22, 22);
        busy.setVisible(false);
        HBox top = new HBox(12, dateLine, busy);
        top.setAlignment(Pos.CENTER_LEFT);

        HBox legend = new HBox(22,
                legendItem(DayRibbon.PRICE.deriveColor(0, 1, 1, 0.5), "Strompreis je Stunde", false),
                legendItem(DayRibbon.SUN, "Sonnenstrom", false),
                legendItem(DayRibbon.TIDE, "Speicherstand", true),
                legendItem(DayRibbon.INK, "Empfohlene Laufzeit", false));
        legend.setAlignment(Pos.CENTER_LEFT);

        VBox dayPanel = new VBox(12, ribbon, legend);
        dayPanel.getStyleClass().add("panel");

        Label compTitle = new Label("So viel kostet der Tag für den ganzen Haushalt");
        compTitle.getStyleClass().add("section-title");

        weatherLine.getStyleClass().add("fact");
        weatherLine.setWrapText(true);
        wotLine.getStyleClass().add("fact");
        wotLine.setWrapText(true);

        VBox main = new VBox(top, headline, subline, saving, dayPanel,
                new VBox(14, compTitle, comparison), new VBox(6, weatherLine, wotLine));
        main.setSpacing(18);
        VBox.setMargin(dayPanel, new Insets(10, 0, 0, 0));
        main.getStyleClass().add("main");

        ScrollPane scroll = new ScrollPane(main);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("main-scroll");
        return scroll;
    }

    private static HBox legendItem(Color c, String text, boolean line) {
        javafx.scene.Node swatch = line ? new Rectangle(16, 3, c) : new Circle(5, c);
        Label l = new Label(text);
        l.getStyleClass().add("legend");
        HBox box = new HBox(7, swatch, l);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    // ---------- Ablauf ----------

    private void replan() {
        if (service == null || deviceGroup.getSelectedToggle() == null) {
            return;
        }
        Device device = (Device) deviceGroup.getSelectedToggle().getUserData();
        LocalDate date = datePicker.getValue();
        updateDayHint(date);
        if (service.kind(date) == DayKind.NONE) {
            showError("Für diesen Tag gibt es keine Daten. Wähle einen Tag im Kalender, der nicht ausgegraut ist.");
            return;
        }
        int finish = finishBy.getValue();
        Integer fixed = compareCheck.isSelected() ? fixedStart.getValue() : null;
        int id = ++requestId;

        Task<Plan> task = new Task<>() {
            @Override protected Plan call() {
                return service.plan(device, date, finish, fixed);
            }
        };
        task.setOnSucceeded(e -> { if (id == requestId) { busy.setVisible(false); showPlan(task.getValue()); } });
        task.setOnFailed(e -> { if (id == requestId) { busy.setVisible(false); showError(task.getException().getMessage()); } });
        busy.setVisible(true);
        Thread t = new Thread(task, "planung");
        t.setDaemon(true);
        t.start();
    }

    private void updateDayHint(LocalDate date) {
        switch (service.kind(date)) {
            case MEASURED -> dayHint.setText("Gemessener PV-Ertrag und Verbrauch dieses Tages.");
            case WEATHER_ONLY -> dayHint.setText("Kein Messwert: PV aus echter Wettervorhersage, Verbrauch als Monatsdurchschnitt.");
            default -> dayHint.setText("Keine Daten für diesen Tag.");
        }
    }

    private void showPlan(Plan p) {
        dateLine.setText(cap(p.date().format(DAY)));
        headline.setText(String.format("%s um %02d:00 Uhr starten", p.device().name(), p.start2()));
        subline.setText(String.format(DE, "Fertig um %02d:00 Uhr. Der Haushalt bezahlt an diesem Tag %s für Netzstrom.",
                p.finishHour(), eur(p.result2().costEur())));
        headline.getStyleClass().remove("error");

        double s = p.savingEur();
        if (s > 0.005) {
            saving.setText(String.format(DE, "%s günstiger als nach Netzpreis allein geplant (%02d:00 Uhr)",
                    eur(s), p.start1()));
            saving.getStyleClass().remove("neutral");
        } else {
            saving.setText("Gleich günstig wie nach Netzpreis allein geplant: An diesem Tag reicht der Sonnenstrom nicht für einen Vorteil.");
            if (!saving.getStyleClass().contains("neutral")) saving.getStyleClass().add("neutral");
        }
        saving.setVisible(true);

        ribbon.show(p);
        showComparison(p);

        Weather w = p.weather();
        if (w != null) {
            weatherLine.setText(String.format(DE, "%s in Linz: %.1f kWh/m² Sonneneinstrahlung, bis %.0f °C, im Schnitt %.0f %% bewölkt. Quelle: Open-Meteo.",
                    w.forecast() ? "Wettervorhersage" : "Wetter", w.radiationKwhM2(), w.maxTemperature(), w.meanCloudCover()));
        } else {
            weatherLine.setText("Wetterdaten nicht abrufbar (" + p.weatherError() + "). Der gemessene PV-Ertrag ist "
                    + "deshalb gleichmäßig zwischen 6 und 20 Uhr verteilt.");
        }
        wotLine.setText(String.format("Das Gerät hat den Plan über die WoT-Schnittstelle bekommen und meldet: %s ab %02d:00 Uhr.",
                "RUNNING".equals(p.thingStatus()) ? "eingeplant" : p.thingStatus(), p.start2()));
    }

    private void showComparison(Plan p) {
        comparison.getChildren().clear();
        double max = Math.max(p.result1().costEur(), p.result2().costEur());
        if (p.fixedResult() != null) max = Math.max(max, p.fixedResult().costEur());
        comparison.getChildren().add(costRow("Empfohlen: mit Sonne und Speicher", p.start2(), p.result2(), max, true));
        comparison.getChildren().add(costRow("Nur nach Netzpreis", p.start1(), p.result1(), max, false));
        if (p.fixedResult() != null) {
            comparison.getChildren().add(costRow("Deine Startzeit", p.fixedStart(), p.fixedResult(), max, false));
        }
    }

    private static GridPane costRow(String name, int start, EnergySimulator.Result r, double max, boolean best) {
        Label n = new Label(name);
        n.getStyleClass().add(best ? "row-name-best" : "row-name");
        Label when = new Label(String.format("ab %02d:00", start));
        when.getStyleClass().add("muted");
        Label cost = new Label(eur(r.costEur()));
        cost.getStyleClass().add(best ? "row-cost-best" : "row-cost");

        Region bar = new Region();
        bar.getStyleClass().add(best ? "bar-best" : "bar");
        double rel = max > 0 ? Math.max(0.02, r.costEur() / max) : 0.02;
        StackPane track = new StackPane(bar);
        track.getStyleClass().add("bar-track");
        track.setAlignment(Pos.CENTER_LEFT);
        bar.maxWidthProperty().bind(track.widthProperty().multiply(rel));
        bar.setMinHeight(8);
        bar.setMaxHeight(8);

        GridPane row = new GridPane();
        row.setHgap(16);
        ColumnConstraints c0 = new ColumnConstraints(250);
        ColumnConstraints c1 = new ColumnConstraints(70);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHgrow(Priority.ALWAYS);
        ColumnConstraints c3 = new ColumnConstraints(80);
        c3.setHalignment(javafx.geometry.HPos.RIGHT);
        row.getColumnConstraints().addAll(c0, c1, c2, c3);
        row.addRow(0, n, when, track, cost);
        return row;
    }

    private void showError(String message) {
        busy.setVisible(false);
        headline.setText("Kein Plan möglich");
        if (!headline.getStyleClass().contains("error")) headline.getStyleClass().add("error");
        subline.setText(message);
        saving.setVisible(false);
        ribbon.show(null);
        comparison.getChildren().clear();
        weatherLine.setText("");
        wotLine.setText("");
    }

    // ---------- Formatierung ----------

    private static String eur(double v) {
        return String.format(DE, "%.2f €", v);
    }

    private static String hours(double h) {
        return h == Math.floor(h) ? String.format("%.0f h", h) : String.format(DE, "%.1f h", h);
    }

    private static String shortDate(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("d.M.yyyy"));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
