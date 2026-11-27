package com.night.launcher.ui;

import com.night.launcher.LauncherContext;
import com.night.launcher.auth.Account;
import com.night.launcher.auth.MicrosoftAuth;
import com.night.launcher.instance.Instance;
import com.night.launcher.mods.Modrinth;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.function.Consumer;

public class MainWindow implements Ui, com.night.launcher.core.GameDownloader.Status {
    private final LauncherContext ctx;
    private final Stage stage;

    private final BorderPane layout = new BorderPane();
    private final StackPane center = new StackPane();
    private final VBox sidebar = new VBox(4);
    private final Label statusLabel = new Label("Pronto");
    private final ProgressBar progressBar = new ProgressBar();
    private final Label accountLabel = new Label();

    private HomeScreen homeScreen;
    private InstancesScreen instancesScreen;
    private ContentScreen modScreen;
    private ContentScreen rpScreen;
    private ContentScreen shaderScreen;
    private SkinScreen skinScreen;
    private SettingsScreen settingsScreen;

    private Process currentGame;
    private Stage consoleStage;
    private TextArea consoleArea;

    public MainWindow(LauncherContext ctx, Stage stage) {
        this.ctx = ctx;
        this.stage = stage;
    }

    public BorderPane build() {
        buildSidebar();
        buildScreens();

        VBox left = new VBox();
        left.getStyleClass().add("sidebar");
        left.setPrefWidth(220);
        Label logo = new Label("\u2601 Night");
        logo.getStyleClass().add("logo");
        logo.setPadding(new Insets(20, 16, 12, 16));

        VBox account = accountBox();

        left.getChildren().addAll(logo, sidebar, account);

        layout.setLeft(left);
        layout.setCenter(center);
        layout.setBottom(buildStatusBar());
        showScreen(homeScreen);
        updateAccountLabel();
        return layout;
    }

    private VBox accountBox() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.getStyleClass().add("account-box");
        accountLabel.getStyleClass().add("subtitle");
        accountLabel.setWrapText(true);

        Button microsoft = Components.primary("Login Microsoft");
        microsoft.setMaxWidth(Double.MAX_VALUE);
        microsoft.setOnAction(e -> showMicrosoftLogin());

        Button offline = Components.ghost("Account offline");
        offline.setMaxWidth(Double.MAX_VALUE);
        offline.setOnAction(e -> showOfflineLogin());

        Button logout = Components.danger("Esci");
        logout.setMaxWidth(Double.MAX_VALUE);
        logout.setOnAction(e -> {
            var acc = ctx.accounts.selected();
            if (acc.isPresent()) {
                ctx.accounts.remove(acc.get());
                updateAccountLabel();
                toast("Account rimosso");
            }
        });

        box.getChildren().addAll(accountLabel, microsoft, offline, logout);
        return box;
    }

    private void buildSidebar() {
        sidebar.setPadding(new Insets(0, 10, 10, 10));
        navButton("\u2302  Home", () -> showScreen(homeScreen));
        navButton("\u25A6  Istanze", () -> showScreen(instancesScreen));
        navButton("\u2699  Mod", () -> showScreen(modScreen));
        navButton("\u270E  Resource Pack", () -> showScreen(rpScreen));
        navButton("\u2600  Shader", () -> showScreen(shaderScreen));
        navButton("\u263A  Skin", () -> showScreen(skinScreen));
        navButton("\u2699  Impostazioni", () -> showScreen(settingsScreen));
    }

    private void navButton(String label, Runnable action) {
        Button b = new Button(label);
        b.getStyleClass().add("nav-button");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> action.run());
        sidebar.getChildren().add(b);
    }

    private void buildScreens() {
        homeScreen = new HomeScreen(ctx, this, () -> {
            var inst = homeScreen.selectedInstance();
            if (inst != null) play(inst);
            else toast("Crea prima un'istanza");
        });
        instancesScreen = new InstancesScreen(ctx, this, this::play);
        modScreen = new ContentScreen(ctx, this, Modrinth.Type.MOD);
        rpScreen = new ContentScreen(ctx, this, Modrinth.Type.RESOURCEPACK);
        shaderScreen = new ContentScreen(ctx, this, Modrinth.Type.SHADER);
        skinScreen = new SkinScreen(ctx, this);
        settingsScreen = new SettingsScreen(ctx, this);
        center.getChildren().setAll(homeScreen);
        homeScreen.setVisible(true);
    }

    private void showScreen(VBox screen) {
        center.getChildren().setAll(screen);
    }

    public void onManifestReady() {
        Platform.runLater(() -> {
            if (instancesScreen != null) instancesScreen.onManifestReady();
            status("Versioni caricate (" + ctx.manifest.versions.size() + ")");
        });
    }

    private HBox buildStatusBar() {
        HBox bar = new HBox(12, statusLabel, Components.hSpacer(), progressBar);
        bar.getStyleClass().add("status-bar");
        bar.setPadding(new Insets(8, 14, 8, 14));
        bar.setAlignment(Pos.CENTER_LEFT);
        progressBar.setPrefWidth(220);
        progressBar.setVisible(false);
        return bar;
    }

    @Override
    public void toast(String message) {
        Platform.runLater(() -> statusLabel.setText(message));
    }

    @Override
    public void status(String message) {
        Platform.runLater(() -> {
            statusLabel.setText(message);
            progressBar.setVisible(false);
        });
    }

    @Override
    public void progress(double pct) {
        Platform.runLater(() -> {
            progressBar.setVisible(true);
            progressBar.setProgress(pct);
        });
    }

    @Override
    public void refreshInstances() {
        Platform.runLater(() -> {
            homeScreen.refreshInstances();
            instancesScreen.refresh();
            modScreen.refreshInstances();
            rpScreen.refreshInstances();
            shaderScreen.refreshInstances();
        });
    }

    private void updateAccountLabel() {
        var acc = ctx.accounts.selected();
        accountLabel.setText(acc.map(a -> "\u25CF  " + a.name).orElse("\u25CB  Nessun account"));
    }

    // ---------- login ----------

    private void showMicrosoftLogin() {
        if (ctx.config.clientId == null || ctx.config.clientId.isBlank()) {
            toast("Imposta prima il Microsoft Client ID nelle Impostazioni");
            return;
        }
        VBox box = new VBox(14);
        box.setPadding(new Insets(20));
        Label code = new Label("...");
        code.getStyleClass().add("title");
        Button open = Components.primary("Apri la pagina di accesso");
        Label status = new Label("Richiedo il codice...");
        status.setWrapText(true);
        Button copy = Components.ghost("Copia codice");

        box.getChildren().addAll(
                Components.title("Login Microsoft"),
                Components.subtitle("1. Apri la pagina, 2. inserisci il codice, 3. accedi con il tuo account."),
                new HBox(10, code, copy),
                open, status);
        copy.setOnAction(e -> {
            var cc = new javafx.scene.input.ClipboardContent();
            cc.putString(code.getText());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
            toast("Codice copiato");
        });

        new Thread(() -> {
            try {
                MicrosoftAuth.DeviceCode dc = ctx.auth.startDeviceCode();
                Platform.runLater(() -> {
                    code.setText(dc.userCode());
                    status.setText("In attesa di autorizzazione...");
                    copy.setDisable(false);
                });
                copy.setOnAction(ev -> {
                    var cc = new javafx.scene.input.ClipboardContent();
                    cc.putString(dc.userCode());
                    javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
                    toast("Codice copiato");
                });
                var result = ctx.auth.pollUntilDone(dc, s -> Platform.runLater(() -> status.setText(s)));
                Platform.runLater(() -> {
                    if (result.account() != null) {
                        ctx.accounts.upsert(result.account());
                        updateAccountLabel();
                        toast("Benvenuto, " + result.account().name + "!");
                        ((Stage) code.getScene().getWindow()).close();
                    } else {
                        status.setText("Errore: " + result.error());
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> status.setText("Errore: " + e.getMessage()));
            }
        }, "msa-login").start();

        Components.dialog(stage, "Login Microsoft", box);
    }

    private void showOfflineLogin() {
        TextField name = new TextField();
        name.setPromptText("Nome utente");
        Button ok = Components.primary("Entra");
        VBox box = new VBox(12, Components.title("Account offline"),
                Components.subtitle("Solo per server crackati e singleplayer."), name, ok);
        box.setPadding(new Insets(20));
        ok.setOnAction(e -> {
            if (name.getText().isBlank()) {
                toast("Inserisci un nome");
                return;
            }
            ctx.accounts.upsert(Account.offline(name.getText().trim()));
            updateAccountLabel();
            toast("Account offline creato");
            ((Stage) name.getScene().getWindow()).hide();
        });
        Components.dialog(stage, "Account offline", box);
    }

    // ---------- play ----------

    private void play(Instance instance) {
        var acc = ctx.accounts.selected();
        if (acc.isEmpty()) {
            toast("Effettua prima il login");
            return;
        }
        ctx.config.lastInstanceId = instance.name;
        ctx.saveConfig();
        openConsole(instance.name);
        status("Preparo " + instance.name + "...");
        new Thread(() -> {
            try {
                Consumer<String> out = line -> Platform.runLater(() -> appendConsole(line));
                currentGame = ctx.play(instance, this, out);
                Platform.runLater(() -> status("Minecraft avviato (" + instance.name + ")"));
                currentGame.onExit().thenRun(() -> Platform.runLater(() -> {
                    status("Minecraft chiuso");
                    toast("Minecraft chiuso");
                }));
            } catch (Exception e) {
                Platform.runLater(() -> {
                    toast("Errore avvio: " + e.getMessage());
                    status("Errore avvio");
                    appendConsole("ERRORE: " + e.getMessage());
                });
            }
        }, "play").start();
    }

    private void openConsole(String title) {
        if (consoleStage == null) {
            consoleArea = new TextArea();
            consoleArea.setEditable(false);
            consoleArea.getStyleClass().add("console");
            VBox box = new VBox(consoleArea);
            VBox.setVgrow(consoleArea, Priority.ALWAYS);
            consoleStage = new Stage();
            consoleStage.setTitle("Console — " + title);
            consoleStage.setScene(new Scene(box, 720, 420));
            consoleStage.getScene().getStylesheets().add(getClass().getResource("/css/dark.css").toExternalForm());
        } else {
            consoleStage.setTitle("Console — " + title);
        }
        consoleArea.clear();
        consoleStage.show();
    }

    private void appendConsole(String line) {
        if (consoleArea == null) return;
        consoleArea.appendText(line + "\n");
    }
}
