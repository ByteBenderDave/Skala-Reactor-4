import javax.swing.*;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.image.BufferedImage;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleSupplier;

/**
 * Fictional SKALA-inspired reactor operations game.
 * The simulation is intentionally simplified for safe educational gameplay.
 */
public class SkalaChernobylGame {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            GameFrame frame = new GameFrame();
            frame.setVisible(true);
        });
    }
}

class GameFrame extends JFrame {
    private final ReactorSimulation sim = new ReactorSimulation();

    private final GaugePanel powerGauge = new GaugePanel("Power MW", 0, 4200, () -> sim.getPowerMW());
    private final GaugePanel fluxGauge = new GaugePanel("Flux", 0, 5.2, () -> sim.getNeutronFlux());
    private final GaugePanel tempGauge = new GaugePanel("Temp C", 0, 980, () -> sim.getWaterTemperature());
    private final GaugePanel pressureGauge = new GaugePanel("Pressure MPa", 0, 15, () -> sim.getPressure());
    private final GaugePanel radGauge = new GaugePanel("Radiation", 0, 13000, () -> sim.getRadiation());
    private final GaugePanel waterGauge = new GaugePanel("Water %", 0, 100, () -> sim.getWaterLevel());
    private final GaugePanel flowGauge = new GaugePanel("Flow", 0, 1.2, () -> sim.getCirculatingFlow());
    private final GaugePanel xenonGauge = new GaugePanel("Xenon", 0, 0.62, () -> sim.getXenonPoison());
    private final GaugePanel voidGauge = new GaugePanel("Void Coeff", 0.4, 2.0, () -> sim.getVoidCoefficient());
    private final GaugePanel outputGauge = new GaugePanel("Gen Output", 0, 1600, () -> sim.getGeneratorOutputMW());

    private final ReactorArrayPanel arrayPanel = new ReactorArrayPanel(sim);
    private final RodDepthPanel rodDepthPanel = new RodDepthPanel(sim);
    private final PlantPixelPanel plantPixelPanel = new PlantPixelPanel(sim);
    private final ExplosionOverlay explosionOverlay = new ExplosionOverlay();
    private final JTextArea printerLog = new JTextArea();

    private final RuggedKnob rodKnob = new RuggedKnob("Rods", 0, 100, 70);
    private final RuggedKnob coolantKnob = new RuggedKnob("Coolant", 0, 100, 55);
    private final RuggedKnob feedKnob = new RuggedKnob("Feedwater", 0, 100, 50);
    private final RuggedKnob turbineKnob = new RuggedKnob("Turbine", 0, 100, 65);
    private final RuggedKnob timeScaleKnob = new RuggedKnob("Time %", 25, 300, 100);

    private final JButton az5Button = new JButton("AZ-5 SCRAM");
    private final JButton emergencyCoolButton = new JButton("ECCS Injection");
    private final JButton holdSteadyButton = new JButton("Stability Hold");
    private final JButton shutdownButton = new JButton("Safe Shutdown");
    private final JButton helpButton = new JButton("Help");

    private final Timer timer;
    private boolean endingLocked;
    private boolean endDialogShown;
    private long lastFrameNanos;

    GameFrame() {
        setTitle("SKALA-4 Control Interface Simulator");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1600, 900));
        setPreferredSize(new Dimension(1920, 1080));

        JPanel root = new WeatheredPanel();
        root.setLayout(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        root.add(buildTopPanel(), BorderLayout.NORTH);
        root.add(buildCenterPanel(), BorderLayout.CENTER);
        root.add(buildPrinterPanel(), BorderLayout.SOUTH);
        setContentPane(root);

        setGlassPane(explosionOverlay);

        hookActions();
        setupPrinter();

        pack();
        setLocationRelativeTo(null);

        timer = new Timer(66, this::onTick); // ~15 FPS render/update
        lastFrameNanos = System.nanoTime();
        timer.start();

        printLine("SKALA-4 SIM INIT - Reactor Unit 4 startup sequence loaded.");
        printLine("Operator objective: Keep the core stable for planned rundown, then shutdown safely.");
        printLine("ECCS note: limited emergency injections; abuse may destabilize pressure.");
    }

    private void setupPrinter() {
        printerLog.setEditable(false);
        printerLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        printerLog.setBackground(new Color(22, 19, 16));
        printerLog.setForeground(new Color(155, 255, 150));
        printerLog.setLineWrap(true);
        printerLog.setWrapStyleWord(true);
    }

    private JPanel buildTopPanel() {
        JPanel panel = new JPanel(new GridLayout(2, 5, 10, 10));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 10, 4));
        panel.add(powerGauge);
        panel.add(fluxGauge);
        panel.add(tempGauge);
        panel.add(pressureGauge);
        panel.add(radGauge);
        panel.add(waterGauge);
        panel.add(flowGauge);
        panel.add(xenonGauge);
        panel.add(voidGauge);
        panel.add(outputGauge);
        return panel;
    }

    private JPanel buildCenterPanel() {
        JPanel center = new JPanel(new BorderLayout(8, 8));
        center.setOpaque(false);

        arrayPanel.setBorder(border("Reactor Core Channel Array"));
        rodDepthPanel.setBorder(border("Rod Insertion Visualizer"));
        rodDepthPanel.setPreferredSize(new Dimension(250, 400));

        JPanel middle = new JPanel(new GridLayout(1, 2, 8, 8));
        middle.setOpaque(false);
        middle.add(arrayPanel);
        middle.add(plantPixelPanel);
        plantPixelPanel.setBorder(border("Pixel Plant Status View"));

        center.add(middle, BorderLayout.CENTER);
        center.add(rodDepthPanel, BorderLayout.WEST);
        center.add(buildControlsPanel(), BorderLayout.EAST);
        return center;
    }

    private JPanel buildControlsPanel() {
        JPanel controls = new JPanel();
        controls.setLayout(new BorderLayout(8, 8));
        controls.setBackground(new Color(44, 38, 32));
        controls.setPreferredSize(new Dimension(510, 400));
        controls.setBorder(border("Main Controls"));

        JPanel knobGrid = new JPanel(new GridLayout(2, 3, 8, 8));
        knobGrid.setOpaque(false);
        knobGrid.add(rodKnob);
        knobGrid.add(coolantKnob);
        knobGrid.add(feedKnob);
        knobGrid.add(turbineKnob);
        knobGrid.add(timeScaleKnob);
        knobGrid.add(new JPanel());

        az5Button.setBackground(new Color(160, 30, 25));
        az5Button.setForeground(Color.WHITE);
        az5Button.setFont(az5Button.getFont().deriveFont(Font.BOLD, 15f));
        shutdownButton.setEnabled(false);

        JPanel buttonRow1 = new JPanel(new GridLayout(1, 2, 6, 6));
        buttonRow1.setBackground(new Color(44, 38, 32));
        buttonRow1.add(az5Button);
        buttonRow1.add(emergencyCoolButton);

        JPanel buttonRow2 = new JPanel(new GridLayout(1, 3, 6, 6));
        buttonRow2.setBackground(new Color(44, 38, 32));
        buttonRow2.add(holdSteadyButton);
        buttonRow2.add(shutdownButton);
        buttonRow2.add(helpButton);

        JPanel bottom = new JPanel(new GridLayout(2, 1, 4, 4));
        bottom.setOpaque(false);
        bottom.add(buttonRow1);
        bottom.add(buttonRow2);

        controls.add(knobGrid, BorderLayout.CENTER);
        controls.add(bottom, BorderLayout.SOUTH);
        return controls;
    }

    private JPanel buildPrinterPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(border("Needle Printer Event Log"));
        panel.setBackground(new Color(30, 25, 20));
        JScrollPane scrollPane = new JScrollPane(printerLog);
        scrollPane.setPreferredSize(new Dimension(400, 250));
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private void hookActions() {
        az5Button.addActionListener(e -> {
            sim.triggerAz5();
            printLine("AZ-5 engaged: all rods descending at emergency speed.");
        });

        emergencyCoolButton.addActionListener(e -> {
            String result = sim.tryEmergencyCooling();
            printLine(result);
        });

        holdSteadyButton.addActionListener(e -> {
            rodKnob.setValue(65);
            coolantKnob.setValue(62);
            feedKnob.setValue(55);
            turbineKnob.setValue(60);
            printLine("Stability profile loaded (recommended baseline). ");
        });

        shutdownButton.addActionListener(e -> {
            sim.beginSafeShutdown();
            printLine("Controlled shutdown sequence initiated.");
        });

        helpButton.addActionListener(e -> JOptionPane.showMessageDialog(this, helpText(), "Operator Help", JOptionPane.INFORMATION_MESSAGE));
    }

    private String helpText() {
        return "SKALA-4 OPERATOR GUIDE\n"
                + "=====================\n\n"
                + "CORE DIALS\n"
                + "- Rod Insertion: Primary reactivity control. Lower insertion increases power and instability risk.\n"
                + "- Coolant Pump: Increases circulation flow through channels. Low flow raises void-coefficient risk.\n"
                + "- Feedwater Valve: Restores water inventory and influences pressure/steam conditions.\n"
                + "- Turbine Load: Changes turbine RPM and generator output; low extraction raises steam/void risk.\n"
                + "- Time Scale: 100% is real-time. Lower to learn, higher for challenge.\n\n"
                + "ACTIONS\n"
                + "- ECCS Injection: Emergency cooling pulse with limited charges and cooldown.\n"
                + "- AZ-5 SCRAM: Rapid rod insertion; modeled with a brief graphite-tip transient spike.\n"
                + "- Stability Hold: Loads a conservative baseline profile.\n"
                + "- Safe Shutdown: Starts controlled descent once stable conditions are achieved.\n\n"
                + "MODELED INCIDENT FACTORS\n"
                + "1) Positive void coefficient\n"
                + "2) Xenon poisoning and burnoff swings\n"
                + "3) Low rod margin (ORM-like) risk\n"
                + "4) Turbine rundown instability\n"
                + "5) Interlock bypass fragility in late phase\n"
                + "6) AZ-5 transient behavior\n\n"
                + "WINNING STRATEGY\n"
                + "- Maintain flow, avoid deep rod withdrawal, keep pressure and temperature bounded.\n"
                + "- Watch FLOW, XN, Void Coeff, and generator output/RPM in telemetry.\n"
                + "- Enter shutdown window with stable parameters and execute Safe Shutdown.";
    }

    private void onTick(ActionEvent ignored) {
        if (!endingLocked) {
            long now = System.nanoTime();
            double frameSeconds = Math.min(0.2, (now - lastFrameNanos) / 1_000_000_000.0);
            lastFrameNanos = now;

            sim.setOperatorInputs(rodKnob.getValue(), coolantKnob.getValue(), feedKnob.getValue(), turbineKnob.getValue());
            sim.tick(frameSeconds * (timeScaleKnob.getValue() / 100.0));

            emergencyCoolButton.setText("ECCS " + sim.getEccsCharges() + "x");

            if (sim.shouldPrintPhaseUpdate()) {
                printLine(sim.phaseMessage());
            }
            if (sim.shouldPrintTelemetrySnapshot()) {
                printLine(sim.telemetryLine());
            }
            if (sim.shouldPrintEccsStatus()) {
                printLine(sim.eccsStatusLine());
            }

            if (!sim.isEnded()) {
                if (sim.getElapsedSeconds() > 600 && sim.isStableWindow()) {
                    shutdownButton.setEnabled(true);
                }
            } else {
                endingLocked = true;
                az5Button.setEnabled(false);
                emergencyCoolButton.setEnabled(false);
                holdSteadyButton.setEnabled(false);
                shutdownButton.setEnabled(false);

                if (sim.isExplosionEnding()) {
                    arrayPanel.startExplosionFx();
                    explosionOverlay.start();
                    printLine("ALARM: Reactor vessel integrity lost. Steam explosion and graphite fire indications.");
                    printLine("SKALA LOG: Catastrophic event in progress... awaiting final plant status.");
                } else {
                    timer.stop();
                    printLine(sim.getEndingNarration());
                    endDialogShown = true;
                    JOptionPane.showMessageDialog(this, sim.getEndingNarration(), "Run Complete", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        } else if (sim.isExplosionEnding() && !endDialogShown) {
            explosionOverlay.step();
            if (explosionOverlay.isFinished()) {
                timer.stop();
                printLine("SKALA FINAL: Reactor was destroyed. Game has ended.");
                printLine(sim.getEndingNarration());
                endDialogShown = true;
                JOptionPane.showMessageDialog(this,
                        "Reactor destroyed after explosion sequence. Game ended.",
                        "Run Complete",
                        JOptionPane.INFORMATION_MESSAGE);
            }
        }

        arrayPanel.repaint();
        rodDepthPanel.repaint();
        plantPixelPanel.repaint();
        repaint();
    }


    private void printLine(String msg) {
        String ts = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        printerLog.append("[" + ts + "] " + msg + "\n");
        printerLog.setCaretPosition(printerLog.getDocument().getLength());
    }

    private static JLabel metricLabel() {
        JLabel label = new JLabel("--", SwingConstants.CENTER);
        label.setOpaque(true);
        label.setBackground(new Color(40, 48, 36));
        label.setForeground(new Color(172, 255, 170));
        label.setFont(label.getFont().deriveFont(Font.BOLD, 21f));
        label.setBorder(BorderFactory.createLineBorder(new Color(95, 108, 74), 2));
        return label;
    }

    private static JPanel wrapMetric(String title, JLabel value) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(new Color(34, 32, 30));
        JLabel label = new JLabel(title, SwingConstants.CENTER);
        label.setForeground(new Color(219, 210, 195));
        panel.add(label, BorderLayout.NORTH);
        panel.add(value, BorderLayout.CENTER);
        panel.setBorder(BorderFactory.createLineBorder(new Color(86, 74, 62), 2));
        return panel;
    }

    private static TitledBorder border(String title) {
        TitledBorder b = BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(105, 90, 70), 2), title);
        b.setTitleColor(new Color(220, 208, 187));
        return b;
    }
}

class ReactorSimulation {
    private static final int TARGET_RUNTIME_SECONDS = 15 * 60;
    // RBMK-1000 inspired reference points (simplified gameplay model):
    private static final double NOMINAL_THERMAL_MW = 3200.0;
    private static final double NOMINAL_ELECTRIC_MW = 1000.0;

    private double powerMW = 900;
    private double neutronFlux = 1.0;
    private double waterTemperature = 265;
    private double pressure = 6.8;
    private double radiation = 40;
    private double waterLevel = 58;
    private double xenonPoison = 0.25;

    private int rods = 70;
    private int coolant = 55;
    private int feed = 50;
    private int turbine = 65;

    private boolean az5;
    private boolean shutdownSequence;
    private double emergencyCoolingIntensity;

    private double elapsedSeconds;
    private int printPhase;
    private int lastTelemetrySecond = -1;
    private boolean ending;
    private boolean explosionEnding;
    private String endingNarration = "";

    private int eccsCharges = 3;
    private double eccsCooldown;
    private int lastEccsPrintBucket = -1;

    // Incident-inspired dynamic factors
    private double circulatingFlow = 0.66;
    private boolean rundownMode;
    private boolean interlocksBypassed;
    private double az5GraphiteSpike = 0.0;
    private double voidCoefficient = 0.75;
    private int rodMarginCount = 70;
    private double turbineRpm = 1450;
    private double generatorOutputMW = 420;

    private final Random random = new Random();

    void setOperatorInputs(int rods, int coolant, int feed, int turbine) {
        if (!az5) this.rods = rods;
        this.coolant = coolant;
        this.feed = feed;
        this.turbine = turbine;
    }

    void triggerAz5() {
        az5 = true;
        az5GraphiteSpike = Math.max(az5GraphiteSpike, 0.22);
    }

    String tryEmergencyCooling() {
        if (eccsCharges <= 0) return "ECCS unavailable: all emergency injection charges exhausted.";
        if (eccsCooldown > 0) return String.format("ECCS cooldown active: %.0f sec remaining.", Math.ceil(eccsCooldown));

        eccsCharges--;
        eccsCooldown = 95;
        emergencyCoolingIntensity += 1.0;
        waterLevel = clamp(waterLevel + 6.0, 4.0, 100.0);

        return eccsCharges == 0 ? "ECCS pulse injected. Final charge used." : "ECCS pulse injected.";
    }

    void beginSafeShutdown() { shutdownSequence = true; }

    void tick(double deltaSeconds) {
        if (ending) return;

        deltaSeconds = clamp(deltaSeconds, 0.25, 4.0);
        elapsedSeconds += deltaSeconds;
        eccsCooldown = Math.max(0, eccsCooldown - deltaSeconds);
        emergencyCoolingIntensity = Math.max(0, emergencyCoolingIntensity - (0.55 * deltaSeconds));
        az5GraphiteSpike = Math.max(0, az5GraphiteSpike - 0.09 * deltaSeconds);

        if (elapsedSeconds > 300) rundownMode = true;
        if (elapsedSeconds > 430) interlocksBypassed = true;
        if (az5) rods = Math.min(100, rods + (int) (6 * deltaSeconds));

        rodMarginCount = rods;
        double rodReactivity = (100 - rods) / 100.0;
        double lowRodPenalty = rods < 22 ? (22 - rods) / 22.0 : 0.0;

        circulatingFlow += ((coolant / 100.0) - circulatingFlow) * 0.08 * deltaSeconds;
        circulatingFlow = clamp(circulatingFlow, 0.22, 1.2);

        double turbineSet = turbine / 100.0;
        double steamEnergy = (powerMW / NOMINAL_THERMAL_MW)
                * (pressure / 7.0)
                * clamp(waterLevel / 60.0, 0.45, 1.45);
        double targetRpm = 520 + steamEnergy * (1800 + 900 * turbineSet);
        if (rundownMode) {
            targetRpm += (1.0 - turbineSet) * 220;
        }
        turbineRpm += (targetRpm - turbineRpm) * 0.18 * deltaSeconds;
        turbineRpm = clamp(turbineRpm, 300, 3600);
        generatorOutputMW = (turbineRpm / 3000.0) * NOMINAL_ELECTRIC_MW * (0.72 + 0.55 * turbineSet);
        generatorOutputMW = clamp(generatorOutputMW, 0, 1600);

        voidCoefficient = 0.70 + Math.max(0, (0.55 - circulatingFlow)) * 1.3 + (rundownMode ? 0.12 : 0.0) + (interlocksBypassed ? 0.12 : 0.0);

        double voiding = Math.max(0, (waterTemperature - 270) / 220.0) * (1.0 - (circulatingFlow * 0.7));
        double xenonSwing = (0.20 - xenonPoison);
        double rundownInstability = rundownMode ? (1.0 - turbine / 110.0) * 0.012 : 0.0;

        neutronFlux += (
                0.019 * rodReactivity
                        + 0.036 * voiding * voidCoefficient
                        + 0.018 * xenonSwing
                        - 0.014 * circulatingFlow
                        - 0.010 * (feed / 100.0)
                        + az5GraphiteSpike
                        + lowRodPenalty * 0.028
                        + rundownInstability
                        + (random.nextDouble() - 0.5) * 0.012
        ) * deltaSeconds;
        neutronFlux = clamp(neutronFlux, 0.10, 5.2);

        double unstableBonus = Math.max(0, neutronFlux - 2.0) * 260;
        powerMW = 260 + neutronFlux * 700 + unstableBonus - rods * 2.9;
        powerMW = clamp(powerMW, 60, 4500);

        waterTemperature += (
                0.028 * (powerMW / 100.0)
                        - 0.017 * circulatingFlow
                        - 0.012 * (feed / 100.0)
                        - emergencyCoolingIntensity * 0.70
                        - (shutdownSequence ? 0.35 : 0)
        ) * deltaSeconds;
        waterTemperature = clamp(waterTemperature, 110, 980);

        pressure += (
                (waterTemperature - 255) * 0.0018
                        - (feed / 100.0) * 0.018
                        - circulatingFlow * 0.018
                        + emergencyCoolingIntensity * 0.045
                        - turbineSet * 0.020
                        + (1.0 - turbineSet) * 0.010
                        + (rundownMode ? 0.01 : 0)
        ) * deltaSeconds;
        pressure = clamp(pressure, 1.8, 15.0);

        waterLevel += (
                (feed - 50) * 0.022
                        - (powerMW / 1900.0)
                        - (coolant / 190.0)
                        + emergencyCoolingIntensity * 0.9
        ) * deltaSeconds;
        waterLevel = clamp(waterLevel, 3.5, 100.0);

        radiation += (
                Math.max(0, (powerMW - 1450) / 170.0)
                        + Math.max(0, (pressure - 8.2) * 2.7)
                        + Math.max(0, (waterTemperature - 335) / 13.0)
                        - 0.45 * circulatingFlow
                        - 0.45 * (rods / 100.0)
                        - (shutdownSequence ? 0.7 : 0)
        ) * deltaSeconds;
        radiation = clamp(radiation, 10, 13000);

        xenonPoison += (0.0017 * (powerMW / 1000.0) - 0.0012 * neutronFlux) * deltaSeconds;
        xenonPoison = clamp(xenonPoison, 0.02, 0.62);

        if (shutdownSequence) {
            rods = Math.min(100, rods + (int) (2 * deltaSeconds));
            turbine = Math.max(5, turbine - (int) (1 * deltaSeconds));
            if (powerMW < 220 && waterTemperature < 230 && pressure < 6.0 && elapsedSeconds > 720) {
                ending = true;
                endingNarration = "GOOD ENDING: Reactor brought to a controlled shutdown after the rundown test window.";
            }
        }

        if (powerMW > 3800 || waterTemperature > 870 || pressure > 13.2 || radiation > 10000 || waterLevel < 8
                || (turbineRpm > 3400 && generatorOutputMW > 1300)) {
            ending = true;
            explosionEnding = true;
            endingNarration = "REACTOR FAILURE: Rapid power excursion and steam explosion destroyed the reactor core.";
        }

        if (elapsedSeconds >= TARGET_RUNTIME_SECONDS && !ending) {
            if (isStableWindow()) {
                ending = true;
                endingNarration = "GOOD ENDING: Shift complete. The reactor remained stable and was shut down safely.";
            } else {
                ending = true;
                explosionEnding = true;
                endingNarration = "FAILURE ENDING: Instability persisted through the shift and caused a terminal accident.";
            }
        }
    }

    boolean shouldPrintPhaseUpdate() {
        int marker = (int) elapsedSeconds / 120;
        if (marker > printPhase) {
            printPhase = marker;
            return true;
        }
        return false;
    }

    boolean shouldPrintTelemetrySnapshot() {
        int sec = (int) elapsedSeconds;
        if (sec == 0 || sec == lastTelemetrySecond) return false;
        if (sec % 20 == 0) {
            lastTelemetrySecond = sec;
            return true;
        }
        return false;
    }

    boolean shouldPrintEccsStatus() {
        int bucket = (int) (elapsedSeconds / 30);
        if (bucket != lastEccsPrintBucket) {
            lastEccsPrintBucket = bucket;
            return true;
        }
        return false;
    }

    String eccsStatusLine() {
        return String.format("ECCS STATUS | charges=%d cooldown=%3.0fs", eccsCharges, eccsCooldown);
    }

    String telemetryLine() {
        return String.format(
                "SKALA PK-2M | PWR=%4.0fMW OUT=%4.0fMW RPM=%4.0f FLUX=%.2f T=%5.1fC P=%.2f WL=%4.1f%% RAD=%6.1f ROD=%2d%% FLOW=%.2f XN=%.3f VC=%.2f",
                powerMW, generatorOutputMW, turbineRpm, neutronFlux, waterTemperature, pressure, waterLevel, radiation, rods, circulatingFlow, xenonPoison, voidCoefficient
        );
    }

    String phaseMessage() {
        if (elapsedSeconds < 240) return "Phase 1: Power reduction in progress. Xenon poisoning and low-power instability emerging.";
        if (elapsedSeconds < 540) return "Phase 2: Turbine rundown prep. Void coefficient and low ORM risk rising.";
        if (elapsedSeconds < 780) return "Phase 3: Interlock bypass + low flow makes reactor highly unstable.";
        return "Phase 4: Final window. Initiate controlled shutdown before runaway excursion.";
    }

    String elapsedText() {
        int m = ((int) elapsedSeconds) / 60;
        int s = ((int) elapsedSeconds) % 60;
        return String.format("%02d:%02d / 15:00", m, s);
    }

    boolean isStableWindow() {
        return powerMW < 1100 && waterTemperature < 315 && pressure < 8.0 && waterLevel > 30 && radiation < 250 && rods > 45;
    }

    String getStatusText() {
        if (ending) return "ENDED";
        if (az5) return "AZ-5 ACTIVE";
        if (shutdownSequence) return "SHUTDOWN";
        if (powerMW > 2100 || pressure > 9.5 || waterTemperature > 430 || turbineRpm > 3200) return "DANGER";
        if (isStableWindow()) return "STABLE";
        if (interlocksBypassed) return "UNSTABLE";
        return "TRANSIENT";
    }

    double getPowerMW() { return powerMW; }
    double getNeutronFlux() { return neutronFlux; }
    double getWaterTemperature() { return waterTemperature; }
    double getPressure() { return pressure; }
    double getRadiation() { return radiation; }
    double getWaterLevel() { return waterLevel; }
    int getElapsedSeconds() { return (int) elapsedSeconds; }
    boolean isEnded() { return ending; }
    boolean isExplosionEnding() { return explosionEnding; }
    String getEndingNarration() { return endingNarration; }
    int getEccsCharges() { return eccsCharges; }
    double getCirculatingFlow() { return circulatingFlow; }
    double getXenonPoison() { return xenonPoison; }
    double getVoidCoefficient() { return voidCoefficient; }
    int getRodMarginCount() { return rodMarginCount; }
    double getGeneratorOutputMW() { return generatorOutputMW; }
    double getTurbineRpm() { return turbineRpm; }

    double runawayFactor() {
        double base = Math.max(0, neutronFlux - 1.3) + Math.max(0, powerMW - 1400) / 1400.0;
        return clamp(base, 0, 4.5);
    }

    double reactivityIndex() {
        double idx = neutronFlux * (1.0 + (voidCoefficient - 0.7) * 0.7) * (1.05 - xenonPoison);
        return clamp(idx, 0.05, 6.0);
    }

    int[][] reactorHeatMap() {
        int[][] map = new int[12][12];
        double instability = (powerMW / 3000.0) + Math.max(0, waterTemperature - 300) / 300.0;
        for (int r = 0; r < map.length; r++) {
            for (int c = 0; c < map[r].length; c++) {
                double radial = 1.0 - (Math.abs(r - 5.5) + Math.abs(c - 5.5)) / 13.0;
                double rodEffect = (100 - rods) / 100.0;
                double noise = (random.nextDouble() - 0.5) * 0.16;
                double v = 0.33 + instability * 0.55 + radial * 0.35 + rodEffect * 0.3 + noise;
                map[r][c] = (int) clamp(v * 100, 0, 100);
            }
        }
        return map;
    }

    int getRods() { return rods; }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

class ReactorArrayPanel extends JPanel {
    private enum ParticleType { ALPHA, BETA, GAMMA, XENON, STEAM }

    private static class CoreParticle {
        double x;
        double y;
        double vx;
        double vy;
        int life;
        Color color;
        int size;
        ParticleType type;
    }

    private final ReactorSimulation sim;
    private final List<CoreParticle> particles = new ArrayList<>();
    private final Random random = new Random();
    private int explosionTick;

    ReactorArrayPanel(ReactorSimulation sim) {
        this.sim = sim;
        setBackground(new Color(20, 17, 15));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();

        int[][] heat = sim.reactorHeatMap();
        int rows = heat.length;
        int cols = heat[0].length;

        int margin = 18;
        int w = getWidth() - margin * 2;
        int h = getHeight() - margin * 2;
        int cellW = Math.max(5, w / cols);
        int cellH = Math.max(5, h / rows);

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int x = margin + c * cellW;
                int y = margin + r * cellH;
                float intensity = heat[r][c] / 100f;
                Color base = new Color(Math.min(1f, 0.25f + intensity), 0.20f + intensity * 0.2f, 0.25f);
                g2.setColor(base);
                g2.fillRoundRect(x, y, cellW - 2, cellH - 2, 6, 6);

                int rodHeight = (int) ((sim.getRods() / 100.0) * (cellH - 6));
                g2.setColor(new Color(215, 215, 215, 180));
                g2.fillRect(x + cellW / 2 - 1, y + 3, 3, Math.max(2, rodHeight));
            }
        }

        paintReactivityGlow(g2, margin, w, h);
        paintRunawayFlash(g2, margin, w, h);
        emitFuelParticles(heat, margin, w, h, cellW, cellH);
        paintParticles(g2);

        g2.setColor(new Color(220, 210, 190));
        g2.drawString("Core Channel Intensity + Rod Overlay", margin, 14);

        if (explosionTick > 0) {
            paintExplosion(g2);
            explosionTick++;
            if (explosionTick > 190) explosionTick = 0;
            repaint();
        }

        g2.dispose();
    }

    private void paintReactivityGlow(Graphics2D g2, int margin, int w, int h) {
        double react = sim.reactivityIndex();
        float alpha = (float) Math.min(0.42, 0.04 + react * 0.055);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g2.setColor(new Color(60, 140, 255));
        g2.fillOval(margin + w / 5, margin + h / 4, (int) (w * 0.6), (int) (h * 0.55));
        g2.setComposite(AlphaComposite.SrcOver);
    }


    private void paintRunawayFlash(Graphics2D g2, int margin, int w, int h) {
        double runaway = sim.runawayFactor();
        if (runaway < 1.8) return;
        float a = (float) Math.min(0.42, (runaway - 1.8) * 0.16);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        g2.setColor(new Color(180, 220, 255));
        g2.fillRect(margin, margin, w, h);
        g2.setComposite(AlphaComposite.SrcOver);
    }

    private void emitFuelParticles(int[][] heat, int margin, int w, int h, int cellW, int cellH) {
        double runaway = sim.runawayFactor();
        double react = sim.reactivityIndex();
        double xenon = sim.getXenonPoison();
        double voidCoeff = sim.getVoidCoefficient();

        for (int r = 0; r < heat.length; r++) {
            for (int c = 0; c < heat[r].length; c++) {
                double local = heat[r][c] / 100.0;
                double baseP = 0.05 + local * 0.11 + runaway * 0.045 + react * 0.02;
                if (random.nextDouble() < baseP) {
                    CoreParticle p = new CoreParticle();
                    p.x = margin + c * cellW + random.nextDouble() * (cellW - 2);
                    p.y = margin + r * cellH + random.nextDouble() * (cellH - 2);

                    double choice = random.nextDouble();
                    // alpha: short range, heavy, mostly from hottest regions
                    if (choice < 0.28 + local * 0.2) {
                        p.type = ParticleType.ALPHA;
                        p.color = new Color(255, 188, 120, 180);
                        p.vx = (random.nextDouble() - 0.5) * 1.2;
                        p.vy = 0.8 + random.nextDouble() * 1.4;
                        p.life = 12 + random.nextInt(16);
                        p.size = 3 + random.nextInt(2);
                    } else if (choice < 0.68 + Math.max(0, voidCoeff - 1.0) * 0.1) {
                        // beta: medium range, responsive to reactivity/voiding
                        p.type = ParticleType.BETA;
                        p.color = new Color(120, 220, 255, 160);
                        p.vx = (random.nextDouble() - 0.5) * (2.6 + runaway * 1.6);
                        p.vy = 1.6 + random.nextDouble() * 2.8 + runaway * 0.9;
                        p.life = 20 + random.nextInt(24);
                        p.size = 2 + random.nextInt(2);
                    } else if (choice < 0.9) {
                        // gamma: long range streak-like, stronger in runaway
                        p.type = ParticleType.GAMMA;
                        p.color = new Color(90, 150, 255, 145);
                        p.vx = (random.nextDouble() - 0.5) * (4.8 + runaway * 3.6);
                        p.vy = 2.2 + random.nextDouble() * 4.0 + runaway * 1.9;
                        p.life = 12 + random.nextInt(12);
                        p.size = 2;
                    } else if (choice < 0.97) {
                        // xenon visual tracer: sluggish, purple-gray, stronger when xenon high
                        if (random.nextDouble() > xenon) continue;
                        p.type = ParticleType.XENON;
                        p.color = new Color(170, 140, 195, 130);
                        p.vx = (random.nextDouble() - 0.5) * 0.35;
                        p.vy = 0.15 + random.nextDouble() * 0.35;
                        p.life = 28 + random.nextInt(34);
                        p.size = 3;
                    } else {
                        p.type = ParticleType.STEAM;
                        p.color = new Color(210, 210, 210, 120);
                        p.vx = (random.nextDouble() - 0.5) * 0.9;
                        p.vy = 0.9 + random.nextDouble() * 1.3;
                        p.life = 24 + random.nextInt(28);
                        p.size = 4;
                    }
                    particles.add(p);
                    // runaway multiplication at rod/channel level
                    if (runaway > 1.2 && random.nextDouble() < (0.22 + local * 0.35)) {
                        int mult = (int) Math.min(20, 2 + Math.exp(runaway * 0.72));
                        for (int m = 0; m < mult; m++) {
                            CoreParticle extra = new CoreParticle();
                            extra.x = p.x + (random.nextDouble() - 0.5) * 6;
                            extra.y = p.y + (random.nextDouble() - 0.5) * 6;
                            extra.type = ParticleType.GAMMA;
                            extra.color = new Color(120, 190, 255, 165);
                            extra.vx = (random.nextDouble() - 0.5) * (5.0 + runaway * 3.6);
                            extra.vy = 2.2 + random.nextDouble() * 4.6 + runaway * 1.8;
                            extra.life = 10 + random.nextInt(10);
                            extra.size = 2;
                            particles.add(extra);
                        }
                    }
                }
            }
        }

        // runaway multiplication (exponential growth in count)
        int runawayBurst = (int) Math.min(18000, 70 * Math.exp(runaway * 1.55));
        for (int i = 0; i < runawayBurst; i++) {
            CoreParticle p = new CoreParticle();
            p.x = margin + random.nextDouble() * w;
            p.y = margin + random.nextDouble() * h;
            p.type = ParticleType.GAMMA;
            p.color = new Color(100, 170, 255, 145);
            p.vx = (random.nextDouble() - 0.5) * (6.0 + runaway * 4.2);
            p.vy = 2.8 + random.nextDouble() * 5.0 + runaway * 2.0;
            p.life = 8 + random.nextInt(10);
            p.size = 2;
            particles.add(p);
        }

        if (particles.size() > 120000) {
            particles.subList(0, particles.size() - 120000).clear();
        }
    }

    private void paintParticles(Graphics2D g2) {
        Iterator<CoreParticle> it = particles.iterator();
        while (it.hasNext()) {
            CoreParticle p = it.next();
            p.x += p.vx;
            p.y -= p.vy;
            p.life--;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            g2.setColor(p.color);
            switch (p.type) {
                case STEAM, XENON -> g2.fillOval((int) p.x, (int) p.y, p.size + 2, p.size + 2);
                case GAMMA -> {
                    g2.drawLine((int) p.x, (int) p.y, (int) (p.x - p.vx * 7), (int) (p.y + p.vy * 7));
                    g2.drawLine((int) p.x, (int) p.y, (int) (p.x - p.vx * 4), (int) (p.y + p.vy * 4));
                    g2.drawLine((int) p.x, (int) p.y, (int) (p.x - p.vx * 2), (int) (p.y + p.vy * 2));
                }
                default -> g2.fillRect((int) p.x, (int) p.y, p.size, p.size);
            }
        }
    }

    void startExplosionFx() { explosionTick = 1; }

    private void paintExplosion(Graphics2D g2) {
        int cx = getWidth() / 2;
        int cy = getHeight() / 2;
        int maxR = Math.max(getWidth(), getHeight()) / 2;
        float phase = Math.min(1f, explosionTick / 45f);
        int r1 = (int) (maxR * phase);
        int r2 = (int) (maxR * Math.min(1.5f, phase * 1.5f));

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
        g2.setColor(new Color(255, 240, 170));
        g2.fillOval(cx - r1, cy - r1, r1 * 2, r1 * 2);
        g2.setColor(new Color(255, 110, 20));
        g2.fillOval(cx - r2, cy - r2, r2 * 2, r2 * 2);
    }
}

class RodDepthPanel extends JPanel {
    private final ReactorSimulation sim;

    RodDepthPanel(ReactorSimulation sim) {
        this.sim = sim;
        setBackground(new Color(36, 33, 30));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        int rods = sim.getRods();

        int x = getWidth() / 2 - 40;
        int y = 35;
        int w = 80;
        int h = getHeight() - 70;

        g2.setColor(new Color(55, 50, 46));
        g2.fillRect(x, y, w, h);
        g2.setColor(new Color(125, 108, 93));
        g2.drawRect(x, y, w, h);

        int insertedHeight = (int) (h * rods / 100.0);
        g2.setColor(new Color(200, 200, 194));
        g2.fillRect(x + 9, y + 3, w - 18, insertedHeight);

        g2.setColor(new Color(220, 215, 190));
        g2.drawString("0%", x + w + 12, y + 10);
        g2.drawString("100%", x + w + 12, y + h - 2);
        g2.drawString("Insertion: " + rods + "%", x - 20, y - 8);
        g2.dispose();
    }
}

class PlantPixelPanel extends JPanel {
    private final ReactorSimulation sim;

    PlantPixelPanel(ReactorSimulation sim) {
        this.sim = sim;
        setBackground(new Color(14, 14, 16));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();

        int px = Math.max(4, Math.min(getWidth() / 96, getHeight() / 54));
        int ox = (getWidth() - (96 * px)) / 2;
        int oy = (getHeight() - (54 * px)) / 2;

        // sunset sky gradient bands
        fill(g2, ox, oy, px, 0, 0, 96, 14, new Color(35, 44, 96));
        fill(g2, ox, oy, px, 0, 14, 96, 10, new Color(120, 74, 92));
        fill(g2, ox, oy, px, 0, 24, 96, 7, new Color(220, 118, 66));
        fill(g2, ox, oy, px, 0, 31, 96, 23, new Color(34, 29, 30));

        // mountains
        fill(g2, ox, oy, px, 0, 31, 20, 8, new Color(42, 38, 45));
        fill(g2, ox, oy, px, 12, 28, 22, 11, new Color(48, 43, 50));
        fill(g2, ox, oy, px, 28, 30, 18, 9, new Color(40, 36, 42));
        fill(g2, ox, oy, px, 62, 29, 34, 10, new Color(50, 45, 52));

        // plant complex
        Color plant = sim.getWaterTemperature() > 440 ? new Color(126, 42, 40) : new Color(94, 95, 102);
        if (sim.isExplosionEnding() && sim.isEnded()) plant = new Color(52, 52, 52);
        fill(g2, ox, oy, px, 22, 30, 50, 15, plant);
        fill(g2, ox, oy, px, 24, 26, 44, 4, new Color(122, 122, 124));

        // stack towers
        fill(g2, ox, oy, px, 12, 18, 7, 22, new Color(104, 103, 108));
        fill(g2, ox, oy, px, 78, 18, 7, 22, new Color(104, 103, 108));

        // windows/channels
        Color window = sim.getPowerMW() > 2000 ? new Color(255, 140, 60) : new Color(90, 170, 255);
        for (int y = 33; y < 44; y += 3) {
            for (int x = 25; x < 68; x += 4) {
                fill(g2, ox, oy, px, x, y, 2, 2, window);
            }
        }

        // steam
        if (sim.getPressure() > 8.7 && !sim.isExplosionEnding()) {
            int steam = Math.min(26, (int) ((sim.getPressure() - 8.7) * 6));
            for (int i = 0; i < steam; i++) {
                int sy = 16 - i;
                fill(g2, ox, oy, px, 13 + (i % 4), Math.max(1, sy), 2, 2, new Color(215, 215, 215, 180));
                fill(g2, ox, oy, px, 80 + (i % 4), Math.max(1, sy + 1), 2, 2, new Color(220, 220, 220, 175));
            }
        }

        // red-hot glow
        if (sim.getWaterTemperature() > 500 && !sim.isExplosionEnding()) {
            int glow = Math.min(16, (int) ((sim.getWaterTemperature() - 500) / 30));
            fill(g2, ox, oy, px, 24 - glow / 2, 45, 44 + glow, 4, new Color(220, 45, 20, 180));
        }

        // ruins
        if (sim.isExplosionEnding() && sim.isEnded()) {
            fill(g2, ox, oy, px, 20, 35, 54, 11, new Color(46, 46, 46));
            fill(g2, ox, oy, px, 30, 31, 12, 5, new Color(20, 20, 20));
            fill(g2, ox, oy, px, 47, 33, 16, 5, new Color(18, 18, 18));
            fill(g2, ox, oy, px, 40, 43, 9, 3, new Color(255, 130, 60));
            fill(g2, ox, oy, px, 55, 42, 8, 3, new Color(255, 95, 30));
        }

        g2.setColor(new Color(232, 220, 190));
        g2.drawString("Live Plant Pixel View", 12, 20);
        g2.dispose();
    }

    private void fill(Graphics2D g2, int ox, int oy, int p, int x, int y, int w, int h, Color c) {
        g2.setColor(c);
        g2.fillRect(ox + x * p, oy + y * p, w * p, h * p);
    }
}

class ExplosionOverlay extends JComponent {
    private static class Particle {
        double x, y, vx, vy;
        int life;
        final Color color;
        final int size;

        Particle(double x, double y, double vx, double vy, int life, Color color, int size) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.color = color;
            this.size = size;
        }
    }

    private final List<Particle> particles = new ArrayList<>();
    private final Random random = new Random();
    private boolean running;
    private int tick;

    ExplosionOverlay() {
        setOpaque(false);
        setVisible(false);
    }

    void start() {
        running = true;
        tick = 0;
        particles.clear();
        setVisible(true);
    }

    void step() {
        if (!running) return;
        tick++;

        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());

        int burst = tick < 90 ? 340 : 140;
        for (int i = 0; i < burst; i++) {
            double x = random.nextDouble() * w;
            double y = random.nextDouble() * h;
            double vx = (random.nextDouble() - 0.5) * 8;
            double vy = -random.nextDouble() * 7 - 0.8;
            int life = 45 + random.nextInt(85);
            Color c = switch (random.nextInt(5)) {
                case 0 -> new Color(255, 235, 140, 220);
                case 1 -> new Color(255, 180, 60, 220);
                case 2 -> new Color(255, 95, 30, 220);
                default -> new Color(70, 70, 70, 200);
            };
            int size = 4 + random.nextInt(10);
            particles.add(new Particle(x, y, vx, vy, life, c, size));
        }

        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.08;
            p.life--;
            if (p.life <= 0) it.remove();
        }

        if (tick > 240 && particles.isEmpty()) {
            running = false;
            setVisible(false);
        }

        repaint();
    }

    boolean isFinished() {
        return !running;
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (!running) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(new Color(22, 22, 22, 140));
        g2.fillRect(0, 0, getWidth(), getHeight());

        for (Particle p : particles) {
            g2.setColor(p.color);
            g2.fillRect((int) p.x, (int) p.y, p.size, p.size);
        }

        if ((tick / 3) % 2 == 0 && tick < 90) {
            g2.setColor(new Color(255, 255, 255, 70));
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
        g2.dispose();
    }
}


class GaugePanel extends JPanel {
    private final String title;
    private final double min;
    private final double max;
    private final DoubleSupplier source;
    private final Random grime = new Random(11);
    private final double criticalStart;

    GaugePanel(String title, double min, double max, DoubleSupplier source) {
        this.title = title;
        this.min = min;
        this.max = max;
        this.source = source;
        this.criticalStart = estimateCriticalStart(title, min, max);
        setOpaque(false);
        setPreferredSize(new Dimension(220, 140));
        setBorder(BorderFactory.createLineBorder(new Color(95, 78, 58), 2));
    }

    private double estimateCriticalStart(String title, double min, double max) {
        String t = title.toLowerCase();
        if (t.contains("power")) return 2100;
        if (t.contains("flux")) return 2.1;
        if (t.contains("temp")) return 430;
        if (t.contains("pressure")) return 9.5;
        if (t.contains("radiation")) return 500;
        if (t.contains("void")) return 1.05;
        if (t.contains("xenon")) return 0.48;
        if (t.contains("flow")) return 0.45;
        if (t.contains("rod margin")) return 25;
        if (t.contains("output")) return 950;
        return min + (max - min) * 0.78;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        int w = getWidth();
        int h = getHeight();

        GradientPaint gp = new GradientPaint(0, 0, new Color(64, 56, 44), 0, h, new Color(30, 28, 24));
        g2.setPaint(gp);
        g2.fillRect(0, 0, w, h);

        int cx = w / 2;
        int cy = h - 18;
        int r = Math.min(w / 2 - 10, h - 26);
        g2.setStroke(new BasicStroke(3f));
        g2.setColor(new Color(120, 108, 88));
        g2.drawArc(cx - r, cy - r, r * 2, r * 2, 180, -180);

        // Critical red band
        double critT = Math.max(0, Math.min(1, (criticalStart - min) / (max - min)));
        int critAngle = (int) Math.round(180 * critT);
        g2.setStroke(new BasicStroke(6f));
        g2.setColor(new Color(190, 45, 38, 185));
        boolean lowBad = title.toLowerCase().contains("flow") || title.toLowerCase().contains("rod margin");
        if (lowBad) {
            g2.drawArc(cx - r, cy - r, r * 2, r * 2, 180, -critAngle);
        } else {
            g2.drawArc(cx - r, cy - r, r * 2, r * 2, 180 - critAngle, -(180 - critAngle));
        }

        double v = Math.max(min, Math.min(max, source.getAsDouble()));
        double t = (v - min) / (max - min);
        double ang = Math.toRadians(180 - 180 * t);
        int nx = cx + (int) (Math.cos(ang) * (r - 8));
        int ny = cy - (int) (Math.sin(ang) * (r - 8));
        g2.setColor(new Color(230, 70, 60));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawLine(cx, cy, nx, ny);
        g2.fillOval(cx - 4, cy - 4, 8, 8);

        g2.setColor(new Color(232, 220, 195));
        g2.setFont(g2.getFont().deriveFont(Font.BOLD, 14f));
        g2.drawString(title, 8, 16);

        boolean critical = lowBad ? v <= criticalStart : v >= criticalStart;
        g2.setColor(critical ? new Color(255, 120, 110) : new Color(190, 178, 156));
        g2.setFont(g2.getFont().deriveFont(Font.BOLD, 13f));
        g2.drawString(String.format("%.2f", v), 8, h - 8);

        for (int i = 0; i < 45; i++) {
            int x = grime.nextInt(Math.max(1, w));
            int y = grime.nextInt(Math.max(1, h));
            g2.setColor(i % 2 == 0 ? new Color(20, 16, 12, 20) : new Color(120, 100, 70, 18));
            g2.fillRect(x, y, 1, 1);
        }
        g2.dispose();
    }
}

class RuggedKnob extends JComponent {
    private final String label;
    private final int min;
    private final int max;
    private int value;
    private int dragStartY;
    private int dragStartValue;

    RuggedKnob(String label, int min, int max, int value) {
        this.label = label;
        this.min = min;
        this.max = max;
        this.value = value;
        setPreferredSize(new Dimension(160, 150));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                dragStartY = e.getY();
                dragStartValue = RuggedKnob.this.value;
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                int delta = dragStartY - e.getY();
                int range = max - min;
                int next = dragStartValue + (int) ((delta / 120.0) * range);
                setValue(next);
            }
        });
    }

    int getValue() { return value; }

    void setValue(int v) {
        value = Math.max(min, Math.min(max, v));
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(new Color(50, 42, 35));
        g2.fillRect(0, 0, getWidth(), getHeight());

        int cx = getWidth() / 2;
        int cy = getHeight() / 2 - 4;
        int r = Math.min(getWidth(), getHeight()) / 3;

        GradientPaint knobGp = new GradientPaint(cx - r, cy - r, new Color(95, 88, 78), cx + r, cy + r, new Color(38, 35, 32));
        g2.setPaint(knobGp);
        g2.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        g2.setColor(new Color(140, 128, 104));
        g2.drawOval(cx - r, cy - r, 2 * r, 2 * r);

        double t = (value - min) / (double) (max - min);
        double a = Math.toRadians(180 - 180 * t);
        int x2 = cx + (int) (Math.cos(a) * (r - 6));
        int y2 = cy - (int) (Math.sin(a) * (r - 6));
        g2.setColor(new Color(255, 210, 90));
        g2.setStroke(new BasicStroke(3f));
        g2.drawLine(cx, cy, x2, y2);

        g2.setColor(new Color(225, 215, 190));
        g2.setFont(g2.getFont().deriveFont(Font.BOLD, 14f));
        g2.drawString(label, 8, getHeight() - 20);
        g2.setFont(g2.getFont().deriveFont(Font.BOLD, 13f));
        g2.drawString(String.valueOf(value), 8, getHeight() - 7);
        g2.dispose();
    }
}

class WeatheredPanel extends JPanel {
    private BufferedImage texture;
    private int texW;
    private int texH;

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (texture == null || texW != getWidth() || texH != getHeight()) {
            texW = Math.max(1, getWidth());
            texH = Math.max(1, getHeight());
            texture = buildWornMetalTexture(texW, texH);
        }
        g.drawImage(texture, 0, 0, null);
    }

    private BufferedImage buildWornMetalTexture(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double nx = x / (double) w;
                double ny = y / (double) h;

                // layered value-noise (Perlin-like fBM)
                double n1 = smoothNoise(nx * 8.0, ny * 8.0);
                double n2 = smoothNoise(nx * 18.0, ny * 18.0) * 0.55;
                double n3 = smoothNoise(nx * 42.0, ny * 42.0) * 0.25;
                double fbm = (n1 + n2 + n3) / 1.8;

                double grad = 0.55 + (1.0 - ny) * 0.25;
                double metal = clamp01(0.35 + fbm * 0.45) * grad;

                int r = (int) (38 + metal * 58);
                int g = (int) (33 + metal * 50);
                int b = (int) (29 + metal * 44);

                // rust pockets from thresholded noise
                double rustMask = smoothNoise(nx * 11.5 + 3.1, ny * 11.5 + 1.7);
                if (rustMask > 0.76) {
                    double k = (rustMask - 0.76) / 0.24;
                    r = (int) (r * (1 - k) + (110 + 90 * k) * k);
                    g = (int) (g * (1 - k) + (58 + 30 * k) * k);
                    b = (int) (b * (1 - k) + (34 + 20 * k) * k);
                }

                // scratches
                double scratch = smoothNoise(nx * 95.0, ny * 3.0);
                if (scratch > 0.83) {
                    r += 20; g += 17; b += 14;
                }

                int argb = (255 << 24) | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                img.setRGB(x, y, argb);
            }
        }
        return img;
    }

    private double smoothNoise(double x, double y) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = x0 + 1;
        int y1 = y0 + 1;
        double sx = fade(x - x0);
        double sy = fade(y - y0);

        double n00 = hash(x0, y0);
        double n10 = hash(x1, y0);
        double n01 = hash(x0, y1);
        double n11 = hash(x1, y1);

        double ix0 = lerp(n00, n10, sx);
        double ix1 = lerp(n01, n11, sx);
        return lerp(ix0, ix1, sy);
    }

    private double hash(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >> 13)) * 1274126177;
        n ^= (n >> 16);
        return (n & 0x7fffffff) / (double) 0x7fffffff;
    }

    private double fade(double t) { return t * t * (3 - 2 * t); }
    private double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private int clamp255(int v) { return Math.max(0, Math.min(255, v)); }
    private double clamp01(double v) { return Math.max(0, Math.min(1, v)); }
}
