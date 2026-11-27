package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

public class SettingsScreen extends VBox {
    private final LauncherContext ctx;
    private final Ui ui;
    private final Slider ram = new Slider(1024, 32768, 4096);
    private final Label ramValue = new Label();
    private final TextField javaPath = new TextField();
    private final TextField extraArgs = new TextField();
    private final TextField clientId = new TextField();
    private final CheckBox perf = new CheckBox("Preset JVM per FPS (G1GC, stile Lunar)");
    private final TextField width = new TextField();
    private final TextField height = new TextField();

    public SettingsScreen(LauncherContext ctx, Ui ui) {
        this.ctx = ctx;
        this.ui = ui;
        setSpacing(14);
        setPadding(new Insets(24));
        getChildren().addAll(Components.title("Impostazioni"));

        ram.setShowTickLabels(true);
        ram.setMajorTickUnit(4096);
        ram.setBlockIncrement(512);
        ram.setSnapToTicks(false);
        ram.valueProperty().addListener((o, a, b) ->
                ramValue.setText(String.format("%.1f GB", b.doubleValue() / 1024)));

        Button browseJava = Components.ghost("Sfoglia...");
        browseJava.setOnAction(e -> {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Cartella Java (contenente bin/java)");
            File f = dc.showDialog(getScene().getWindow());
            if (f != null) javaPath.setText(f.getAbsolutePath());
        });
        Button detect = Components.ghost("Trova automaticamente");
        detect.setOnAction(e -> {
            List<Path> homes = com.night.launcher.core.JavaLocator.findJavaHomes();
            if (homes.isEmpty()) {
                ui.toast("Nessun Java trovato sul sistema");
            } else {
                javaPath.setText(homes.get(0).toAbsolutePath().toString());
                ui.toast("Trovati " + homes.size() + " Java");
            }
        });

        Button save = Components.primary("Salva impostazioni");
        save.setOnAction(e -> save());

        load();

        var card = new VBox(12);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(18));
        card.setMaxWidth(620);

        var javaRow = new javafx.scene.layout.HBox(8, javaPath, browseJava, detect);
        javaPath.setPrefWidth(360);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.add(new Label("RAM dedicata"), 0, 0);
        grid.add(new javafx.scene.layout.HBox(10, ram, ramValue), 1, 0);
        grid.add(new Label("Java (JAVA_HOME)"), 0, 1);
        grid.add(javaRow, 1, 1);
        grid.add(new Label("Argomenti JVM extra"), 0, 2);
        grid.add(extraArgs, 1, 2);
        grid.add(perf, 1, 3);
        grid.add(new Label("Risoluzione finestra"), 0, 4);
        grid.add(new javafx.scene.layout.HBox(8, width, new Label("×"), height), 1, 4);
        grid.add(new Label("Microsoft Client ID"), 0, 5);
        grid.add(clientId, 1, 5);

        var help = Components.subtitle("Il Client ID serve per il login Microsoft: crealo su "
                + "portal.azure.com (registrazione app, tipo \u201CPubblico\u201D) e incollalo qui.");
        help.setWrapText(true);

        card.getChildren().addAll(grid, help, save);
        getChildren().add(card);
    }

    private void load() {
        ram.setValue(ctx.config.ramMb);
        javaPath.setText(ctx.config.javaPath);
        extraArgs.setText(ctx.config.extraJvmArgs);
        perf.setSelected(ctx.config.performancePreset);
        clientId.setText(ctx.config.clientId);
        width.setText(String.valueOf(ctx.config.width));
        height.setText(String.valueOf(ctx.config.height));
    }

    private void save() {
        try {
            ctx.config.ramMb = (int) ram.getValue();
            ctx.config.javaPath = javaPath.getText().trim();
            ctx.config.extraJvmArgs = extraArgs.getText().trim();
            ctx.config.performancePreset = perf.isSelected();
            String oldId = ctx.config.clientId;
            ctx.config.clientId = clientId.getText().trim();
            if (!ctx.config.clientId.equals(oldId)) ctx.auth = new com.night.launcher.auth.MicrosoftAuth(ctx.config.clientId);
            ctx.config.width = parseInt(width.getText(), 854);
            ctx.config.height = parseInt(height.getText(), 480);
            ctx.saveConfig();
            ui.toast("Impostazioni salvate");
        } catch (Exception e) {
            ui.toast("Errore: " + e.getMessage());
        }
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
