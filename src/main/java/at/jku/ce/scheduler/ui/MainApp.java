package at.jku.ce.scheduler.ui;

import at.jku.ce.scheduler.logic.PlanningService;
import at.jku.ce.scheduler.logic.PlanningService.Plan;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.wot.ThingClient;
import at.jku.ce.scheduler.wot.ThingServer;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.time.LocalDate;

/**
 * Präsentationsschicht: Eingabe links, Ergebnis rechts. Enthält keine Rechenlogik,
 * sondern ruft nur den PlanningService auf.
 */
public class MainApp extends Application {

    private ThingServer server;
    private PlanningService service;

    private final ComboBox<Device> deviceBox = new ComboBox<>();
    private final DatePicker datePicker = new DatePicker();
    private final Spinner<Integer> finishBy = new Spinner<>(1, 24, 24);
    private final CheckBox fixedCheck = new CheckBox("Feste Startzeit vergleichen");
    private final Spinner<Integer> fixedStart = new Spinner<>(0, 23, 18);
    private final Label resultLabel = new Label("Gerät, Datum und Uhrzeit wählen, dann „Planen“.");
    private final LineChart<String, Number> chart = new LineChart<>(new CategoryAxis(), new NumberAxis());

    @Override
    public void init() throws Exception {
        // WoT-Server mit den simulierten Geräten im selben Prozess starten (nur localhost)
        server = new ThingServer(Device.defaults(), 0);
        server.start();
        service = new PlanningService(Device.defaults(), new ThingClient(server.baseUrl()));
    }

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane(buildResult(), null, null, null, buildInput());
        stage.setTitle("Smarter Energie-Scheduler");
        stage.setScene(new Scene(root, 1100, 650));
        stage.show();
    }

    @Override
    public void stop() {
        server.stop();
    }

    private VBox buildInput() {
        deviceBox.getItems().setAll(service.devices());
        deviceBox.getSelectionModel().selectFirst();
        deviceBox.setConverter(new StringConverter<>() {
            @Override public String toString(Device d) {
                return d == null ? "" : d.name() + " (" + d.powerKw() + " kW, " + d.durationH() + " h)";
            }
            @Override public Device fromString(String s) {
                return null;
            }
        });

        datePicker.setValue(service.lastDate().withDayOfMonth(1).minusMonths(3)); // ein Sommertag
        datePicker.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setDisable(empty || d == null || !service.hasData(d));
            }
        });

        fixedStart.disableProperty().bind(fixedCheck.selectedProperty().not());
        Button planButton = new Button("Planen");
        planButton.setDefaultButton(true);
        planButton.setMaxWidth(Double.MAX_VALUE);
        planButton.setOnAction(e -> plan());

        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(10);
        form.addRow(0, new Label("Gerät"), deviceBox);
        form.addRow(1, new Label("Datum"), datePicker);
        form.addRow(2, new Label("Fertig bis (Uhr)"), finishBy);
        form.add(fixedCheck, 0, 3, 2, 1);
        form.addRow(4, new Label("Startzeit (Uhr)"), fixedStart);

        Label hint = new Label("Daten: " + service.firstDate() + " bis " + service.lastDate());
        hint.setWrapText(true);
        VBox box = new VBox(16, new Label("Eingabe"), form, planButton, hint);
        box.setPadding(new Insets(16));
        box.setPrefWidth(330);
        return box;
    }

    private VBox buildResult() {
        chart.setTitle("Tagesverlauf");
        chart.setCreateSymbols(false);
        chart.setAnimated(false);
        chart.getXAxis().setLabel("Stunde");
        resultLabel.setWrapText(true);
        resultLabel.setStyle("-fx-font-size: 14px;");
        VBox box = new VBox(12, new Label("Ergebnis"), resultLabel, chart);
        box.setPadding(new Insets(16));
        VBox.setVgrow(chart, javafx.scene.layout.Priority.ALWAYS);
        return box;
    }

    private void plan() {
        if (datePicker.getValue() == null || !service.hasData(datePicker.getValue())) {
            new Alert(Alert.AlertType.WARNING, "Für dieses Datum gibt es keine Daten.").showAndWait();
            return;
        }
        try {
            Integer fixed = fixedCheck.isSelected() ? fixedStart.getValue() : null;
            Plan p = service.plan(deviceBox.getValue(), datePicker.getValue(), finishBy.getValue(), fixed);
            showResult(p);
        } catch (RuntimeException ex) {
            new Alert(Alert.AlertType.WARNING, ex.getMessage()).showAndWait();
        }
    }

    private void showResult(Plan p) {
        double base = p.result1().costEur();
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%s, %s%n%n", p.device().name(), p.date()));
        sb.append(String.format("Algorithmus 1 (nur Preis):      Start %02d:00   Tageskosten %.2f €%n",
                p.start1(), p.result1().costEur()));
        sb.append(String.format("Algorithmus 2 (PV + Speicher):  Start %02d:00   Tageskosten %.2f €%n",
                p.start2(), p.result2().costEur()));
        sb.append(String.format("Einsparung Algorithmus 2:  %.2f €%s%n", p.savingEur(),
                base > 0 ? String.format(" (%.1f %%)", p.savingEur() / base * 100) : ""));
        if (p.fixedResult() != null) {
            sb.append(String.format("Feste Startzeit %02d:00:  Tageskosten %.2f €%n",
                    p.fixedStart(), p.fixedResult().costEur()));
        }
        sb.append(String.format("%nGerät über WoT gestartet um %02d:00, Status: %s", p.start2(), p.thingStatus()));
        resultLabel.setText(sb.toString());

        chart.getData().setAll(
                series("Preis (ct/kWh)", p.profile().priceCt()),
                series("PV (kWh)", p.profile().pvKwh()),
                series("Speicher (kWh)", p.result2().socKwh()),
                series("Gerät (kWh)", p.result2().deviceKwh()));
    }

    private static XYChart.Series<String, Number> series(String name, double[] values) {
        XYChart.Series<String, Number> s = new XYChart.Series<>();
        s.setName(name);
        for (int h = 0; h < values.length; h++) {
            s.getData().add(new XYChart.Data<>(String.valueOf(h), values[h]));
        }
        return s;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
