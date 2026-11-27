package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import com.night.launcher.instance.Instance;
import com.night.launcher.mods.Modrinth;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.List;

/** Schermata Modrinth per mod, resource pack e shader. */
public class ContentScreen extends VBox {
    private final LauncherContext ctx;
    private final Ui ui;
    private final Modrinth.Type type;
    private final Modrinth api = new Modrinth();

    private final ComboBox<String> instancePicker = new ComboBox<>();
    private final TextField search = new TextField();
    private final ListView<Modrinth.SearchResult> results = new ListView<>();
    private final ListView<String> installed = new ListView<>();

    public ContentScreen(LauncherContext ctx, Ui ui, Modrinth.Type type) {
        this.ctx = ctx;
        this.ui = ui;
        this.type = type;
        setSpacing(14);
        setPadding(new Insets(24));

        getChildren().addAll(Components.title(switch (type) {
            case MOD -> "Mod";
            case RESOURCEPACK -> "Resource Pack";
            case SHADER -> "Shader";
        }));

        search.setPromptText("Cerca su Modrinth...");
        search.setPrefWidth(360);
        Button go = Components.primary("Cerca");
        go.setOnAction(e -> doSearch());
        search.setOnAction(e -> doSearch());

        instancePicker.setPrefWidth(240);
        refreshInstances();

        var loaderFilter = new ComboBox<String>();
        if (type == Modrinth.Type.MOD) {
            loaderFilter.getItems().addAll("fabric", "forge", "quilt", "neoforge");
            loaderFilter.setPromptText("Loader (auto dall'istanza)");
        }

        var top = new HBox(10, search, go, Components.hSpacer(), new Label("Istanza:"), instancePicker);
        if (type == Modrinth.Type.MOD) top.getChildren().add(loaderFilter);

        var detail = new VBox(6);
        detail.getStyleClass().add("card");
        detail.setPadding(new Insets(12));
        Label desc = new Label("Seleziona un risultato per vederne i dettagli.");
        desc.setWrapText(true);
        detail.getChildren().add(desc);

        results.setCellFactory(v -> new javafx.scene.control.ListCell<>() {
            private final VBox box = new VBox(2);
            private final HBox row = new HBox(10);
            private final Label title = new Label();
            private final Label downloads = new Label();
            private final Label descr = new Label();
            private final ImageView icon = new ImageView();
            private final Button install = Components.primary("Installa");

            {
                title.getStyleClass().add("card-title");
                downloads.getStyleClass().add("subtitle");
                descr.setWrapText(true);
                descr.setMaxWidth(560);
                icon.setFitWidth(36);
                icon.setFitHeight(36);
                row.getChildren().addAll(icon, new VBox(2, title, downloads), new VBox(2, descr), Components.hSpacer(), install);
                row.setPadding(new Insets(6));
                box.getChildren().add(row);
                setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
                install.setOnAction(e -> {
                    var item = getItem();
                    if (item != null) install(item);
                });
                setPrefWidth(0);
                setPrefHeight(64);
            }

            @Override
            protected void updateItem(Modrinth.SearchResult item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                title.setText(item.title());
                downloads.setText("\u2B07 " + Modrinth.formatDownloads(item.downloads())
                        + (item.loaders().isEmpty() ? "" : "  ·  " + String.join(", ", item.loaders())));
                descr.setText(item.description());
                if (item.iconUrl() != null && !item.iconUrl().isBlank()) {
                    try {
                        icon.setImage(new Image(item.iconUrl(), 36, 36, true, true, true));
                    } catch (Exception ignored) {
                    }
                } else {
                    icon.setImage(null);
                }
                setGraphic(box);
            }
        });

        installed.setCellFactory(v -> new javafx.scene.control.ListCell<>() {
            private final HBox row = new HBox(10);
            private final Label name = new Label();
            private final Button del = Components.danger("Rimuovi");

            {
                row.getChildren().addAll(name, Components.hSpacer(), del);
                del.setOnAction(e -> {
                    var item = getItem();
                    if (item == null) return;
                    try {
                        java.nio.file.Files.delete(java.nio.file.Path.of(item));
                        refreshInstalled();
                        ui.toast("Rimosso");
                    } catch (IOException ex) {
                        ui.toast("Errore: " + ex.getMessage());
                    }
                });
                setPrefHeight(36);
                setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                name.setText(java.nio.file.Path.of(item).getFileName().toString());
                setGraphic(row);
            }
        });

        results.setPrefHeight(320);
        installed.setPrefHeight(160);

        getChildren().addAll(top,
                new Label("Risultati"),
                results,
                new Label("Installati nell'istanza selezionata"),
                installed);

        instancePicker.valueProperty().addListener((o, a, b) -> refreshInstalled());
    }

    private void doSearch() {
        Instance inst = selectedInstance();
        String loader = type == Modrinth.Type.MOD ? loaderOf(inst) : null;
        if (type == Modrinth.Type.MOD && loader == null) {
            ui.toast("Seleziona un'istanza con Fabric, Quilt, Forge o NeoForge");
            return;
        }
        String q = search.getText();
        ui.status("Ricerca...");
        new Thread(() -> {
            try {
                List<Modrinth.SearchResult> found = api.search(q, type, loader,
                        inst != null ? inst.mcVersion : null);
                Platform.runLater(() -> {
                    results.getItems().setAll(found);
                    ui.status(found.size() + " risultati");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    ui.toast("Errore ricerca: " + e.getMessage());
                    ui.status("");
                });
            }
        }, "modrinth-search").start();
    }

    private void install(Modrinth.SearchResult r) {
        Instance inst = selectedInstance();
        if (inst == null) {
            ui.toast("Seleziona prima un'istanza");
            return;
        }
        String loader = loaderOf(inst);
        if (type == Modrinth.Type.MOD && loader == null) {
            ui.toast("Le mod richiedono Fabric, Quilt, Forge o NeoForge");
            return;
        }
        ui.status("Installo " + r.title() + "...");
        new Thread(() -> {
            try {
                var folder = switch (type) {
                    case MOD -> inst.modsDir();
                    case RESOURCEPACK -> inst.resourcePacksDir();
                    case SHADER -> inst.shaderPacksDir();
                };
                api.downloadLatest(r.id(), type, loader, inst.mcVersion, folder);
                Platform.runLater(() -> {
                    ui.toast("Installato: " + r.title());
                    ui.status("Pronto");
                    refreshInstalled();
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    ui.toast("Errore: " + e.getMessage());
                    ui.status("");
                });
            }
        }, "modrinth-install").start();
    }

    private String loaderOf(Instance inst) {
        if (inst == null || inst.loader == null) return null;
        return switch (inst.loader) {
            case "fabric" -> "fabric";
            case "quilt" -> "quilt";
            case "forge" -> "forge";
            case "neoforge" -> "neoforge";
            default -> null;
        };
    }

    private Instance selectedInstance() {
        String n = instancePicker.getValue();
        return n == null ? null : ctx.instances.find(n).orElse(null);
    }

    public void refreshInstances() {
        String sel = instancePicker.getValue();
        instancePicker.getItems().clear();
        for (Instance i : ctx.instances.instances) instancePicker.getItems().add(i.name);
        if (sel != null && instancePicker.getItems().contains(sel)) {
            instancePicker.getSelectionModel().select(sel);
        } else if (!instancePicker.getItems().isEmpty()) {
            instancePicker.getSelectionModel().selectFirst();
        }
        refreshInstalled();
    }

    private void refreshInstalled() {
        installed.getItems().clear();
        Instance inst = selectedInstance();
        if (inst == null) return;
        try {
            var folder = switch (type) {
                case MOD -> inst.modsDir();
                case RESOURCEPACK -> inst.resourcePacksDir();
                case SHADER -> inst.shaderPacksDir();
            };
            for (var p : inst.listJars(folder)) installed.getItems().add(p.toString());
        } catch (IOException ignored) {
        }
    }
}
