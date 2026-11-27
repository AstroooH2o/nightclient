package com.night.launcher;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.nio.file.Path;

public class LauncherApp extends Application {
    private LauncherContext ctx;

    @Override
    public void init() throws Exception {
        Path root = Path.of(System.getProperty("user.home"), ".nightlauncher");
        ctx = new LauncherContext(root);
    }

    @Override
    public void start(Stage stage) throws Exception {
        var window = new com.night.launcher.ui.MainWindow(ctx, stage);
        Scene scene = new Scene(window.build(), 1100, 700);
        scene.getStylesheets().add(getClass().getResource("/css/dark.css").toExternalForm());
        stage.setTitle("Night Launcher");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();

        ctx.refreshManifestAsync(
                () -> window.onManifestReady(),
                e -> Platform.runLater(() -> window.toast("Errore manifest: " + e.getMessage())));
    }

    @Override
    public void stop() {
        ctx.saveConfig();
        System.exit(0);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
