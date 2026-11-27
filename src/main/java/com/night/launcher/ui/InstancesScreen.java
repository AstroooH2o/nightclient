package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import com.night.launcher.core.VersionManifest;
import com.night.launcher.instance.Instance;
import com.night.launcher.loader.FabricSupport;
import com.night.launcher.loader.ForgeSupport;
import com.night.launcher.util.OS;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

public class InstancesScreen extends VBox {
    private final LauncherContext ctx;
    private final Ui ui;
    private final Consumer<Instance> playAction;
    private final FlowPane grid = new FlowPane(16, 16);
    private final java.util.List<VersionManifest.Entry> gameVersions = new java.util.ArrayList<>();

    public InstancesScreen(LauncherContext ctx, Ui ui, Consumer<Instance> playAction) {
        this.ctx = ctx;
        this.ui = ui;
        this.playAction = playAction;
        setSpacing(16);
        setPadding(new Insets(24));
        getChildren().addAll(Components.title("Istanze"), grid);
    }

    public void onManifestReady() {
        gameVersions.clear();
        for (var e : ctx.manifest.byType("release", "snapshot")) gameVersions.add(e);
        refresh();
    }

    public void refresh() {
        grid.getChildren().clear();
        grid.setPadding(new Insets(4));

        var newCard = new VBox(8);
        newCard.getStyleClass().add("card");
        newCard.setPadding(new Insets(18));
        newCard.setPrefSize(240, 140);
        var newBtn = Components.primary("+  Nuova istanza");
        newBtn.setOnAction(e -> showCreateDialog());
        newCard.getChildren().add(newBtn);
        grid.getChildren().add(newCard);

        for (Instance i : ctx.instances.instances) {
            grid.getChildren().add(instanceCard(i));
        }
    }

    private VBox instanceCard(Instance i) {
        VBox card = new VBox(8);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(18));
        card.setPrefSize(240, 140);

        Label name = new Label(i.name);
        name.getStyleClass().add("card-title");
        Label meta = new Label(i.mcVersion + "  ·  " + loaderLabel(i));
        meta.getStyleClass().add("subtitle");

        var play = Components.primary("Gioca");
        play.setMaxWidth(Double.MAX_VALUE);
        play.setOnAction(e -> playAction.accept(i));

        var open = Components.ghost("Apri cartella");
        open.setMaxWidth(Double.MAX_VALUE);
        open.setOnAction(e -> OS.openFolder(i.dir));

        var del = Components.danger("Elimina");
        del.setMaxWidth(Double.MAX_VALUE);
        del.setOnAction(e -> {
            try {
                ctx.instances.delete(i);
                refresh();
                ui.refreshInstances();
                ui.toast("Istanza eliminata");
            } catch (Exception ex) {
                ui.toast("Errore: " + ex.getMessage());
            }
        });

        card.getChildren().addAll(name, meta, play, open, del);
        return card;
    }

    private String loaderLabel(Instance i) {
        return switch (i.loader == null ? "vanilla" : i.loader) {
            case "fabric" -> "Fabric " + i.loaderVersion;
            case "quilt" -> "Quilt " + i.loaderVersion;
            case "forge" -> "Forge " + i.loaderVersion;
            case "neoforge" -> "NeoForge " + i.loaderVersion;
            default -> "Vanilla";
        };
    }

    private void showCreateDialog() {
        TextField name = new TextField();
        name.setPromptText("La mia istanza");
        ComboBox<String> mcVersion = new ComboBox<>();
        for (var e : gameVersions) mcVersion.getItems().add(e.id());
        ComboBox<String> loader = new ComboBox<>();
        loader.getItems().addAll("Vanilla", "Fabric", "Quilt", "Forge", "NeoForge");
        loader.getSelectionModel().selectFirst();
        ComboBox<String> loaderVersion = new ComboBox<>();
        loaderVersion.setDisable(true);

        Runnable updateLoaderVersions = () -> {
            String mv = mcVersion.getValue();
            String ld = loader.getValue();
            loaderVersion.getItems().clear();
            loaderVersion.getSelectionModel().clearSelection();
            boolean needed = !"Vanilla".equals(ld);
            loaderVersion.setDisable(!needed);
            if (!needed || mv == null) return;
            ui.status("Carico versioni " + ld + "...");
            new Thread(TaskRunner.run(() -> {
                try {
                    List<String> versions = new java.util.ArrayList<>();
                    switch (ld) {
                        case "Fabric" -> new FabricSupport(false, ctx.versionsDir).loaderVersions()
                                .forEach(v -> versions.add(v.version()));
                        case "Quilt" -> new FabricSupport(true, ctx.versionsDir).loaderVersions()
                                .forEach(v -> versions.add(v.version()));
                        case "Forge" -> new ForgeSupport(ForgeSupport.Loader.FORGE, ctx.root)
                                .buildsFor(mv).forEach(b -> versions.add(b.version()));
                        case "NeoForge" -> new ForgeSupport(ForgeSupport.Loader.NEOFORGE, ctx.root)
                                .buildsFor(mv).forEach(b -> versions.add(b.version()));
                        default -> {
                        }
                    }
                    javafx.application.Platform.runLater(() -> {
                        loaderVersion.getItems().setAll(versions);
                        if (!versions.isEmpty()) loaderVersion.getSelectionModel().selectFirst();
                        ui.status("Versioni caricate");
                    });
                } catch (Exception ex) {
                    javafx.application.Platform.runLater(() -> ui.toast("Errore: " + ex.getMessage()));
                }
            })).start();
        };

        loader.setOnAction(e -> updateLoaderVersions.run());
        whenSelected(mcVersion, () -> {
            if (!loaderVersion.isDisable()) updateLoaderVersions.run();
        });

        Button create = Components.primary("Crea istanza");
        create.setOnAction(e -> {
            if (name.getText().isBlank() || mcVersion.getValue() == null) {
                ui.toast("Nome e versione sono obbligatori");
                return;
            }
            String ld = loader.getValue().toLowerCase();
            if (!"Vanilla".equals(loader.getValue()) && loaderVersion.getValue() == null) {
                ui.toast("Seleziona la versione del loader");
                return;
            }
            create.setDisable(true);
            String mv = mcVersion.getValue();
            String lv = loaderVersion.getValue();

            new Thread(TaskRunner.run(() -> {
                try {
                    Instance inst;
                    switch (ld) {
                        case "fabric" -> {
                            ui.status("Installo Fabric...");
                            String id = new FabricSupport(false, ctx.versionsDir).install(mv, lv);
                            inst = ctx.instances.create(name.getText().trim(), mv, "fabric", lv);
                            inst.versionId = id;
                            ctx.instances.save(inst);
                        }
                        case "quilt" -> {
                            ui.status("Installo Quilt...");
                            String id = new FabricSupport(true, ctx.versionsDir).install(mv, lv);
                            inst = ctx.instances.create(name.getText().trim(), mv, "quilt", lv);
                            inst.versionId = id;
                            ctx.instances.save(inst);
                        }
                        case "forge", "neoforge" -> {
                            ui.status("Installo " + loader.getValue() + " (pu\u00F2 richiedere qualche minuto)...");
                            var support = new ForgeSupport(ld.equals("forge")
                                    ? ForgeSupport.Loader.FORGE : ForgeSupport.Loader.NEOFORGE, ctx.root);
                            var java = com.night.launcher.core.JavaLocator.select(ctx.config.javaPath, 8);
                            if (java.isEmpty()) throw new Exception("Serve Java 8+ per eseguire l'installer");
                            String build = ld.equals("forge") ? mv + "-" + lv : lv;
                            String id = support.install(build, java.get());
                            inst = ctx.instances.create(name.getText().trim(), mv, ld, lv);
                            inst.versionId = id;
                            ctx.instances.save(inst);
                        }
                        default -> {
                            inst = ctx.instances.create(name.getText().trim(), mv, "vanilla", null);
                            inst.versionId = mv;
                            ctx.instances.save(inst);
                        }
                    }
                    javafx.application.Platform.runLater(() -> {
                        refresh();
                        ui.refreshInstances();
                        ui.toast("Istanza creata: " + inst.name);
                        ui.status("Pronto");
                        create.getScene().getWindow().hide();
                    });
                } catch (Exception ex) {
                    javafx.application.Platform.runLater(() -> {
                        ui.toast("Errore: " + ex.getMessage());
                        ui.status("Errore installazione");
                        create.setDisable(false);
                    });
                }
            })).start();
        });

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(12);
        form.setPadding(new Insets(20));
        form.add(new Label("Nome"), 0, 0);
        form.add(name, 1, 0);
        form.add(new Label("Versione Minecraft"), 0, 1);
        form.add(mcVersion, 1, 1);
        form.add(new Label("Loader"), 0, 2);
        form.add(loader, 1, 2);
        form.add(new Label("Versione loader"), 0, 3);
        form.add(loaderVersion, 1, 3);
        form.add(new HBox(create), 1, 4);

        var dialog = new VBox(form);
        Components.dialog((Stage) getScene().getWindow(), "Nuova istanza", dialog);
    }

    private void whenSelected(ComboBox<String> cb, Runnable action) {
        cb.valueProperty().addListener((o, a, b) -> {
            if (b != null && !cb.isDisable()) action.run();
        });
    }

    static class TaskRunner {
        static Task<Void> run(ThrowingRunnable r) {
            return new Task<>() {
                @Override
                protected Void call() {
                    try {
                        r.run();
                    } catch (Exception ignored) {
                    }
                    return null;
                }
            };
        }

        interface ThrowingRunnable {
            void run() throws Exception;
        }
    }
}
