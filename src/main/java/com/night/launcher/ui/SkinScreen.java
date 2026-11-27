package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import com.night.launcher.skins.SkinManager;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.nio.file.Files;
import java.nio.file.Path;

public class SkinScreen extends VBox {
    private final LauncherContext ctx;
    private final Ui ui;
    private final ImageView preview = new ImageView();
    private Path selectedFile;
    private final Label fileName = new Label("Nessun file selezionato");
    private final RadioButton classic = new RadioButton("Classic (Steve)");
    private final RadioButton slim = new RadioButton("Slim (Alex)");

    public SkinScreen(LauncherContext ctx, Ui ui) {
        this.ctx = ctx;
        this.ui = ui;
        setSpacing(14);
        setPadding(new Insets(24));
        getChildren().addAll(Components.title("Skin"));

        preview.setFitWidth(160);
        preview.setFitHeight(320);
        preview.setPreserveRatio(false);
        preview.setSmooth(true);

        var pick = Components.primary("Scegli PNG...");
        pick.setOnAction(e -> chooseFile());

        ToggleGroup model = new ToggleGroup();
        classic.setToggleGroup(model);
        slim.setToggleGroup(model);
        classic.setSelected(true);

        var apply = Components.primary("Applica all'account Microsoft");
        apply.setOnAction(e -> apply());

        var accountLabel = new Label();
        var acc = ctx.accounts.selected();
        accountLabel.setText(acc.isPresent()
                ? "Account: " + acc.get().name + (acc.get().isMsa() ? "" : " (offline: la skin \u00E8 solo locale)")
                : "Nessun account connesso");

        var left = new VBox(10, preview, fileName);
        left.getStyleClass().add("card");
        left.setPadding(new Insets(16));

        var right = new VBox(12,
                new Label("Modello"),
                new HBox(12, classic, slim),
                new Label(accountLabel.getText()),
                apply);
        right.getStyleClass().add("card");
        right.setPadding(new Insets(16));
        right.setMaxWidth(420);

        var row = new HBox(20, left, right);
        getChildren().addAll(row);
    }

    private void chooseFile() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Seleziona skin");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Immagine PNG", "*.png"));
        var file = fc.showOpenDialog(getScene().getWindow());
        if (file == null) return;
        selectedFile = file.toPath();
        fileName.setText(file.getName());
        try {
            preview.setImage(new Image(Files.newInputStream(selectedFile)));
        } catch (Exception e) {
            ui.toast("Immagine non valida");
        }
    }

    private void apply() {
        var acc = ctx.accounts.selected();
        if (acc.isEmpty()) {
            ui.toast("Prima effettua il login");
            return;
        }
        if (selectedFile == null) {
            ui.toast("Seleziona un file PNG");
            return;
        }
        String variant = slim.isSelected() ? "slim" : "classic";
        ui.status("Carico la skin...");
        new Thread(() -> {
            try {
                SkinManager.upload(acc.get(), selectedFile, variant);
                Platform.runLater(() -> {
                    ui.toast("Skin applicata! (potrebbe volerci un minuto in gioco)");
                    ui.status("Pronto");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    ui.toast("Errore: " + e.getMessage());
                    ui.status("");
                });
            }
        }, "skin-upload").start();
    }
}
