package at.jku.ce.scheduler.ui;

import at.jku.ce.scheduler.data.TariffSettings;
import at.jku.ce.scheduler.data.Weather;
import at.jku.ce.scheduler.logic.EnergySimulator;
import at.jku.ce.scheduler.logic.PlanningService;
import at.jku.ce.scheduler.logic.PlanningService.DayKind;
import at.jku.ce.scheduler.logic.PlanningService.Plan;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.Tariff;
import at.jku.ce.scheduler.wot.ThingClient;
import at.jku.ce.scheduler.wot.ThingServer;
import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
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
 * Präsentationsschicht im Stil der Tracker-App. Links die Eingabe, rechts das Ergebnis.
 * Jede Änderung plant sofort neu (im Hintergrund, weil Wetter-API und WoT übers Netz gehen).
 * Keine Rechenlogik hier, alles läuft über den PlanningService.
 */
public class MainApp extends Application {

    private static final Locale DE = Locale.GERMAN;
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", DE);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("EEE, d. MMM yyyy", DE);
    private static final int[] FINISH_OPTIONS = {24, 7, 12, 18, 22};
    private static final int[] EARLIEST_OPTIONS = {0, 6, 9, 12, 18, 22};

    private ThingServer server;
    private PlanningService service;

    // Eingabe
    private final ToggleGroup deviceGroup = new ToggleGroup();
    private final ToggleGroup finishGroup = new ToggleGroup();
    private final ToggleGroup earliestGroup = new ToggleGroup();
    private final DatePicker datePicker = new DatePicker();
    private final Label dayTitle = new Label();
    private final Label dayKind = new Label();
    private final Button prevDay = new Button("‹");
    private final Button nextDay = new Button("›");
    private final CheckBox compareCheck = new CheckBox("Mit eigener Startzeit vergleichen");
    private final Spinner<Integer> fixedStart = new Spinner<>(0, 23, 18);
    private final TariffSettings tariffSettings = new TariffSettings();
    private final TextField energyField = new TextField();
    private final TextField gridField = new TextField();
    private final TextField feedInField = new TextField();
    private final Label tariffStatus = new Label();

    // Ergebnis
    private final Label dateLine = new Label();
    private final ProgressIndicator busy = new ProgressIndicator();
    private final Label heroCaption = new Label();
    private final Label heroTime = new Label();
    private final Label heroText = new Label();
    private final Label costValue = new Label();
    private final Label savingValue = new Label();
    private final Label note = new Label();
    private final DayRibbon ribbon = new DayRibbon();
    private final VBox comparison = new VBox(16);
    private final GridPane facts = new GridPane();
    private final VBox resultBody = new VBox(16);

    private int requestId;

    @Override
    public void init() throws Exception {
        // WoT-Server mit den simulierten Geräten im selben Prozess (nur localhost)
        try {
            server = new ThingServer(Device.defaults(), 8080);
        } catch (java.net.BindException e) {
            server = new ThingServer(Device.defaults(), 0);   // 8080 belegt: freien Port nehmen
        }
        server.start();
        System.out.println("WoT-Server: " + server.baseUrl() + "/things");
        service = new PlanningService(Device.defaults(), new ThingClient(server.baseUrl()));
        service.setStandardTariff(tariffSettings.load(service.standardTariff()));
    }

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("app");
        root.setLeft(buildSidebar());
        root.setCenter(buildMain());

        Scene scene = new Scene(root, 1200, 800, Color.web("#0F0F10"));
        scene.getStylesheets().add(getClass().getResource("/ui/style.css").toExternalForm());
        stage.setTitle("Energie-Scheduler");
        stage.setMinWidth(1040);
        stage.setMinHeight(700);
        stage.setScene(scene);
        stage.show();
        replan();
    }

    @Override
    public void stop() {
        server.stop();
    }

    // ---------------------------------------------------------------- Eingabe

    private ScrollPane buildSidebar() {
        Label title = new Label("Energie-Scheduler");
        title.getStyleClass().add("app-title");
        Label tagline = wrap(new Label("Wann läuft welches Gerät am günstigsten?"), "muted");

        VBox devices = new VBox(8);
        for (Device d : service.devices()) {
            devices.getChildren().add(deviceRow(d));
        }
        deviceGroup.selectToggle(deviceGroup.getToggles().get(0));
        keepSelected(deviceGroup);

        // Tag: Pfeile springen zum vorigen/nächsten Tag mit Daten, Kalender für größere Sprünge
        prevDay.getStyleClass().add("icon-btn");
        nextDay.getStyleClass().add("icon-btn");
        prevDay.setOnAction(e -> step(-1));
        nextDay.setOnAction(e -> step(1));
        dayTitle.getStyleClass().add("day-title");
        wrap(dayKind, "small");
        VBox dayText = new VBox(2, dayTitle, dayKind);
        HBox.setHgrow(dayText, Priority.ALWAYS);
        dayText.setAlignment(Pos.CENTER_LEFT);
        HBox dayNav = new HBox(12, prevDay, dayText, nextDay);
        dayNav.setAlignment(Pos.CENTER_LEFT);

        datePicker.setValue(service.defaultDate());
        datePicker.setShowWeekNumbers(false);
        datePicker.setMaxWidth(Double.MAX_VALUE);
        datePicker.setPromptText("Datum wählen");
        datePicker.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                DayKind k = empty ? DayKind.NONE : service.kind(d);
                setDisable(k == DayKind.NONE);
                getStyleClass().remove("forecast-day");
                if (k == DayKind.WEATHER_ONLY) getStyleClass().add("forecast-day");
            }
        });
        datePicker.valueProperty().addListener(o -> replan());

        // Fertig bis: wenige klare Optionen statt Zahlenfeld
        FlowPane finishChips = new FlowPane(8, 8);
        for (int h : FINISH_OPTIONS) {
            ToggleButton chip = new ToggleButton(h == 24 ? "Egal" : String.format("%02d:00", h));
            chip.setUserData(h);
            chip.setToggleGroup(finishGroup);
            chip.getStyleClass().add("chip");
            finishChips.getChildren().add(chip);
        }
        finishGroup.selectToggle(finishGroup.getToggles().get(0));
        keepSelected(finishGroup);

        // Frühestens ab: untere Grenze des Zeitfensters
        FlowPane earliestChips = new FlowPane(8, 8);
        for (int h : EARLIEST_OPTIONS) {
            ToggleButton chip = new ToggleButton(h == 0 ? "Egal" : String.format("%02d:00", h));
            chip.setUserData(h);
            chip.setToggleGroup(earliestGroup);
            chip.getStyleClass().add("chip");
            earliestChips.getChildren().add(chip);
        }
        earliestGroup.selectToggle(earliestGroup.getToggles().get(0));
        keepSelected(earliestGroup);

        fixedStart.setMaxWidth(110);
        fixedStart.disableProperty().bind(compareCheck.selectedProperty().not());
        fixedStart.valueProperty().addListener(o -> { if (compareCheck.isSelected()) replan(); });
        compareCheck.selectedProperty().addListener(o -> replan());
        HBox fixedRow = new HBox(10, fixedStart, wrap(new Label("Uhr Start"), "muted"));
        fixedRow.setAlignment(Pos.CENTER_LEFT);

        Label data = wrap(new Label(String.format("Messwerte vom %s bis %s. Danach rechnet die App mit der "
                + "echten Wettervorhersage für Linz (blau im Kalender).",
                service.firstDate().format(DateTimeFormatter.ofPattern("d.M.yyyy")),
                service.lastMeasuredDate().format(DateTimeFormatter.ofPattern("d.M.yyyy")))), "small");

        VBox side = new VBox(26,
                new VBox(4, title, tagline),
                section("Gerät", devices),
                section("Tag", new VBox(12, dayNav, datePicker)),
                section("Frühestens ab", earliestChips),
                section("Spätestens fertig um", finishChips),
                section("Vergleich", new VBox(10, compareCheck, fixedRow)),
                section("Standardtarif", buildTariffEditor()),
                data);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(340);
        side.setMaxWidth(340);

        ScrollPane scroll = new ScrollPane(side);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("main-scroll");
        scroll.setPrefWidth(352);
        return scroll;
    }

    /** Drei Felder für den Tarif des eigenen Anbieters. Übernahme mit Enter oder beim Verlassen. */
    private VBox buildTariffEditor() {
        Tariff t = service.standardTariff();
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        ColumnConstraints label = new ColumnConstraints();
        label.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(label, new ColumnConstraints(90), new ColumnConstraints());
        tariffRow(grid, 0, "Energiepreis", energyField, t.energyCt());
        tariffRow(grid, 1, "Netztarif", gridField, t.gridCt());
        tariffRow(grid, 2, "Einspeisung", feedInField, t.feedInCt());
        wrap(tariffStatus, "small");
        tariffStatus.setText("Gilt für alle Tage ohne eigene Zeile in tarif.csv. Werte vom Anbieter inkl. MwSt.");
        return new VBox(10, grid, tariffStatus);
    }

    private void tariffRow(GridPane grid, int row, String name, TextField field, double value) {
        Label n = new Label(name);
        n.getStyleClass().add("muted");
        field.setText(fmt2(value));
        field.getStyleClass().add("num-field");
        field.setOnAction(e -> applyTariff());
        field.focusedProperty().addListener((o, was, now) -> { if (!now) applyTariff(); });
        Label unit = new Label("ct/kWh");
        unit.getStyleClass().add("small");
        grid.addRow(row, n, field, unit);
    }

    private void applyTariff() {
        try {
            Tariff t = new Tariff(parse(energyField), parse(gridField), parse(feedInField));
            if (t.equals(service.standardTariff())) return;
            service.setStandardTariff(t);
            tariffSettings.save(t);
            tariffStatus.getStyleClass().remove("error-text");
            tariffStatus.setText("Gespeichert. Gilt für alle Tage ohne eigene Zeile in tarif.csv.");
            replan();
        } catch (IllegalArgumentException e) {
            if (!tariffStatus.getStyleClass().contains("error-text")) tariffStatus.getStyleClass().add("error-text");
            tariffStatus.setText("Bitte nur Zahlen ab 0 eingeben, z. B. 16,9.");
        }
    }

    private static double parse(TextField f) {
        return Double.parseDouble(f.getText().trim().replace(',', '.'));
    }

    private static String fmt2(double v) {
        return String.format(DE, "%.2f", v);
    }

    private ToggleButton deviceRow(Device d) {
        Label kw = new Label(String.format(DE, d.powerKw() == Math.floor(d.powerKw()) ? "%.0f" : "%.1f", d.powerKw()));
        StackPane tile = new StackPane(kw);
        tile.getStyleClass().add("tile");

        Label name = new Label(d.name());
        name.getStyleClass().add("row-name");
        Label spec = new Label(String.format(DE, "%s kW, läuft %s", fmt(d.powerKw()), hours(d.durationH())));
        spec.getStyleClass().add("row-sub");
        VBox text = new VBox(2, name, spec);

        HBox graphic = new HBox(12, tile, text);
        graphic.setAlignment(Pos.CENTER_LEFT);
        ToggleButton b = new ToggleButton();
        b.setGraphic(graphic);
        b.setUserData(d);
        b.setToggleGroup(deviceGroup);
        b.getStyleClass().add("rowcard");
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    /** Eine Auswahl darf nie leer werden; jede Änderung plant neu. */
    private void keepSelected(ToggleGroup group) {
        group.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null) group.selectToggle(old); else replan();
        });
    }

    private void step(int direction) {
        LocalDate d = datePicker.getValue() == null ? service.defaultDate() : datePicker.getValue();
        for (int i = 0; i < 4000; i++) {
            d = d.plusDays(direction);
            if (d.isBefore(service.firstDate()) || d.isAfter(service.lastDate())) return;
            if (service.kind(d) != DayKind.NONE) {
                datePicker.setValue(d);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- Ergebnis

    private ScrollPane buildMain() {
        dateLine.getStyleClass().add("muted");
        busy.setMaxSize(18, 18);
        busy.setVisible(false);
        HBox top = new HBox(10, dateLine, busy);
        top.setAlignment(Pos.CENTER_LEFT);

        // Empfehlung
        heroCaption.getStyleClass().add("section");
        heroTime.getStyleClass().add("hero-time");
        wrap(heroText, "hero-text");
        VBox heroLeft = new VBox(4, heroCaption, heroTime, heroText);
        HBox.setHgrow(heroLeft, Priority.ALWAYS);
        HBox stats = new HBox(28, stat(costValue, "Netzstrom für den Tag"), stat(savingValue, "gespart gegenüber Netzpreis-Plan"));
        stats.setAlignment(Pos.TOP_RIGHT);
        HBox heroRow = new HBox(24, heroLeft, stats);
        wrap(note, "pill");
        note.setMaxWidth(Double.MAX_VALUE);
        VBox hero = card(new VBox(16, heroRow, note));

        // Tagesverlauf
        Label dayTitleLbl = new Label("Tagesverlauf");
        dayTitleLbl.getStyleClass().add("card-title");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox legend = new HBox(18,
                legendItem(DayRibbon.PRICE.deriveColor(0, 1, 1, 0.6), "Strompreis", false),
                legendItem(DayRibbon.SUN, "Sonnenstrom", false),
                legendItem(DayRibbon.TIDE, "Speicher", true),
                legendItem(DayRibbon.INK, "Laufzeit", false));
        legend.setAlignment(Pos.CENTER_RIGHT);
        HBox dayHead = new HBox(dayTitleLbl, grow, legend);
        dayHead.setAlignment(Pos.CENTER_LEFT);
        VBox dayCard = card(new VBox(10, dayHead, ribbon));

        // Vergleich und Fakten nebeneinander
        Label cmpTitle = new Label("Kostenvergleich für den Haushalt");
        cmpTitle.getStyleClass().add("card-title");
        VBox cmpCard = card(new VBox(16, cmpTitle, comparison));
        Label factTitle = new Label("Wetter und Gerät");
        factTitle.getStyleClass().add("card-title");
        facts.setHgap(16);
        facts.setVgap(10);
        ColumnConstraints k = new ColumnConstraints(120);
        ColumnConstraints v = new ColumnConstraints();
        v.setHgrow(Priority.ALWAYS);
        facts.getColumnConstraints().addAll(k, v);
        VBox factCard = card(new VBox(16, factTitle, facts));
        HBox.setHgrow(cmpCard, Priority.ALWAYS);
        HBox.setHgrow(factCard, Priority.ALWAYS);
        cmpCard.setPrefWidth(1);
        factCard.setPrefWidth(1);
        HBox bottom = new HBox(16, cmpCard, factCard);

        resultBody.getChildren().addAll(dayCard, bottom);
        VBox main = new VBox(16, top, hero, resultBody);
        main.getStyleClass().add("main");

        ScrollPane scroll = new ScrollPane(main);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("main-scroll");
        return scroll;
    }

    // ---------------------------------------------------------------- Ablauf

    private void replan() {
        if (service == null || deviceGroup.getSelectedToggle() == null || finishGroup.getSelectedToggle() == null
                || earliestGroup.getSelectedToggle() == null) {
            return;
        }
        Device device = (Device) deviceGroup.getSelectedToggle().getUserData();
        int finish = (Integer) finishGroup.getSelectedToggle().getUserData();
        int earliest = (Integer) earliestGroup.getSelectedToggle().getUserData();
        LocalDate date = datePicker.getValue();
        Integer fixed = compareCheck.isSelected() ? fixedStart.getValue() : null;
        updateDayNav(date);
        if (service.kind(date) == DayKind.NONE) {
            showError("Keine Daten für diesen Tag", "Wähle einen Tag, der im Kalender nicht ausgegraut ist.");
            return;
        }
        int id = ++requestId;
        Task<Plan> task = new Task<>() {
            @Override protected Plan call() {
                return service.plan(device, date, earliest, finish, fixed);
            }
        };
        task.setOnSucceeded(e -> { if (id == requestId) { busy.setVisible(false); showPlan(task.getValue()); } });
        task.setOnFailed(e -> { if (id == requestId) { busy.setVisible(false);
            showError("Kein Plan möglich", task.getException().getMessage()); } });
        busy.setVisible(true);
        Thread t = new Thread(task, "planung");
        t.setDaemon(true);
        t.start();
    }

    private void updateDayNav(LocalDate date) {
        dayTitle.setText(date == null ? "Kein Tag gewählt" : cap(date.format(SHORT)));
        switch (service.kind(date)) {
            case MEASURED -> dayKind.setText("Gemessene Werte");
            case WEATHER_ONLY -> dayKind.setText("Wettervorhersage, Verbrauch geschätzt");
            default -> dayKind.setText("Keine Daten");
        }
        prevDay.setDisable(date == null || !date.isAfter(service.firstDate()));
        nextDay.setDisable(date == null || !date.isBefore(service.lastDate()));
    }

    private void showPlan(Plan p) {
        resultBody.setVisible(true);
        resultBody.setManaged(true);
        dateLine.setText(cap(p.date().format(LONG)));
        heroCaption.setText("Empfehlung für " + p.device().name());
        heroTime.getStyleClass().setAll("label", "hero-time");
        heroTime.setText(String.format("%02d:00 – %02d:00", p.start2(), p.finishHour()));
        heroText.setText(String.format("Um %02d:00 Uhr starten, um %02d:00 Uhr fertig.", p.start2(), p.finishHour()));

        costValue.setText(eur(p.result2().costEur()));
        double s = p.savingEur();
        savingValue.setText(eur(Math.max(0, s)));
        savingValue.getStyleClass().remove("good");
        note.getStyleClass().remove("good");
        if (s > 0.005) {
            savingValue.getStyleClass().add("good");
            note.getStyleClass().add("good");
            note.setText(String.format("Mit Sonnenstrom und Speicher ist dieser Zeitpunkt günstiger als %02d:00 Uhr, "
                    + "wo der Netzstrom am billigsten wäre.", p.start1()));
        } else {
            note.setText("Heute bringt die Sonne keinen Vorteil. Der günstigste Netzpreis entscheidet.");
        }

        ribbon.show(p);
        showComparison(p);
        showFacts(p);
    }

    private void showComparison(Plan p) {
        comparison.getChildren().clear();
        double max = Math.max(p.result1().costEur(), p.result2().costEur());
        if (p.fixedResult() != null) max = Math.max(max, p.fixedResult().costEur());
        comparison.getChildren().add(cmpRow("Empfehlung, ab " + hh(p.start2()), p.result2(), max, true));
        comparison.getChildren().add(cmpRow("Nur nach Netzpreis, ab " + hh(p.start1()), p.result1(), max, false));
        if (p.fixedResult() != null) {
            comparison.getChildren().add(cmpRow("Deine Startzeit, ab " + hh(p.fixedStart()), p.fixedResult(), max, false));
        }
    }

    private void showFacts(Plan p) {
        facts.getChildren().clear();
        int r = 0;
        Weather w = p.weather();
        if (w != null) {
            fact(r++, "Sonne", String.format(DE, "%.1f kWh/m²", w.radiationKwhM2()));
            fact(r++, "Temperatur", String.format(DE, "bis %.0f °C", w.maxTemperature()));
            fact(r++, "Bewölkung", String.format(DE, "%.0f %%", w.meanCloudCover()));
            fact(r++, "Quelle", w.forecast() ? "Open-Meteo, Vorhersage" : "Open-Meteo, gemessen");
        } else {
            fact(r++, "Wetter", "Nicht abrufbar. PV gleichmäßig 6–20 Uhr verteilt.");
        }
        fact(r++, "Tarif", String.format(DE, "%s ct + %s ct Netz, Einspeisung %s ct (%s)",
                fmt2(p.tariff().energyCt()), fmt2(p.tariff().gridCt()), fmt2(p.tariff().feedInCt()),
                p.standardTariff() ? "Standardtarif" : "aus tarif.csv"));
        Label status = new Label("RUNNING".equals(p.thingStatus())
                ? "Eingeplant ab " + hh(p.start2()) : String.valueOf(p.thingStatus()));
        status.getStyleClass().addAll("pill", "good");
        Label key = new Label("Gerät (WoT)");
        key.getStyleClass().add("fact-key");
        facts.addRow(r, key, status);
    }

    private void fact(int row, String key, String value) {
        Label k = new Label(key);
        k.getStyleClass().add("fact-key");
        facts.addRow(row, k, wrap(new Label(value), "fact-value"));
    }

    private void showError(String title, String message) {
        busy.setVisible(false);
        heroCaption.setText("");
        heroTime.getStyleClass().setAll("label", "hero-error");
        heroTime.setText(title);
        heroText.setText(message);
        costValue.setText("–");
        savingValue.setText("–");
        savingValue.getStyleClass().remove("good");
        note.getStyleClass().remove("good");
        note.setText("Die Planung läuft automatisch, sobald ein gültiger Tag gewählt ist.");
        resultBody.setVisible(false);
        resultBody.setManaged(false);
        ribbon.show(null);
    }

    // ---------------------------------------------------------------- Bausteine

    private static VBox section(String label, Node content) {
        Label l = new Label(label);
        l.getStyleClass().add("section");
        return new VBox(10, l, content);
    }

    private static VBox card(Node content) {
        VBox c = new VBox(content);
        c.getStyleClass().add("card");
        return c;
    }

    private static VBox stat(Label value, String caption) {
        value.getStyleClass().add("stat-value");
        Label c = new Label(caption);
        c.getStyleClass().add("stat-label");
        VBox box = new VBox(2, value, c);
        box.setAlignment(Pos.TOP_RIGHT);
        return box;
    }

    private static VBox cmpRow(String name, EnergySimulator.Result r, double max, boolean best) {
        Label n = new Label(name);
        n.getStyleClass().add("cmp-name");
        Label v = new Label(eur(r.costEur()));
        v.getStyleClass().add("cmp-value");
        if (best) v.getStyleClass().add("best");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox line = new HBox(n, grow, v);

        Region fill = new Region();
        fill.getStyleClass().add("bar-fill");
        if (best) fill.getStyleClass().add("best");
        StackPane bar = new StackPane(fill);
        bar.getStyleClass().add("bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        double rel = max > 0 ? Math.max(0.02, r.costEur() / max) : 0.02;
        fill.maxWidthProperty().bind(bar.widthProperty().multiply(rel));
        return new VBox(7, line, bar);
    }

    private static HBox legendItem(Color c, String text, boolean line) {
        Node swatch = line ? new Rectangle(14, 3, c) : new Circle(4.5, c);
        Label l = new Label(text);
        l.getStyleClass().add("legend");
        HBox box = new HBox(6, swatch, l);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Umbrechende Labels brauchen eine Mindesthöhe, sonst kürzt JavaFX mit „…“. */
    private static Label wrap(Label l, String style) {
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().add(style);
        return l;
    }

    private static String eur(double v) {
        return String.format(DE, "%.2f €", v);
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.format("%.0f", v) : String.format(DE, "%.1f", v);
    }

    private static String hours(double h) {
        return h == 1 ? "1 Stunde" : fmt(h) + " Stunden";
    }

    private static String hh(int hour) {
        return String.format("%02d:00", hour);
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
