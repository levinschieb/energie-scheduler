package at.jku.ce.scheduler.ui;

import at.jku.ce.scheduler.logic.PlanningService.Plan;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Der Tag als Band: Strompreis je Stunde (Balken), PV-Erzeugung (gelbe Fläche),
 * Speicherstand (Linie) und das geplante Gerät (Block unten).
 * Reine Anzeige, rechnet nichts selbst.
 */
public class DayRibbon extends Region {

    static final Color INK = Color.web("#F4F4F5");
    static final Color MUTED = Color.web("#A1A1A6");
    static final Color LINE = Color.web("#303033");
    static final Color PRICE = Color.web("#4DA3FF");
    static final Color SUN = Color.web("#FFB340");
    static final Color TIDE = Color.web("#30D58F");
    static final Color ON_INK = Color.web("#0F0F10");

    private static final String FONT = "System";
    private static final double PAD_L = 8, PAD_R = 8, PAD_T = 18, AXIS_H = 26, BLOCK_H = 26, GAP = 10;

    private final Canvas canvas = new Canvas();
    private Plan plan;

    public DayRibbon() {
        getChildren().add(canvas);
        setMinHeight(260);
        setPrefHeight(300);
        widthProperty().addListener(o -> draw());
        heightProperty().addListener(o -> draw());
    }

    public void show(Plan plan) {
        this.plan = plan;
        draw();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        draw();
    }

    private void draw() {
        double w = getWidth(), h = getHeight();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        if (w < 50 || h < 50) {
            return;
        }
        double plotW = w - PAD_L - PAD_R;
        double colW = plotW / 24;
        double blockTop = h - AXIS_H - BLOCK_H;
        double plotBottom = blockTop - GAP;
        double plotH = plotBottom - PAD_T;

        drawHourGrid(g, colW, plotBottom, h);
        if (plan == null) {
            g.setFill(MUTED);
            g.setFont(Font.font(FONT, 14));
            g.setTextAlign(TextAlignment.CENTER);
            g.setTextBaseline(VPos.CENTER);
            g.fillText("Der Tagesverlauf erscheint, sobald ein Plan berechnet ist.", w / 2, PAD_T + plotH / 2);
            return;
        }

        double[] price = plan.profile().priceCt();
        double[] pv = plan.profile().pvKwh();
        double[] soc = plan.result2().socKwh();

        // Preisbalken: Höhe = Preis, günstige Stunden kräftiger
        double pMax = max(price), pMin = min(price);
        for (int i = 0; i < 24; i++) {
            double rel = pMax > 0 ? price[i] / pMax : 0;
            double cheap = pMax > pMin ? 1 - (price[i] - pMin) / (pMax - pMin) : 0.5;
            double barH = plotH * 0.55 * rel;
            g.setFill(PRICE.deriveColor(0, 1, 1, 0.10 + 0.22 * cheap));
            g.fillRoundRect(x(i, colW) + 2, plotBottom - barH, colW - 4, barH, 4, 4);
        }

        // Gemeinsame kWh-Skala für Sonne und Speicher
        double kMax = Math.max(Math.max(max(pv), max(soc)), 1);

        // Sonne als weiche Fläche
        g.beginPath();
        g.moveTo(x(0, colW), plotBottom);
        for (int i = 0; i < 24; i++) {
            g.lineTo(x(i, colW) + colW / 2, plotBottom - plotH * pv[i] / kMax);
        }
        g.lineTo(x(24, colW), plotBottom);
        g.closePath();
        g.setFill(SUN.deriveColor(0, 1, 1, 0.18));
        g.fill();
        g.setStroke(SUN);
        g.setLineWidth(2);
        g.setLineJoin(StrokeLineJoin.ROUND);
        g.beginPath();
        for (int i = 0; i < 24; i++) {
            double px = x(i, colW) + colW / 2, py = plotBottom - plotH * pv[i] / kMax;
            if (i == 0) g.moveTo(px, py); else g.lineTo(px, py);
        }
        g.stroke();

        // Speicherstand als Linie
        g.setStroke(TIDE);
        g.setLineWidth(2.5);
        g.setLineCap(StrokeLineCap.ROUND);
        g.beginPath();
        for (int i = 0; i < 24; i++) {
            double px = x(i, colW) + colW / 2, py = plotBottom - plotH * soc[i] / kMax;
            if (i == 0) g.moveTo(px, py); else g.lineTo(px, py);
        }
        g.stroke();

        // Skalenbeschriftung oben links
        g.setFill(MUTED);
        g.setFont(Font.font(FONT, 11));
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.BOTTOM);
        g.fillText(String.format(java.util.Locale.GERMAN, "Skala: %.1f kWh, %.0f ct/kWh", kMax, pMax), PAD_L, PAD_T - 4);

        // Feste Startzeit als gestrichelter Rahmen
        int hours = (int) Math.ceil(plan.device().durationH());
        if (plan.fixedStart() != null) {
            g.setStroke(MUTED);
            g.setLineWidth(1.5);
            g.setLineDashes(5, 4);
            g.strokeRoundRect(x(plan.fixedStart(), colW) + 1.5, blockTop + 1.5,
                    colW * hours - 3, BLOCK_H - 3, 10, 10);
            g.setLineDashes((double[]) null);
        }

        // Empfohlener Plan als Block
        double bx = x(plan.start2(), colW) + 1, bw = colW * hours - 2;
        g.setFill(INK);
        g.fillRoundRect(bx, blockTop, bw, BLOCK_H, 10, 10);
        g.setFill(ON_INK);
        g.setFont(Font.font(FONT, FontWeight.BOLD, 12));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        String label = String.format("%02d–%02d", plan.start2(), plan.finishHour());
        if (bw > 64) {
            g.fillText(label, bx + bw / 2, blockTop + BLOCK_H / 2);
        }
    }

    private void drawHourGrid(GraphicsContext g, double colW, double plotBottom, double h) {
        g.setStroke(LINE);
        g.setLineWidth(1);
        g.strokeLine(PAD_L, plotBottom + 0.5, PAD_L + colW * 24, plotBottom + 0.5);
        g.setFill(MUTED);
        g.setFont(Font.font(FONT, 11));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.BOTTOM);
        for (int i = 0; i <= 24; i += 3) {
            g.fillText(String.valueOf(i), x(i, colW), h - 6);
        }
    }

    private static double x(int hour, double colW) {
        return PAD_L + hour * colW;
    }

    private static double max(double[] a) {
        double m = 0;
        for (double v : a) m = Math.max(m, v);
        return m;
    }

    private static double min(double[] a) {
        double m = Double.MAX_VALUE;
        for (double v : a) m = Math.min(m, v);
        return m;
    }
}
