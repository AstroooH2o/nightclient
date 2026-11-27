package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import com.night.launcher.instance.Instance;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class HomeScreen extends VBox {
    private final LauncherContext ctx;
    private final Ui ui;
    private final Runnable playAction;
    private final ComboBox<String> instancePicker = new ComboBox<>();

    public HomeScreen(LauncherContext ctx, Ui ui, Runnable playAction) {
        this.ctx = ctx;
        this.ui = ui;
        this.playAction = playAction;
        setSpacing(16);
        setPadding(new Insets(32));
        setAlignment(Pos.TOP_LEFT);

        Label hero = Components.title("Night Launcher");
        hero.setStyle("-fx-font-size: 30px; -fx-text-fill: -fx-accent;");
        Label sub = Components.subtitle("Vanilla, Fabric, Quilt, Forge e NeoForge in un'unica interfaccia.");

        var playBtn = Components.primary("\u25B6  Gioca");
        playBtn.setPrefWidth(160);
        playBtn.setPrefHeight(44);
        playBtn.setOnAction(e -> playAction.run());
        playBtn.setDisable(false);

        instancePicker.setPrefWidth(280);
        instancePicker.setPrefHeight(44);
        refreshInstances();
        playBtn.setDisable(instancePicker.getItems().isEmpty());

        VBox quick = Components.card(
                new Label("Avvio rapido"),
                new VBox(8) {{
                    getChildren().addAll(new Label("Istanza:"), instancePicker);
                }},
                new Region(),
                playBtn);
        quick.setPrefWidth(420);

        VBox perf = Components.card(
                new Label("Boost FPS attivo: " + (ctx.config.performancePreset ? "S\u00EC" : "No")),
                new Label("RAM: " + (ctx.config.ramMb / 1024) + " GB"),
                Components.subtitle("Installa Sodium + Lithium dalla sezione Mod per il massimo dei FPS."));

        getChildren().addAll(hero, sub, quick, perf);
    }

    public void refreshInstances() {
        String sel = instancePicker.getValue();
        instancePicker.getItems().clear();
        for (Instance i : ctx.instances.instances) {
            instancePicker.getItems().add(i.name);
        }
        if (sel != null && instancePicker.getItems().contains(sel)) {
            instancePicker.getSelectionModel().select(sel);
        } else if (ctx.config.lastInstanceId != null
                && instancePicker.getItems().contains(ctx.config.lastInstanceId)) {
            instancePicker.getSelectionModel().select(ctx.config.lastInstanceId);
        } else if (!instancePicker.getItems().isEmpty()) {
            instancePicker.getSelectionModel().selectFirst();
        }
    }

    public Instance selectedInstance() {
        String name = instancePicker.getValue();
        return name == null ? null : ctx.instances.find(name).orElse(null);
    }
}
