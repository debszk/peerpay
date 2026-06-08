package com.peerpay.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.peerpay.exception.StorageException;
import com.peerpay.exception.ValidationException;
import com.peerpay.model.*;
import com.peerpay.model.enums.NotificationType;
import com.peerpay.model.enums.ObligationStatus;
import com.peerpay.storage.JsonStorage;
import com.peerpay.storage.ObjectStreamStorage;
import com.peerpay.storage.db.*;
import com.peerpay.util.Config;
import com.peerpay.util.ConfigLoader;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.*;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;


public class FxApp extends Application {

    private DataSnapshot snapshot = new DataSnapshot();
    private final ObservableList<User> users = FXCollections.observableArrayList();
    private final ObservableList<Obligation> obligations = FXCollections.observableArrayList();
    private final ObservableList<Notification> notifications = FXCollections.observableArrayList();

    private UserRepository userRepo;
    private ObligationRepository oblRepo;
    private AccountRepository accRepo;
    private FriendRequestRepository friendRequestRepo;

    private final ObjectProperty<String> currentRole = new SimpleObjectProperty<>(null);
    private final ObjectProperty<User> currentUser = new SimpleObjectProperty<>(null);
    private final ObjectProperty<Obligation> selectedObl = new SimpleObjectProperty<>(null);

    private final ObjectProperty<java.time.LocalDate> calendarSelectedDate =
            new SimpleObjectProperty<>(java.time.LocalDate.now());

    private final ObjectProperty<Obligation> selectedObligation =
            new SimpleObjectProperty<>(null);

    private Config cfg;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private Scene loginScene, adminScene, userScene;

    private Path dataJson() { return Path.of(cfg.dataDir, "peerpay.json"); }
    private Path dataBin() { return Path.of(cfg.dataDir, "peerpay.bin"); }
    private Config loadCfg() {
        try {
            return ConfigLoader.loadFromClasspath("application.properties");
        } catch (FileNotFoundException e) {
            System.err.println("Config file not found, using defaults.");
        } catch (IOException e) {
            System.err.println("Error reading config, using defaults: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            System.err.println("Invalid config values, using defaults: " + e.getMessage());
        }
        return new Config();
    }


    private Map<String, User> userIndex() {
        return users.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
    }

    /*
    private Optional<Account> accountByUserId(String userId) {
        return accounts.stream().filter(a -> Objects.equals(a.userId, userId)).findFirst();
    }
*/
    private String handle(String userId) {
        if (userId == null) return "?";
        User u = users.stream().filter(x -> Objects.equals(x.getId(), userId)).findFirst().orElse(null);
        if (u == null) return "?";
        String un = u.getUsername();
        String tg = u.getTag4();
        if (un == null || tg == null) return "?";
        return un + "#" + tg;
    }

    private void toast(String msg) {
        Stage st = Stage.getWindows().stream()
                .filter(w -> w instanceof Stage s && s.isShowing())
                .map(w -> (Stage) w).findFirst().orElse(null);
        if (st == null || st.getScene() == null) return;
        var root = (Pane) st.getScene().getRoot();
        Label l = new Label(msg);
        l.setStyle("-fx-background-color: rgba(15,23,42,0.95); " +
                "-fx-text-fill: #e5e7eb; -fx-padding: 8 14; -fx-background-radius: 999;");
        StackPane wrap = new StackPane(l);
        wrap.setMouseTransparent(true);
        StackPane.setAlignment(l, Pos.BOTTOM_CENTER);
        if (root instanceof Pane p) p.getChildren().add(wrap);
        Timeline t = new Timeline(new KeyFrame(Duration.seconds(2.2), e -> {
            if (root instanceof Pane p) p.getChildren().remove(wrap);
        }));
        t.play();
    }

    private void alert(Alert.AlertType type, String msg) {
        Alert a = new Alert(type);
        a.setTitle(type == Alert.AlertType.ERROR ? "Error" :
                type == Alert.AlertType.WARNING ? "Warning" :
                        type == Alert.AlertType.INFORMATION ? "Info" : "Message");

        a.setHeaderText(null);
        a.setContentText(msg);

        a.setGraphic(null);

        DialogPane dp = a.getDialogPane();

        try {
            dp.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/peerpay.css")
            ).toExternalForm());
        } catch (Exception ignore) {}

        dp.getStyleClass().add("pp-alert");

        Node gc = dp.lookup(".graphic-container");
        if (gc != null) {
            gc.setManaged(false);
            gc.setVisible(false);
        }

        a.showAndWait();
    }


    private TextFormatter<String> moneyFormatter() {
        UnaryOperator<TextFormatter.Change> f = c ->
                c.getControlNewText().matches("\\d{0,7}(\\.\\d{0,2})?") ? c : null;
        return new TextFormatter<>(f);
    }

    private TextFormatter<String> phoneFormatter() {
        UnaryOperator<TextFormatter.Change> f = c ->
                c.getControlNewText().matches("\\+?\\d{0,15}") ? c : null;
        return new TextFormatter<>(f);
    }

    private TextFormatter<String> ibanMaskedFormatter() {
        UnaryOperator<TextFormatter.Change> f = c ->
                c.getControlNewText().matches("[A-Za-z0-9*\\s]{0,34}") ? c : null;
        return new TextFormatter<>(f);
    }

    private void recomputeOverdues() {
        LocalDateTime now = LocalDateTime.now();
        for (var o : snapshot.obligations) {
            if ((o.getStatus() == ObligationStatus.PENDING || o.getStatus() == ObligationStatus.ACTIVE)
                    && o.getDueAt() != null && now.isAfter(o.getDueAt())) {
                o.setStatus(ObligationStatus.OVERDUE);
            }
        }
    }

    private void pushSnapshot() {
        users.setAll(snapshot.users);
        obligations.setAll(snapshot.obligations);
        notifications.setAll(snapshot.notifications);
    }

    private void pullSnapshot() {
        snapshot.users.clear();
        snapshot.users.addAll(users);
        snapshot.obligations.clear();
        snapshot.obligations.addAll(obligations);
        snapshot.notifications.clear();
        snapshot.notifications.addAll(notifications);
    }

    private void saveSnapshotAllFormats() throws StorageException {
        pullSnapshot();

        JsonStorage js = new JsonStorage();
        ObjectStreamStorage os = new ObjectStreamStorage();

        js.save(snapshot, dataJson());
        os.save(snapshot, dataBin());
    }

    private void backupFile(Path p) throws IOException {
        if (Files.exists(p)) {
            Files.copy(
                    p,
                    p.resolveSibling(p.getFileName() + ".bak"),
                    StandardCopyOption.REPLACE_EXISTING
            );
        }
    }

    private void saveWithBackupAllFormats() throws StorageException, IOException {
        backupFile(dataJson());
        backupFile(dataBin());

        saveSnapshotAllFormats();
    }


    private void saveSilently() {
        try {
            Files.createDirectories(Path.of(cfg.dataDir));
            saveWithBackupAllFormats();
        } catch (IOException | StorageException e) {
            System.err.println("Auto-save failed: " + e.getMessage());
        }
    }

    private String randomTag4DbSafe(String username) {
        Random rnd = new Random();
        while (true) {
            String tag = String.format("%04d", rnd.nextInt(10000));
            if (accRepo.findByUsernameTag(username, tag) == null) {
                return tag;
            }
        }
    }



    private void loadSnapshot(Path p) throws StorageException {
        snapshot = new JsonStorage().load(p);
        recomputeOverdues();
        pushSnapshot();
    }

private Scene buildLoginScene(Stage stage) {

    BorderPane root = new BorderPane();
    root.setStyle("""
        -fx-background-color: linear-gradient(to bottom right,#020617,#0b1120,#1d1b4b);
        """);

    Node avatar = buildGlowUserIcon();
    StackPane avatarWrap = new StackPane(avatar);
    avatarWrap.setPadding(new Insets(0, 0, 12, 0));

    Label appTitle = new Label("PeerPay");
    appTitle.setFont(Font.font("Inter", FontWeight.EXTRA_BOLD, 24));
    appTitle.setStyle("-fx-text-fill:#f9fafb;");

    Label subtitle = new Label("Sign in to your account");
    subtitle.setFont(Font.font("Inter", FontWeight.NORMAL, 13));
    subtitle.setStyle("-fx-text-fill:#9ca3af;");

    VBox titleBox = new VBox(4, appTitle, subtitle);
    titleBox.setAlignment(Pos.CENTER);

    TextField tfUser = new TextField();
    tfUser.setPromptText("Username / phone / handle");
    tfUser.setMaxWidth(Double.MAX_VALUE);
    tfUser.setStyle("""
        -fx-background-color:rgba(15,23,42,0.95);
        -fx-background-radius:12;
        -fx-border-radius:12;
        -fx-border-color:rgba(55,65,81,0.9);
        -fx-text-fill:#e5e7eb;
        -fx-prompt-text-fill:#6b7280;
        -fx-padding:9 12 9 12;
        -fx-font-size:13;
        """);

    Label iconUser = new Label("\uD83D\uDC64");
    iconUser.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:16;");

    StackPane iconUserBox = new StackPane(iconUser);
    iconUserBox.setPrefWidth(40);
    iconUserBox.setStyle("""
        -fx-background-color:rgba(15,23,42,0.95);
        -fx-background-radius:12 0 0 12;
        """);

    HBox rowUser = new HBox(iconUserBox, tfUser);
    rowUser.setSpacing(0);
    rowUser.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(tfUser, Priority.ALWAYS);

    PasswordField pfPass = new PasswordField();
    pfPass.setPromptText("Password");
    pfPass.setMaxWidth(Double.MAX_VALUE);
    pfPass.setStyle("""
        -fx-background-color:rgba(15,23,42,0.95);
        -fx-background-radius:12;
        -fx-border-radius:12;
        -fx-border-color:rgba(55,65,81,0.9);
        -fx-text-fill:#e5e7eb;
        -fx-prompt-text-fill:#6b7280;
        -fx-padding:9 12 9 12;
        -fx-font-size:13;
        """);

    Label iconPass = new Label("\uD83D\uDD12");
    iconPass.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:16;");

    StackPane iconPassBox = new StackPane(iconPass);
    iconPassBox.setPrefWidth(40);
    iconPassBox.setStyle("""
        -fx-background-color:rgba(15,23,42,0.95);
        -fx-background-radius:12 0 0 12;
        """);

    HBox rowPass = new HBox(iconPassBox, pfPass);
    rowPass.setSpacing(0);
    rowPass.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(pfPass, Priority.ALWAYS);

    Button btnLogin = new Button("Sign in");
    btnLogin.setDefaultButton(true);
    btnLogin.setMaxWidth(Double.MAX_VALUE);
    btnLogin.setStyle("""
        -fx-background-color: linear-gradient(to right,#22c55e,#84cc16);
        -fx-text-fill:#f9fafb;
        -fx-font-weight:bold;
        -fx-background-radius:999;
        -fx-padding:10 30 10 30;
        -fx-font-size:13;
        """);

    btnLogin.setOnAction(e -> {
        if (doLogin(tfUser.getText().trim(), pfPass.getText())) {
            tfUser.clear();
            pfPass.clear();
            stage.setScene("ADMIN".equals(currentRole.get()) ? adminScene : userScene);
        }
    });

    tfUser.setOnAction(e -> pfPass.requestFocus());

    pfPass.setOnAction(e -> btnLogin.fire());

    Label lblNoAcc = new Label("Don’t have an account?");
    lblNoAcc.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;");

    Button btnRegister = new Button("Create one");
    btnRegister.setStyle("""
        -fx-background-color: transparent;
        -fx-text-fill:#38bdf8;
        -fx-font-weight:bold;
        -fx-underline:true;
        -fx-border-color:transparent;
        -fx-font-size:12;
        """);
    btnRegister.setOnAction(e -> showSignupDialog(stage));

    HBox bottomRow = new HBox(6, lblNoAcc, btnRegister);
    bottomRow.setAlignment(Pos.CENTER);

    VBox card = new VBox(18,
            avatarWrap,
            titleBox,
            rowUser,
            rowPass,
            btnLogin,
            bottomRow
    );
    card.setPadding(new Insets(28, 36, 28, 36));
    card.setAlignment(Pos.TOP_CENTER);
    card.setMaxWidth(420);
    card.setStyle("""
        -fx-background-color:rgba(15,23,42,0.96);
        -fx-background-radius:32;
        -fx-border-radius:32;
        -fx-border-color:rgba(148,163,184,0.35);
        -fx-effect:dropshadow(gaussian, rgba(15,23,42,0.85), 40, 0.8, 0, 22);
        """);

    card.setOnKeyPressed(ev -> {
        if (ev.getCode() == javafx.scene.input.KeyCode.ENTER) {
            btnLogin.fire();
        }
    });
    card.setFocusTraversable(true);

    BorderPane.setAlignment(card, Pos.CENTER);
    root.setCenter(card);
    BorderPane.setMargin(card, new Insets(20));

    Scene sc = new Scene(root, 960, 640);
    try {
        sc.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/peerpay.css")).toExternalForm());
    } catch (Exception ignore) {}
    return sc;
}


    private Node buildGlowUserIcon() {
        double SIZE = 92;

        var is = getClass().getResourceAsStream("/assets/avatar.png");
        if (is == null) {

            Label fallback = new Label("P");
            fallback.setMinSize(SIZE, SIZE);
            fallback.setAlignment(Pos.CENTER);
            fallback.setStyle("""
            -fx-background-color: linear-gradient(to bottom,#4f46e5,#7c3aed);
            -fx-background-radius:999;
            -fx-text-fill:#f9fafb;
            -fx-font-weight:bold;
            -fx-font-size:26;
        """);
            return fallback;
        }

        Image img = new Image(is);
        ImageView iv = new ImageView(img);
        iv.setFitWidth(SIZE);
        iv.setFitHeight(SIZE);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }


    private void showSignupDialog(Stage owner) {
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.initOwner(owner);
        dlg.setTitle("Create account");
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        DialogPane dp = dlg.getDialogPane();

        try {
            dp.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/peerpay.css")
            ).toExternalForm());
        } catch (Exception ignore) {}

        dp.setStyle("""
        -fx-background-color:rgba(15,23,42,0.98);
        -fx-text-fill:#e5e7eb;
        """);

        TextField tfUsername = new TextField();
        tfUsername.setPromptText("Username");

        PasswordField pfPass = new PasswordField();
        pfPass.setPromptText("Password");

        TextField tfFirst = new TextField();
        tfFirst.setPromptText("First name");

        TextField tfLast = new TextField();
        tfLast.setPromptText("Last name");

        TextField tfPhone = new TextField();
        tfPhone.setPromptText("Phone (+407...)");
        tfPhone.setTextFormatter(phoneFormatter());

        ComboBox<String> bankCombo = new ComboBox<>();
        bankCombo.getItems().addAll(
                "Alpha Bank","Banca Transilvania","BCR","BRD","CEC Bank","EximBank","First Bank",
                "Garanti BBVA","ING Bank","Libra Internet Bank","Monese","N26","OTP Bank",
                "Orange Money","Raiffeisen Bank","Revolut","TBI Bank","UniCredit Bank",
                "Vista Bank","Wise"
        );
        bankCombo.setPromptText("Select bank");
        bankCombo.setEditable(false);

        TextField tfIban = new TextField();
        tfIban.setPromptText("IBAN (masked)");
        tfIban.setTextFormatter(ibanMaskedFormatter());

        String fieldStyle = """
        -fx-background-color:#020617;
        -fx-text-fill:#e5e7eb;
        -fx-prompt-text-fill:#6b7280;
        -fx-border-color:#1e293b;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:8 14;
        """;

        for (TextField tf : List.of(tfUsername, pfPass, tfFirst, tfLast, tfPhone, tfIban)) {
            tf.setStyle(fieldStyle);
            tf.setPrefWidth(240);
        }

        bankCombo.setStyle("""
        -fx-background-color:#020617;
        -fx-border-color:#1e293b;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:6 12;
        -fx-mark-color:#e5e7eb;
        """);

        bankCombo.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);

                boolean showPrompt = empty || item == null;
                setText(showPrompt ? bankCombo.getPromptText() : item);

                String color = showPrompt ? "#6b7280" : "#e5e7eb";

                setStyle(
                        "-fx-background-color: transparent;" +
                                "-fx-text-fill: " + color + ";" +
                                "-fx-font-size: 12;"
                );
            }
        });

        bankCombo.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item);

                setStyle(
                        "-fx-background-color:#020617;" +
                                "-fx-text-fill:#e5e7eb;" +
                                "-fx-font-size: 12;"
                );
            }
        });

        tfUsername.setOnAction(e -> pfPass.requestFocus());
        pfPass.setOnAction(e -> tfFirst.requestFocus());
        tfFirst.setOnAction(e -> tfLast.requestFocus());
        tfLast.setOnAction(e -> tfPhone.requestFocus());
        tfPhone.setOnAction(e -> bankCombo.requestFocus());
        bankCombo.setOnKeyPressed(ev -> {
            if (ev.getCode() == javafx.scene.input.KeyCode.ENTER) tfIban.requestFocus();
        });

        Button okBtn = (Button) dp.lookupButton(ButtonType.OK);
        Button cancelBtn = (Button) dp.lookupButton(ButtonType.CANCEL);

        okBtn.setDefaultButton(true);
        tfIban.setOnAction(e -> okBtn.fire());

        okBtn.disableProperty().bind(
                tfUsername.textProperty().isEmpty()
                        .or(pfPass.textProperty().isEmpty())
                        .or(tfFirst.textProperty().isEmpty())
                        .or(tfLast.textProperty().isEmpty())
                        .or(tfPhone.textProperty().isEmpty())
                        .or(Bindings.isNull(bankCombo.valueProperty()))
                        .or(tfIban.textProperty().isEmpty())
        );

        okBtn.setStyle("""
        -fx-background-color: linear-gradient(to right,#22c55e,#84cc16);
        -fx-text-fill:#f9fafb;
        -fx-font-weight:bold;
        -fx-background-radius:999;
        -fx-padding:8 22;
        """);

        cancelBtn.setStyle("""
        -fx-background-color: transparent;
        -fx-text-fill:#e5e7eb;
        -fx-border-color:#4b5563;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:8 18;
        """);

        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(12);
        g.setPadding(new Insets(18));

        List<Label> labels = List.of(
                new Label("Username:"), new Label("Password:"), new Label("First name:"),
                new Label("Last name:"), new Label("Phone:"), new Label("Bank:"), new Label("IBAN (masked):")
        );
        for (Label l : labels) l.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:12;");

        int r = 0;
        g.addRow(r++, labels.get(0), tfUsername);
        g.addRow(r++, labels.get(1), pfPass);
        g.addRow(r++, labels.get(2), tfFirst);
        g.addRow(r++, labels.get(3), tfLast);
        g.addRow(r++, labels.get(4), tfPhone);
        g.addRow(r++, labels.get(5), bankCombo);
        g.addRow(r++, labels.get(6), tfIban);

        dp.setContent(g);

        Optional<ButtonType> res = dlg.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            String username = tfUsername.getText().trim();
            String pass     = pfPass.getText();
            String first    = tfFirst.getText().trim();
            String last     = tfLast.getText().trim();
            String full     = (first + " " + last).trim();
            String phone    = tfPhone.getText().trim();
            String bank     = bankCombo.getValue() == null ? "" : bankCombo.getValue();
            String iban     = tfIban.getText().trim();

            boolean ok = doSignup(username, pass, full, phone, bank, iban);
            if (ok) {
                Stage st = (Stage) owner.getScene().getWindow();
                st.setScene(userScene);
            }
        }
    }

    private boolean doLogin(String loginId, String p) {
        if (loginId == null || loginId.isBlank() || p == null || p.isBlank()) {
            alert(Alert.AlertType.ERROR, "Please enter identifier and password.");
            return false;
        }

        String norm = loginId.trim();
        AccountEntity acc = null;

        if (norm.contains("#")) {
            String[] parts = norm.split("#", 2);
            String user = parts[0].trim();
            String tag  = (parts.length > 1 ? parts[1].trim() : "");
            acc = accRepo.findByUsernameTag(user, tag);
        }

        else if (norm.startsWith("+") || norm.matches("\\d{8,}")) {
            User u = userRepo.findByPhone(norm);
            if (u != null) {
                acc = accRepo.findByUserId(u.getId());
            }
        }

        else {
            List<AccountEntity> list = accRepo.findAllByUsername(norm);
            if (list != null && list.size() == 1) {
                acc = list.get(0);
            } else if (list != null && list.size() > 1) {
                alert(Alert.AlertType.ERROR, "Multiple accounts found. Use username#tag.");
                return false;
            } else {
                acc = null;
            }
        }

        if (acc == null) {
            alert(Alert.AlertType.ERROR, "Account not found.");
            return false;
        }

        if (!Objects.equals(acc.getPassword(), p)) {
            alert(Alert.AlertType.ERROR, "Wrong password.");
            return false;
        }

        if ("ADMIN".equalsIgnoreCase(acc.getRole())) {
            currentRole.set("ADMIN");
            currentUser.set(null);
            toast("Welcome admin#" + acc.getTag4());
            return true;
        }

        String uid = acc.getUserId();
        if (uid == null || uid.isBlank()) {
            alert(Alert.AlertType.ERROR, "Corrupted account (missing userId).");
            return false;
        }

        User me = userRepo.findById(uid);
        if (me == null) {
            alert(Alert.AlertType.ERROR, "User not found for this account.");
            return false;
        }

        currentRole.set("USER");
        currentUser.set(me);
        toast("Welcome " + acc.getUsername() + "#" + acc.getTag4());
        return true;
    }


    private boolean doSignup(String username, String pass,
                             String full, String phone, String bank, String iban) {
        try {
            com.peerpay.util.Validators.requireNotBlank(username, "Username required.");
            com.peerpay.util.Validators.requireNotBlank(pass, "Password required.");
            com.peerpay.util.Validators.requireNotBlank(full, "Full name required.");
            com.peerpay.util.Validators.requirePhone(phone);
            com.peerpay.util.Validators.requireNotBlank(bank, "Bank required.");
            com.peerpay.util.Validators.requireIbanMasked(iban);
        } catch (IllegalArgumentException ex) {
            alert(Alert.AlertType.ERROR, ex.getMessage());
            return false;
        }

        User u = new User(full, phone, iban, bank);
        String tag = randomTag4DbSafe(username);
        u.setUsername(username);
        u.setTag4(tag);

        try {

            u.validate();
        } catch (ValidationException ex) {
            alert(Alert.AlertType.ERROR, ex.getMessage());
            return false;
        }

        try {

            userRepo.save(u);

            users.add(u);

            AccountEntity ae = new AccountEntity();
            ae.setUsername(username);
            ae.setPassword(pass);
            ae.setRole("USER");
            ae.setUserId(u.getId());
            ae.setTag4(tag);
            accRepo.save(ae);

        } catch (Exception ex) {
            alert(Alert.AlertType.ERROR, "DB save failed: " + ex.getMessage());
            return false;
        }



        currentRole.set("USER");
        currentUser.set(u);
        toast("Account created: " + username + "#" + tag);
        return true;
    }

    private Scene buildAdminScene() {
        Button logout = new Button("Log out");
        logout.setStyle("-fx-background-color: transparent; -fx-text-fill:#e5e7eb;" +
                "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");
        logout.setOnAction(e -> {
            currentRole.set(null);
            currentUser.set(null);
            ((Stage) logout.getScene().getWindow()).setScene(loginScene);
        });

        Label lbl = new Label("Admin dashboard");
        lbl.setFont(Font.font("", FontWeight.BOLD, 16));
        lbl.setStyle("-fx-text-fill:#e5e7eb;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox header = new HBox(10, lbl, sp, logout);
        header.setPadding(new Insets(10));
        header.setStyle("-fx-background-color:#020617;");

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setStyle("-fx-background-color:#020617;");

        Tab tUsers = new Tab("Users");
        Tab tAcc   = new Tab("Accounts / Roles");
        Tab tObl   = new Tab("Obligations");
        Tab tSql   = new Tab("SQL Console");

        tUsers.setContent(buildUsersPaneAdmin());
        tAcc.setContent(buildAccountsPaneAdmin());
        tObl.setContent(buildObligationsPaneAdmin());
        tSql.setContent(buildSqlConsolePaneAdmin());

        tabs.getTabs().addAll(tUsers, tAcc, tObl, tSql);

        VBox root = new VBox(header, tabs);
        root.setPadding(new Insets(0));
        root.setStyle("-fx-background-color:#020617;");
        Scene sc = new Scene(root, 1120, 760);
        try {
            sc.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/peerpay.css")).toExternalForm());
        } catch (Exception ignore) {}
        return sc;
    }

    private Pane buildUsersPaneAdmin() {
        TableView<User> table = new TableView<>(users);
        table.getStyleClass().add("pp-sql-table");

        TableColumn<User, String> cHandle = new TableColumn<>("Handle");
        cHandle.setCellValueFactory(cd -> new SimpleStringProperty(handle(cd.getValue().getId())));
        cHandle.setPrefWidth(220);

        TableColumn<User, String> cName = new TableColumn<>("Full name");
        cName.setCellValueFactory(new PropertyValueFactory<>("name"));
        cName.setPrefWidth(240);

        TableColumn<User, String> cPhone = new TableColumn<>("Phone");
        cPhone.setCellValueFactory(new PropertyValueFactory<>("phone"));
        cPhone.setPrefWidth(160);

        TableColumn<User, String> cBank = new TableColumn<>("Bank");
        cBank.setCellValueFactory(new PropertyValueFactory<>("bank"));
        cBank.setPrefWidth(100);

        TableColumn<User, Double> cScore = new TableColumn<>("Score");
        cScore.setCellValueFactory(new PropertyValueFactory<>("reliabilityScore"));
        cScore.setPrefWidth(90);

        table.getColumns().addAll(cHandle, cName, cPhone, cBank, cScore);
        table.setPrefHeight(520);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setStyle("-fx-background-color: transparent; -fx-control-inner-background:#020617;" +
                "-fx-text-fill:#e5e7eb;");

        Button bAdd  = new Button("Add User");
        Button bDel  = new Button("Delete");
        Button bSave = new Button("Save JSON");
        Button bLoad = new Button("Load JSON");
        Button bDemo = new Button("Load Demo");

        bSave.setVisible(false);
        bSave.setManaged(false);

        bLoad.setVisible(false);
        bLoad.setManaged(false);

        bDemo.setVisible(false);
        bDemo.setManaged(false);

        Button bRefreshDb = new Button("Refresh DB");
        bRefreshDb.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");

        bRefreshDb.setOnAction(e -> {
            try {
                users.setAll(userRepo.findAll());
                toast("Users refreshed from DB");
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "DB refresh failed: " + ex.getMessage());
            }
        });

        for (Button b : List.of(bAdd, bDel, bSave, bLoad, bDemo)) {
            b.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                    "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");
        }

        bAdd.setOnAction(e -> addUserDialog());

        bDel.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        bDel.setOnAction(e -> {
            User sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            var ok = new Alert(Alert.AlertType.CONFIRMATION,
                    "Delete '" + handle(sel.getId()) + "' and related obligations?",
                    ButtonType.OK, ButtonType.CANCEL)
                    .showAndWait().orElse(ButtonType.CANCEL);
            if (ok != ButtonType.OK) return;
            obligations.removeIf(o ->
                    sel.getId().equals(o.getFromUserId()) || sel.getId().equals(o.getToUserId()));
            users.remove(sel);
            snapshot.users.removeIf(u -> u.getId().equals(sel.getId()));
            snapshot.obligations.removeIf(o ->
                    sel.getId().equals(o.getFromUserId()) || sel.getId().equals(o.getToUserId()));

            toast("User deleted");
        });

        bSave.setOnAction(e -> {
            try {
                Files.createDirectories(Path.of(cfg.dataDir));
                saveWithBackupAllFormats();
                toast("Saved");
            } catch (IOException | StorageException ex) {
                alert(Alert.AlertType.ERROR, "Save error: " + ex.getMessage());
            }
        });


        bLoad.setOnAction(e -> {
            try {
                if (Files.exists(dataJson())) {
                    loadSnapshot(dataJson());
                    toast("Loaded");
                } else {
                    alert(Alert.AlertType.WARNING, "No file at " + dataJson());
                }
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "Load error: " + ex.getMessage());
            }
        });
/*
        bDemo.setOnAction(e -> {
            snapshot = demoData();
            pushSnapshot();
            toast("Demo loaded");
        });
*/
        HBox top = new HBox(8, bRefreshDb, bAdd, bDel);
        top.setPadding(new Insets(10));
        top.setStyle("-fx-background-color:#020617;");

        VBox pane = new VBox(8, top, table);
        pane.setPadding(new Insets(4));
        pane.setStyle("-fx-background-color:#020617;");
        return pane;
    }

    private Pane buildAccountsPaneAdmin() {

        ObservableList<AccountEntity> accounts = FXCollections.observableArrayList();
        try {
            accounts.setAll(accRepo.findAll());
        } catch (Exception ex) {
            alert(Alert.AlertType.ERROR, "Failed to load accounts: " + ex.getMessage());
        }

        TableView<AccountEntity> table = new TableView<>(accounts);
        table.getStyleClass().add("pp-sql-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setStyle("-fx-background-color: transparent; -fx-control-inner-background:#020617;" +
                "-fx-text-fill:#e5e7eb;");

        TableColumn<AccountEntity, String> cUser = new TableColumn<>("Username");
        cUser.setCellValueFactory(new PropertyValueFactory<>("username"));

        TableColumn<AccountEntity, String> cTag = new TableColumn<>("Tag");
        cTag.setCellValueFactory(new PropertyValueFactory<>("tag4"));

        TableColumn<AccountEntity, String> cRole = new TableColumn<>("Role");
        cRole.setCellValueFactory(new PropertyValueFactory<>("role"));

        TableColumn<AccountEntity, String> cUserId = new TableColumn<>("UserId");
        cUserId.setCellValueFactory(new PropertyValueFactory<>("userId"));

        table.getColumns().addAll(cUser, cTag, cRole, cUserId);
        table.setPrefHeight(520);

        Button bRefresh = new Button("Refresh DB");
        bRefresh.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");
        bRefresh.setOnAction(e -> {
            try {
                accounts.setAll(accRepo.findAll());
                toast("Accounts refreshed");
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "Refresh failed: " + ex.getMessage());
            }
        });

        ComboBox<String> cbRole = new ComboBox<>();
        cbRole.getItems().addAll("USER", "ADMIN");
        cbRole.setValue("USER");

        Button bSetRole = new Button("Set Role");
        bSetRole.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");
        bSetRole.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        bSetRole.setOnAction(e -> {
            AccountEntity sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;

            String currentRole = sel.getRole();
            String newRole = cbRole.getValue();

            boolean isProtectedAdmin = "admin".equalsIgnoreCase(sel.getUsername());
            if (isProtectedAdmin && "ADMIN".equals(currentRole) && "USER".equals(newRole)) {
                alert(Alert.AlertType.WARNING,
                        "The built-in 'admin' account cannot be downgraded to USER.");
                return;
            }

            if (currentRole.equals(newRole)) {
                toast("Role already set.");
                return;
            }

            sel.setRole(newRole);
            try {
                accRepo.save(sel);
                table.refresh();
                toast("Role updated: " + sel.getUsername() + "#" + sel.getTag4()
                        + " → " + newRole);
            } catch (IllegalArgumentException ex) {
                alert(Alert.AlertType.WARNING, ex.getMessage());
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR,
                        "Role update failed: " + ex.getMessage());
            }

        });


        HBox top = new HBox(10, bRefresh, new Label("New role:"), cbRole, bSetRole);
        top.setPadding(new Insets(10));
        top.setAlignment(Pos.CENTER_LEFT);
        top.setStyle("-fx-background-color:#020617;");

        Label hint = new Label("Select an account and change role to ADMIN/USER (saved in DB).");
        hint.setStyle("-fx-text-fill:#9ca3af; -fx-padding:6 10 6 10;");

        VBox pane = new VBox(8, top, hint, table);
        pane.setPadding(new Insets(4));
        pane.setStyle("-fx-background-color:#020617;");
        return pane;
    }

    private void addUserDialog() {
        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Add User");
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dlg.getDialogPane().setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;");

        TextField tfName = new TextField();
        tfName.setPromptText("Full name");
        TextField tfPhone = new TextField();
        tfPhone.setPromptText("Phone (+407...)");
        tfPhone.setTextFormatter(phoneFormatter());
        TextField tfBank = new TextField();
        tfBank.setPromptText("Bank");
        TextField tfIban = new TextField();
        tfIban.setPromptText("IBAN (masked)");
        tfIban.setTextFormatter(ibanMaskedFormatter());

        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.setPadding(new Insets(10));
        g.addRow(0, new Label("Full name:"), tfName);
        g.addRow(1, new Label("Phone:"), tfPhone);
        g.addRow(2, new Label("Bank:"), tfBank);
        g.addRow(3, new Label("IBAN:"), tfIban);

        dlg.getDialogPane().setContent(g);

        dlg.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                String name = tfName.getText().trim();
                String phone = tfPhone.getText().trim();
                String bank = tfBank.getText().trim();
                String iban = tfIban.getText().trim();

                try {
                    com.peerpay.util.Validators.requireNotBlank(name, "Name required.");
                    com.peerpay.util.Validators.requirePhone(phone);
                    com.peerpay.util.Validators.requireNotBlank(bank, "Bank required.");
                    com.peerpay.util.Validators.requireIbanMasked(iban);
                } catch (IllegalArgumentException ex) {
                    alert(Alert.AlertType.ERROR, ex.getMessage());
                    return null;
                }

                boolean phoneUsed = users.stream().anyMatch(u -> phone.equals(u.getPhone()));
                if (phoneUsed) {
                    alert(Alert.AlertType.ERROR, "Phone number already used by another user.");
                    return null;
                }

                boolean ibanUsed = users.stream().anyMatch(u -> iban.equals(u.getIbanMasked()));
                if (ibanUsed) {
                    alert(Alert.AlertType.ERROR, "IBAN already used by another user.");
                    return null;
                }

                User u = new User(name, phone, iban, bank);
                users.add(u);
                snapshot.users.add(u);

                try {
                    userRepo.save(u);
                } catch (Exception ex) {
                    alert(Alert.AlertType.ERROR, "DB save failed: " + ex.getMessage());
                    return null;
                }

                toast("User added");
            }
            return null;
        });


        dlg.showAndWait();
    }

    private Pane buildObligationsPaneAdmin() {
        TableView<Obligation> table = obligationsTable(obligations);
        table.getStyleClass().add("pp-sql-table");

        Button bAccept = new Button("Accept");
        Button bDecline = new Button("Decline");
        Button bPaid = new Button("Mark Paid");
        Button bRefresh = new Button("Refresh Overdue");

        Button bRefreshDb = new Button("Refresh DB");
        bRefreshDb.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");

        bRefreshDb.setOnAction(e -> {
            try {
                obligations.setAll(oblRepo.findAll());
                toast("Obligations refreshed from DB");
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "DB refresh failed: " + ex.getMessage());
            }
        });

        for (Button b : List.of(bAccept, bDecline, bPaid, bRefresh)) {
            b.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                    "-fx-border-color:#4b5563; -fx-border-radius:999; -fx-background-radius:999;");
        }

        bAccept.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        bDecline.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        bPaid.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        bAccept.setOnAction(e -> {
            var o = table.getSelectionModel().getSelectedItem();
            if (o != null && o.getStatus() == ObligationStatus.PENDING) {
                o.setStatus(ObligationStatus.ACTIVE);
                table.refresh();
            }
        });
        bDecline.setOnAction(e -> {
            var o = table.getSelectionModel().getSelectedItem();
            if (o != null && (o.getStatus() == ObligationStatus.PENDING
                    || o.getStatus() == ObligationStatus.ACTIVE)) {
                o.setStatus(ObligationStatus.DECLINED);
                table.refresh();
            }
        });
        bPaid.setOnAction(e -> {
            var o = table.getSelectionModel().getSelectedItem();
            if (o != null && (o.getStatus() == ObligationStatus.ACTIVE
                    || o.getStatus() == ObligationStatus.OVERDUE)) {
                o.setStatus(ObligationStatus.PAID);
                var payer = userIndex().get(o.getFromUserId());
                if (payer != null) payer.bumpScore(1.0);
                table.refresh();
            }
        });
        bRefresh.setOnAction(e -> {
            recomputeOverdues();
            table.refresh();
        });

        HBox top = new HBox(8, bRefreshDb, bAccept, bDecline, bPaid, bRefresh);
        top.setPadding(new Insets(10));
        top.setStyle("-fx-background-color:#020617;");

        VBox pane = new VBox(8, top, table);
        pane.setPadding(new Insets(4));
        pane.setStyle("-fx-background-color:#020617;");
        return pane;
    }

    private Pane buildSqlConsolePaneAdmin() {
        TextArea sqlArea = new TextArea();
        sqlArea.setPromptText("Scrie SQL aici (ex: SELECT * FROM users;)");
        sqlArea.setPrefRowCount(8);
        sqlArea.setWrapText(false);
        sqlArea.setStyle(sqlArea.getStyle() + "-fx-padding: 10;");
        sqlArea.setStyle("""
    -fx-background-color: #0b1220;
    -fx-control-inner-background: #0b1220;

    -fx-background-radius: 0;
    -fx-border-radius: 0;

    -fx-border-color: #1f2937;
    -fx-border-width: 1;

    -fx-text-fill: #e5e7eb;
    -fx-font-family: Consolas;
    -fx-font-size: 13;
""");

        sqlArea.setStyle("""
    -fx-background-color: #0b1220;
    -fx-control-inner-background: #0b1220;

    -fx-background-radius: 0;
    -fx-border-radius: 0;

    -fx-border-color: #1f2937;
    -fx-border-width: 1;

    -fx-text-fill: #e5e7eb;
    -fx-font-family: Consolas;
    -fx-font-size: 13;
""");

        sqlArea.lookupAll(".content").forEach(n ->
                n.setStyle("-fx-background-color: #0b1220;")
        );
        sqlArea.lookupAll(".viewport").forEach(n ->
                n.setStyle("-fx-background-color: #0b1220;")
        );

        Button runBtn = new Button("Run");
        runBtn.setStyle("""
    -fx-background-color: linear-gradient(to bottom,#4f46e5,#7c3aed);
    -fx-text-fill: white;
    -fx-font-weight: bold;
    -fx-background-radius: 999;
    -fx-padding: 8 16;
""");

        Label status = new Label();
        status.setStyle("-fx-text-fill:#e5e7eb;");

        TableView<ObservableList<String>> table = new TableView<>();
        table.getStyleClass().add("pp-sql-table");

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        table.setFixedCellSize(28);
        table.setTableMenuButtonVisible(false);

        table.getStyleClass().add("pp-sql-table");
        table.setFixedCellSize(28);

        table.setStyle("""
    -fx-background-color: #0b1220;
    -fx-control-inner-background: #0b1220;
    -fx-table-cell-border-color: rgba(255,255,255,0.06);
""");

        table.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            Platform.runLater(() -> {

                Node bg = table.lookup(".column-header-background");
                if (bg != null) {
                    bg.setStyle("-fx-background-color: #e5e7eb;");
                }

                table.lookupAll(".column-header").forEach(n ->
                        n.setStyle("-fx-background-color: #e5e7eb; -fx-border-color: #cbd5e1;")
                );

                table.lookupAll(".column-header .label").forEach(n ->
                        n.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: bold;")
                );

                table.lookupAll(".filler").forEach(n ->
                        n.setStyle("-fx-background-color: #e5e7eb;")
                );
            });
        });

        table.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(ObservableList<String> item, boolean empty) {
                super.updateItem(item, empty);
                setStyle(empty ? "" : "-fx-text-fill:#e5e7eb; -fx-background-color:#0b1220;");
            }
        });

        runBtn.setOnAction(e -> {
            String sql = sqlArea.getText();

            try {

                com.peerpay.util.Validators.requireSqlSafe(sql);

                runSqlViaSocket(sql, table, status);

            } catch (IllegalArgumentException ex) {
                status.setText("❌ " + ex.getMessage());

            } catch (Exception ex) {
                status.setText("❌ " + ex.getMessage());
            }
        });


        sqlArea.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.isControlDown() && ev.getCode() == KeyCode.ENTER) {
                runBtn.fire();
                ev.consume();
            }
        });

        HBox top = new HBox(10, runBtn, status);
        top.setPadding(new Insets(10));
        top.setAlignment(Pos.CENTER_LEFT);
        top.setStyle("-fx-background-color:#020617;");

        VBox editorBox = new VBox(10, sqlArea, top);
        editorBox.setPadding(new Insets(10));
        VBox.setVgrow(sqlArea, Priority.ALWAYS);

        BorderPane resultsBox = new BorderPane(table);
        resultsBox.setPadding(new Insets(10));

        SplitPane split = new SplitPane(editorBox, resultsBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.35);

        split.setStyle("-fx-background-color:#020617;");

        resultsBox.setStyle("-fx-background-color:#020617;");

        editorBox.setStyle("-fx-background-color:#020617;");

        BorderPane root = new BorderPane(split);
        root.setStyle("-fx-background-color:#020617;");

        Platform.runLater(() -> {
            split.lookupAll(".split-pane-divider").forEach(d ->
                    d.setStyle("-fx-background-color:#020617;")
            );
        });

        return root;
    }
    private void runSqlViaSocket(String sql,
                                 TableView<ObservableList<String>> table,
                                 Label status) {

        new Thread(() -> {
            try {
                var client = new com.peerpay.net.SqlClient("127.0.0.1", 5555);
                var resp = client.send(sql);

                Platform.runLater(() -> {
                    table.getColumns().clear();
                    table.getItems().clear();

                    if (!resp.ok) {
                        status.setText("❌ " + resp.message);
                        return;
                    }

                    if ("SELECT".equalsIgnoreCase(resp.type)) {
                        for (int i = 0; i < resp.header.size(); i++) {
                            final int idx = i;
                            TableColumn<ObservableList<String>, String> col =
                                    new TableColumn<>(prettifyHeader(resp.header.get(i)));

                            col.setMinWidth(140);
                            col.setPrefWidth(180);
                            col.setCellValueFactory(data ->
                                    new SimpleStringProperty(idx < data.getValue().size()
                                            ? data.getValue().get(idx) : "")
                            );
                            table.getColumns().add(col);
                        }
                        for (var r : resp.rows) {
                            table.getItems().add(FXCollections.observableArrayList(r));
                        }

                        status.setText("✅ " + resp.message);
                    } else {
                        status.setText("✅ " + resp.message);
                    }
                });

            } catch (Exception ex) {
                Platform.runLater(() -> status.setText("❌ " + ex.getMessage()));
            }
        }, "SqlConsoleSocketRun").start();
    }

    private String prettifyHeader(String raw) {
        if (raw == null) return "";

        String s = raw.replace("`", "").replace("\"", "").trim();
        s = s.replaceAll("([a-z])([A-Z])", "$1 $2");
        s = s.replace("_", " ");
        s = s.replaceAll("\\s+", " ").trim();

        StringBuilder out = new StringBuilder();
        for (String w : s.split(" ")) {
            if (w.isEmpty()) continue;
            out.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) out.append(w.substring(1).toLowerCase());
            out.append(" ");
        }
        return out.toString().trim();
    }

    private void runSqlIntoTable(String sql,
                                 TableView<ObservableList<String>> table,
                                 Label status) throws SQLException {

        table.getColumns().clear();
        table.getItems().clear();

        try (Connection conn = Jpa.jdbc(cfg);
             Statement st = conn.createStatement()) {

            String trimmed = sql.trim().toLowerCase(Locale.ROOT);

            if (trimmed.startsWith("select") || trimmed.startsWith("show") || trimmed.startsWith("describe")) {
                try (ResultSet rs = st.executeQuery(sql)) {
                    populateDynamicTable(rs, table);
                    status.setText("✅ OK (SELECT) - rows: " + table.getItems().size());
                }
            } else {
                int rows = st.executeUpdate(sql);
                status.setText("✅ OK (UPDATE/INSERT/DELETE) - rows affected: " + rows);
            }
        }
    }

    private void populateDynamicTable(ResultSet rs,
                                      TableView<ObservableList<String>> table) throws SQLException {

        ResultSetMetaData meta = rs.getMetaData();
        int colCount = meta.getColumnCount();

        for (int i = 1; i <= colCount; i++) {
            final int idx = i - 1;
            String colName = meta.getColumnLabel(i);

            TableColumn<ObservableList<String>, String> col = new TableColumn<>(colName);
            col.setMinWidth(140);
            col.setPrefWidth(180);
            col.setCellValueFactory(data -> new SimpleStringProperty(
                    idx < data.getValue().size() ? data.getValue().get(idx) : ""
            ));
            table.getColumns().add(col);

        }

        while (rs.next()) {
            ObservableList<String> row = FXCollections.observableArrayList();
            for (int i = 1; i <= colCount; i++) {
                row.add(String.valueOf(rs.getObject(i)));
            }
            table.getItems().add(row);
        }
    }

    private Scene buildUserScene() {

        Label who = new Label();
        who.textProperty().bind(Bindings.createStringBinding(
                () -> {
                    User u = currentUser.get();
                    return "Signed in as " + (u == null ? "-" : handle(u.getId()));
                },
                currentUser));
        who.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:13;");

        Label title = new Label("PeerPay");
        title.setStyle("-fx-text-fill:#f9fafb; -fx-font-size:22; -fx-font-weight:bold;");

        HBox leftHead = new HBox(10, title, who);
        leftHead.setAlignment(Pos.CENTER_LEFT);

        Button refresh = new Button("Refresh");
        refresh.setStyle("""
            -fx-background-color: transparent;
            -fx-text-fill:#e5e7eb;
            -fx-border-color:rgba(148,163,184,0.7);
            -fx-border-radius:999;
            -fx-background-radius:999;
            -fx-padding:6 18;
            """);
        refresh.setOnAction(e -> {
            try {
                users.setAll(userRepo.findAll());
                obligations.setAll(oblRepo.findAll());
                toast("Refreshed from database");
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "Refresh failed: " + ex.getMessage());
            }

        });

        Button logout = new Button("Log out");
        logout.setStyle("""
            -fx-background-color:linear-gradient(to right,#4f46e5,#7c3aed);
            -fx-text-fill:#f9fafb;
            -fx-font-weight:bold;
            -fx-background-radius:999;
            -fx-padding:6 20;
            """);
        logout.setOnAction(e -> {
            currentRole.set(null);
            currentUser.set(null);
            ((Stage) logout.getScene().getWindow()).setScene(loginScene);
        });

        HBox rightHead = new HBox(10, refresh, logout);
        rightHead.setAlignment(Pos.CENTER_RIGHT);

        Region spacerTop = new Region();
        HBox.setHgrow(spacerTop, Priority.ALWAYS);

        HBox header = new HBox(24, leftHead, spacerTop, rightHead);
        header.setPadding(new Insets(20, 26, 10, 26));
        header.setStyle("-fx-background-color: transparent;");

        Label logoCircle = new Label("P");
        logoCircle.setMinSize(46, 46);
        logoCircle.setAlignment(Pos.CENTER);
        logoCircle.setStyle("""
            -fx-background-color:linear-gradient(to bottom,#4f46e5,#7c3aed);
            -fx-background-radius:999;
            -fx-text-fill:#f9fafb;
            -fx-font-weight:bold;
            -fx-font-size:18;
            """);

        ToggleButton bCalendar = new ToggleButton("\uD83D\uDCC5");
        ToggleButton bNewTx    = new ToggleButton("+");
        ToggleButton bHistory  = new ToggleButton("\uD83D\uDCB3");
        ToggleButton bFriends  = new ToggleButton("\uD83D\uDC65");
        ToggleButton bProfile  = new ToggleButton("\u2699");

        ToggleGroup menu = new ToggleGroup();
        List<ToggleButton> navButtons = List.of(bCalendar, bNewTx, bHistory, bFriends, bProfile);
        for (ToggleButton tb : navButtons) {
            tb.setToggleGroup(menu);
            tb.setMinSize(44, 44);
            tb.setMaxSize(44, 44);
            tb.setStyle("""
                -fx-background-color:rgba(15,23,42,0.8);
                -fx-text-fill:#9ca3af;
                -fx-background-radius:999;
                -fx-border-radius:999;
                -fx-border-color:transparent;
                -fx-font-size:16;
                """);

            tb.selectedProperty().addListener((obs, was, isSel) -> {
                if (isSel) {
                    tb.setStyle("""
                        -fx-background-color:linear-gradient(to bottom,#6366f1,#a855f7);
                        -fx-text-fill:#f9fafb;
                        -fx-background-radius:999;
                        -fx-border-radius:999;
                        -fx-border-color:transparent;
                        -fx-font-size:16;
                        """);
                } else {
                    tb.setStyle("""
                        -fx-background-color:rgba(15,23,42,0.85);
                        -fx-text-fill:#9ca3af;
                        -fx-background-radius:999;
                        -fx-border-radius:999;
                        -fx-border-color:transparent;
                        -fx-font-size:16;
                        """);
                }
            });
        }
        bCalendar.setSelected(true);

        VBox sidebarButtons = new VBox(16, bCalendar, bNewTx, bHistory, bFriends, bProfile);
        sidebarButtons.setAlignment(Pos.TOP_CENTER);

        VBox sidebar = new VBox(24, logoCircle, sidebarButtons);
        sidebar.setAlignment(Pos.TOP_CENTER);
        sidebar.setPadding(new Insets(26, 10, 26, 26));
        sidebar.setStyle("""
            -fx-background-color:rgba(15,23,42,0.96);
            -fx-background-radius:28;
            """);
        sidebar.setPrefWidth(88);

        Pane paneCalendar = buildCalendarPane();
        Pane paneNewTx    = buildNewTransactionPane();
        Pane paneHistory  = buildTransactionsPane();
        Pane paneFriends  = buildFriendsPane();
        Pane paneProfile  = buildProfilePane();

        StackPane contentStack = new StackPane(paneCalendar, paneNewTx, paneHistory, paneFriends, paneProfile);
        paneNewTx.setVisible(false);
        paneHistory.setVisible(false);
        paneFriends.setVisible(false);
        paneProfile.setVisible(false);

        StackPane mainCard = new StackPane(contentStack);
        mainCard.setPadding(new Insets(24));
        mainCard.setStyle("""
            -fx-background-color:rgba(15,23,42,0.95);
            -fx-background-radius:32;
            -fx-border-radius:32;
            -fx-border-color:rgba(148,163,184,0.25);
            -fx-effect:dropshadow(gaussian, rgba(15,23,42,0.75), 40, 0.8, 0, 18);
            """);

        Group scaledGroup = new Group(mainCard);

        StackPane centerWrapper = new StackPane(scaledGroup);
        centerWrapper.setPadding(new Insets(0, 14, 14, 10));

        bCalendar.setOnAction(e -> {
            paneCalendar.setVisible(true);
            paneNewTx.setVisible(false);
            paneHistory.setVisible(false);
            paneFriends.setVisible(false);
            paneProfile.setVisible(false);
        });

        bNewTx.setOnAction(e -> {
            paneCalendar.setVisible(false);
            paneNewTx.setVisible(true);
            paneHistory.setVisible(false);
            paneFriends.setVisible(false);
            paneProfile.setVisible(false);
        });

        bHistory.setOnAction(e -> {
            paneCalendar.setVisible(false);
            paneNewTx.setVisible(false);
            paneHistory.setVisible(true);
            paneFriends.setVisible(false);
            paneProfile.setVisible(false);
        });

        bFriends.setOnAction(e -> {
            paneCalendar.setVisible(false);
            paneNewTx.setVisible(false);
            paneHistory.setVisible(false);
            paneFriends.setVisible(true);
            paneProfile.setVisible(false);
        });

        bProfile.setOnAction(e -> {
            paneCalendar.setVisible(false);
            paneNewTx.setVisible(false);
            paneHistory.setVisible(false);
            paneFriends.setVisible(false);
            paneProfile.setVisible(true);
        });

        BorderPane root = new BorderPane();
        root.setTop(header);
        root.setLeft(sidebar);

        root.setCenter(centerWrapper);

        ScrollPane scroll = new ScrollPane(centerWrapper);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPannable(true);

        scroll.setStyle("""
    -fx-background-color: transparent;
    -fx-background: transparent;
""");

        root.setCenter(scroll);

        root.setStyle("""
            -fx-background-color: linear-gradient(to bottom right,#020617,#0b1120,#1d1b4b);
            """);

        Scene sc = new Scene(root, 1280, 780);
        try {
            sc.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/peerpay.css")).toExternalForm());
        } catch (Exception ignore) {}
        return sc;
    }

    private Pane buildNotificationSidebar() {
        Label title = new Label("Activity");
        title.setFont(Font.font("", FontWeight.BOLD, 14));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("Latest requests & events");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        VBox header = new VBox(2, title, subtitle);

        FilteredList<Notification> myNotifs = new FilteredList<>(notifications);
        myNotifs.predicateProperty().bind(Bindings.createObjectBinding(() -> {
            User me = currentUser.get();
            if (me == null) return (Notification n) -> false;
            return (Notification n) -> Objects.equals(n.getUserId(), me.getId());
        }, currentUser));

        ListView<Notification> list = new ListView<>(myNotifs);

        list.setPrefWidth(260);
        list.setStyle(
                "-fx-background-color:transparent;" +
                        "-fx-control-inner-background:transparent;" +
                        "-fx-text-fill:#e5e7eb;"
        );
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Notification n, boolean empty) {
                super.updateItem(n, empty);
                if (empty || n == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label msg = new Label(n.getMessage());
                msg.setWrapText(true);
                msg.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:11;");

                Label type = new Label(
                        n.getType() == null ? "" : n.getType().name().replace('_', ' ')
                );
                type.setStyle("-fx-text-fill:#a5b4fc; -fx-font-size:10;");

                VBox box = new VBox(2, type, msg);
                box.setPadding(new Insets(8, 10, 8, 10));
                box.setStyle(
                        "-fx-background-color:rgba(15,23,42,0.85);" +
                                "-fx-background-radius:14;"
                );
                setGraphic(box);
            }
        });

        VBox wrap = new VBox(12, header, list);
        wrap.setPadding(new Insets(18, 16, 18, 16));
        wrap.setStyle(
                "-fx-background-color:rgba(15,23,42,0.96);" +
                        "-fx-background-radius:24;"
        );
        wrap.setPrefWidth(280);

        return wrap;
    }

    private Pane buildCalendarPane() {
        Label title = new Label("Calendar");
        title.setFont(Font.font("", FontWeight.BOLD, 20));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("See your obligations per day; select a date to filter.");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;");

        Button btnPrev = new Button("<");
        Button btnNext = new Button(">");
        for (Button b : List.of(btnPrev, btnNext)) {
            b.setStyle("-fx-background-color:transparent; -fx-text-fill:#e5e7eb; " +
                    "-fx-border-color:#1e293b; -fx-border-radius:999; -fx-background-radius:999;");
        }

        Label lblMonth = new Label();
        lblMonth.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:16; -fx-font-weight:bold;");

        ToggleButton tWeek  = new ToggleButton("Week");
        ToggleButton tMonth = new ToggleButton("Month");
        ToggleGroup tgView  = new ToggleGroup();
        for (ToggleButton tb : List.of(tWeek, tMonth)) {
            tb.setToggleGroup(tgView);
            tb.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                    "-fx-border-color:#1e293b; -fx-border-radius:999; -fx-background-radius:999;");
            tb.selectedProperty().addListener((o, was, isSel) -> {
                if (isSel) {
                    tb.setStyle("-fx-background-color:#f97316; -fx-text-fill:#020617;" +
                            "-fx-border-radius:999; -fx-background-radius:999;");
                } else {
                    tb.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                            "-fx-border-color:#1e293b; -fx-border-radius:999; -fx-background-radius:999;");
                }
            });
        }
        tMonth.setSelected(true);

        HBox nav = new HBox(12, btnPrev, lblMonth, btnNext);
        nav.setAlignment(Pos.CENTER_LEFT);

        HBox viewSwitch = new HBox(8, tWeek, tMonth);
        viewSwitch.setAlignment(Pos.CENTER_RIGHT);

        HBox navRow = new HBox(16, nav, viewSwitch);
        navRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(viewSwitch, Priority.ALWAYS);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);

        String[] dnames = {"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
        for (int i = 0; i < dnames.length; i++) {
            Label d = new Label(dnames[i]);
            d.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;");
            GridPane.setRowIndex(d, 0);
            GridPane.setColumnIndex(d, i);
            grid.getChildren().add(d);
        }

        ObjectProperty<java.time.YearMonth> currentMonth =
                new SimpleObjectProperty<>(java.time.YearMonth.from(calendarSelectedDate.get()));

        Label lblFromHandle = new Label("-");
        Label lblFromName   = new Label("-");
        Label lblFromPhone  = new Label("-");
        Label lblFromBank   = new Label("-");
        Label lblFromIban   = new Label("-");
        Label lblToHandle   = new Label("-");
        Label lblToName     = new Label("-");
        Label lblToPhone    = new Label("-");
        Label lblToBank     = new Label("-");
        Label lblToIban     = new Label("-");
        Label lblDesc       = new Label("-");
        Label lblAmount     = new Label("-");
        Label lblDue        = new Label("-");
        Label lblStatus     = new Label("-");

        for (Label l : List.of(
                lblFromHandle,lblFromName,lblFromPhone,lblFromBank,lblFromIban,
                lblToHandle,lblToName,lblToPhone,lblToBank,lblToIban,
                lblDesc,lblAmount,lblDue,lblStatus)) {
            l.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:12;");
        }

        GridPane detailsGrid = new GridPane();
        detailsGrid.setHgap(12);
        detailsGrid.setVgap(4);

        int r = 0;
        detailsGrid.add(new Label("From (handle):"), 0, r); detailsGrid.add(lblFromHandle, 1, r++);
        detailsGrid.add(new Label("From name:"),     0, r); detailsGrid.add(lblFromName,   1, r++);
        detailsGrid.add(new Label("From phone:"),    0, r); detailsGrid.add(lblFromPhone,  1, r++);
        detailsGrid.add(new Label("From bank:"),     0, r); detailsGrid.add(lblFromBank,   1, r++);
        detailsGrid.add(new Label("From IBAN:"),     0, r); detailsGrid.add(lblFromIban,   1, r++);

        detailsGrid.add(new Label("To (handle):"),   2, 0); detailsGrid.add(lblToHandle,  3, 0);
        detailsGrid.add(new Label("To name:"),       2, 1); detailsGrid.add(lblToName,    3, 1);
        detailsGrid.add(new Label("To phone:"),      2, 2); detailsGrid.add(lblToPhone,   3, 2);
        detailsGrid.add(new Label("To bank:"),       2, 3); detailsGrid.add(lblToBank,    3, 3);
        detailsGrid.add(new Label("To IBAN:"),       2, 4); detailsGrid.add(lblToIban,    3, 4);

        detailsGrid.add(new Label("Description:"),   0, r); detailsGrid.add(lblDesc,      1, r++);
        detailsGrid.add(new Label("Amount:"),        0, r); detailsGrid.add(lblAmount,    1, r++);
        detailsGrid.add(new Label("Due:"),           0, r); detailsGrid.add(lblDue,       1, r++);
        detailsGrid.add(new Label("Status:"),        0, r); detailsGrid.add(lblStatus,    1, r++);

        detailsGrid.getChildren().stream()
                .filter(n -> n instanceof Label && !((Label)n).getTextFill().equals(Color.valueOf("#e5e7eb")))
                .forEach(n -> n.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;"));

        VBox detailsCard = new VBox(8,
                new Label("Transaction details"),
                new Label("Select a transaction from the timeline or a day in the calendar to see details here."),
                detailsGrid
        );
        detailsCard.setPadding(new Insets(14));
        detailsCard.setStyle("-fx-background-color:#020617; -fx-background-radius:18; -fx-border-radius:18;" +
                "-fx-border-color:#111827;");
        ((Label)detailsCard.getChildren().get(0)).setStyle("-fx-text-fill:#e5e7eb; -fx-font-weight:bold;");
        ((Label)detailsCard.getChildren().get(1)).setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        VBox timelineBox = new VBox(10);
        timelineBox.setFillWidth(true);

        Label tlTitle = new Label("Timeline");
        tlTitle.setStyle("-fx-text-fill:#e5e7eb; -fx-font-weight:bold;");
        Label tlSub = new Label("Upcoming obligations (by nearest due date).");
        tlSub.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        VBox timelineCard = new VBox(10, tlTitle, tlSub, timelineBox);
        timelineCard.setPadding(new Insets(16));
        timelineCard.setStyle("-fx-background-color:#020617; -fx-background-radius:18; -fx-border-radius:18;" +
                "-fx-border-color:#111827;");
        timelineCard.setPrefWidth(460);

        selectedObligation.addListener((obs, old, o) -> {
            if (o == null) {
                for (Label l : List.of(lblFromHandle,lblFromName,lblFromPhone,lblFromBank,lblFromIban,
                        lblToHandle,lblToName,lblToPhone,lblToBank,lblToIban,
                        lblDesc,lblAmount,lblDue,lblStatus)) {
                    l.setText("-");
                }
                return;
            }
            Map<String,User> idx = userIndex();
            User from = idx.get(o.getFromUserId());
            User to   = idx.get(o.getToUserId());

            lblFromHandle.setText(from == null ? "-" : handle(from.getId()));
            lblFromName.setText(from == null ? "-" : Optional.ofNullable(from.getName()).orElse("-"));
            lblFromPhone.setText(from == null ? "-" : Optional.ofNullable(from.getPhone()).orElse("-"));
            lblFromBank.setText(from == null ? "-" : Optional.ofNullable(from.getBank()).orElse("-"));
            lblFromIban.setText(from == null ? "-" : Optional.ofNullable(from.getIbanMasked()).orElse("-"));

            lblToHandle.setText(to == null ? "-" : handle(to.getId()));
            lblToName.setText(to == null ? "-" : Optional.ofNullable(to.getName()).orElse("-"));
            lblToPhone.setText(to == null ? "-" : Optional.ofNullable(to.getPhone()).orElse("-"));
            lblToBank.setText(to == null ? "-" : Optional.ofNullable(to.getBank()).orElse("-"));
            lblToIban.setText(to == null ? "-" : Optional.ofNullable(to.getIbanMasked()).orElse("-"));

            lblDesc.setText(Optional.ofNullable(o.getDescription()).orElse("-"));
            lblAmount.setText(o.getAmount() == null ? "-" : o.getAmount().toPlainString());
            lblDue.setText(o.getDueAt() == null ? "-" : o.getDueAt().toString().replace('T',' '));
            lblStatus.setText(o.getStatus() == null ? "-" : o.getStatus().name());
        });

        final Runnable[] rebuildGrid = new Runnable[1];
        rebuildGrid[0] = () -> {
            grid.getChildren().removeIf(n -> GridPane.getRowIndex(n) != null && GridPane.getRowIndex(n) > 0);

            java.time.YearMonth ym = currentMonth.get();
            lblMonth.setText(ym.getMonth().name().substring(0,1).toUpperCase()
                    + ym.getMonth().name().substring(1).toLowerCase()
                    + " " + ym.getYear());

            java.time.LocalDate firstOfMonth = ym.atDay(1);
            int length = ym.lengthOfMonth();

            java.time.DayOfWeek firstDow = firstOfMonth.getDayOfWeek();
            int colIndex = switch (firstDow) {
                case MONDAY -> 0;
                case TUESDAY -> 1;
                case WEDNESDAY -> 2;
                case THURSDAY -> 3;
                case FRIDAY -> 4;
                case SATURDAY -> 5;
                case SUNDAY -> 6;
            };

            java.time.LocalDate selected = calendarSelectedDate.get();

            java.time.LocalDate weekStart = null;
            java.time.LocalDate weekEnd   = null;
            if (tWeek.isSelected()) {
                weekStart = selected.with(java.time.DayOfWeek.MONDAY);
                weekEnd   = weekStart.plusDays(6);
            }

            User me = currentUser.get();
            Set<java.time.LocalDate> datesWithObl = new HashSet<>();
            if (me != null) {
                for (Obligation o : obligations) {
                    if (o.getDueAt() == null) continue;
                    if (o.getStatus() == ObligationStatus.PAID || o.getStatus() == ObligationStatus.DECLINED)
                        continue;
                    if (!Objects.equals(o.getFromUserId(), me.getId())
                            && !Objects.equals(o.getToUserId(), me.getId()))
                        continue;
                    datesWithObl.add(o.getDueAt().toLocalDate());
                }
            }

            int row = 1;
            int col = colIndex;
            for (int day = 1; day <= length; day++) {
                java.time.LocalDate date = ym.atDay(day);

                Button b = new Button(String.valueOf(day));
                b.setMinSize(44, 44);
                b.setPrefSize(48, 48);
                b.setMaxSize(52, 52);

                b.setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                        "-fx-background-radius:16; -fx-border-radius:16; -fx-border-color:#1e293b;");

                boolean isSelected = date.equals(selected);
                if (isSelected) {
                    b.setStyle("-fx-background-color:#f97316; -fx-text-fill:#020617;" +
                            "-fx-background-radius:16; -fx-border-radius:16; -fx-border-color:#f97316;");
                }

                if (tWeek.isSelected() && (weekStart != null && weekEnd != null)
                        && (date.isBefore(weekStart) || date.isAfter(weekEnd))) {
                    b.setOpacity(0.25);
                } else {
                    b.setOpacity(1.0);
                }

                StackPane cell = new StackPane(b);
                cell.setPrefSize(56, 56);

                if (datesWithObl.contains(date)) {
                    Circle dot = new Circle(3, Color.web("#22c55e"));
                    StackPane.setAlignment(dot, Pos.BOTTOM_CENTER);
                    StackPane.setMargin(dot, new Insets(0, 0, 6, 0));
                    cell.getChildren().add(dot);
                }

                b.setOnAction(e -> {
                    calendarSelectedDate.set(date);
                    selectedObligation.set(null);
                    rebuildGrid[0].run();
                });

                GridPane.setRowIndex(cell, row);
                GridPane.setColumnIndex(cell, col);
                grid.getChildren().add(cell);

                col++;
                if (col > 6) {
                    col = 0;
                    row++;
                }
            }
        };

        Runnable rebuildTimeline = () -> {
            timelineBox.getChildren().clear();
            User me = currentUser.get();
            if (me == null) {
                Label empty = new Label("No upcoming transactions.");
                empty.setStyle("-fx-text-fill:#6b7280;");
                timelineBox.getChildren().add(empty);
                return;
            }

            java.util.List<Obligation> list = obligations.stream()
                    .filter(o -> o.getStatus() != ObligationStatus.PAID
                            && o.getStatus() != ObligationStatus.DECLINED)
                    .filter(o -> Objects.equals(o.getFromUserId(), me.getId())
                            || Objects.equals(o.getToUserId(), me.getId()))
                    .filter(o -> o.getDueAt() != null)
                    .sorted(Comparator.comparing(Obligation::getDueAt))
                    .collect(Collectors.toList());

            if (list.isEmpty()) {
                Label empty = new Label("No upcoming transactions.");
                empty.setStyle("-fx-text-fill:#6b7280;");
                timelineBox.getChildren().add(empty);
                return;
            }

            for (Obligation o : list) {
                VBox box = new VBox(4);
                box.setPadding(new Insets(10, 16, 10, 16));
                box.setStyle("-fx-background-radius:16; -fx-border-radius:16;" +
                        "-fx-background-color:linear-gradient(to right,#6366f1,#a855f7);");

                String time = o.getDueAt() == null ? "--:--"
                        : String.format("%02d:%02d", o.getDueAt().getHour(), o.getDueAt().getMinute());
                Label lTime = new Label(time);
                lTime.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:11;");

                Label lDesc = new Label(
                        (o.getDescription() == null || o.getDescription().isBlank())
                                ? "No description"
                                : o.getDescription());
                lDesc.setStyle("-fx-text-fill:#ffffff; -fx-font-size:13; -fx-font-weight:bold;");

                Label lParties = new Label(handle(o.getFromUserId()) + "  →  " + handle(o.getToUserId()));
                lParties.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:11;");

                Label lAmt = new Label(o.getAmount() == null ? "-" : o.getAmount().toPlainString());
                lAmt.setStyle("-fx-text-fill:#ffffff; -fx-font-size:14; -fx-font-weight:bold;");
                HBox spacer = new HBox();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox top = new HBox(lDesc, spacer, lAmt);

                box.getChildren().addAll(lTime, top, lParties);
                box.setOnMouseClicked(e -> selectedObligation.set(o));

                timelineBox.getChildren().add(box);
            }
        };

        btnPrev.setOnAction(e -> {
            currentMonth.set(currentMonth.get().minusMonths(1));
            rebuildGrid[0].run();
        });
        btnNext.setOnAction(e -> {
            currentMonth.set(currentMonth.get().plusMonths(1));
            rebuildGrid[0].run();
        });

        tWeek.setOnAction(e -> rebuildGrid[0].run());
        tMonth.setOnAction(e -> rebuildGrid[0].run());

        obligations.addListener((ListChangeListener<Obligation>) c -> rebuildTimeline.run());
        currentUser.addListener((obs, o, n) -> {
            calendarSelectedDate.set(java.time.LocalDate.now());
            currentMonth.set(java.time.YearMonth.from(calendarSelectedDate.get()));
            rebuildGrid[0].run();
            rebuildTimeline.run();
        });

        rebuildGrid[0].run();
        rebuildTimeline.run();

        VBox calendarCard = new VBox(12, navRow, grid);
        calendarCard.setPadding(new Insets(16));
        calendarCard.setStyle("-fx-background-color:#020617; -fx-background-radius:18; -fx-border-radius:18;" +
                "-fx-border-color:#111827;");
        calendarCard.setPrefWidth(520);

        HBox topRow = new HBox(24, calendarCard, timelineCard);
        HBox.setHgrow(timelineCard, Priority.ALWAYS);

        VBox root = new VBox(16, title, subtitle, topRow, detailsCard);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color:#020617; -fx-background-radius:24;");
        VBox.setVgrow(topRow, Priority.NEVER);

        return root;
    }

    private Pane buildNewTransactionPane() {
        Label title = new Label("Create shared expense");
        title.setFont(Font.font("", FontWeight.BOLD, 18));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("Select friends, set total amount and we’ll split it for you.");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        Label meLbl = new Label();
        meLbl.textProperty().bind(Bindings.createStringBinding(
                () -> "Buyer: " + (currentUser.get() == null ? "-" : handle(currentUser.get().getId())),
                currentUser));
        meLbl.setStyle("-fx-text-fill:#a5b4fc; -fx-font-size:12;");

        ListView<User> lvPeople = new ListView<>();
        lvPeople.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        lvPeople.setPrefHeight(180);
        lvPeople.setStyle(
                "-fx-background-color:rgba(15,23,42,0.9);" +
                        "-fx-control-inner-background:rgba(15,23,42,0.9);" +
                        "-fx-text-fill:#e5e7eb;"
        );

        Runnable refreshFriends = () -> {
            User me = currentUser.get();
            if (me == null) {
                lvPeople.setItems(FXCollections.observableArrayList());
                return;
            }
            var list = users.stream()
                    .filter(u -> me.getFriendIds().contains(u.getId()))
                    .sorted(Comparator.comparing(u -> handle(u.getId()).toLowerCase()))
                    .toList();
            lvPeople.setItems(FXCollections.observableArrayList(list));
            lvPeople.setCellFactory(v -> new ListCell<>() {
                @Override protected void updateItem(User item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? "" : handle(item.getId()) + " · " + item.getName());
                    setStyle("-fx-text-fill:#e5e7eb;");
                }
            });
        };
        currentUser.addListener((obs, o, n) -> refreshFriends.run());
        Platform.runLater(refreshFriends);
        users.addListener((ListChangeListener<User>) c -> refreshFriends.run());



        TextField tfAmount = new TextField();
        tfAmount.setPromptText("Total amount (e.g. 120.00)");
        tfAmount.setTextFormatter(moneyFormatter());
        tfAmount.setStyle(
                "-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                        "-fx-prompt-text-fill:#6b7280;" +
                        "-fx-border-color:#1e293b; -fx-border-radius:999; -fx-background-radius:999;"
        );

        TextField tfDesc = new TextField();
        tfDesc.setPromptText("Description (pizza, taxi, tickets…) ");
        tfDesc.setStyle(
                "-fx-background-color:#020617; -fx-text-fill:#e5e7eb;" +
                        "-fx-prompt-text-fill:#6b7280;" +
                        "-fx-border-color:#1e293b; -fx-border-radius:999; -fx-background-radius:999;"
        );

        ChoiceBox<String> cbDue = new ChoiceBox<>(FXCollections.observableArrayList(
                "5 hours", "1 day", "3 days"
        ));
        cbDue.getSelectionModel().select(1);
        cbDue.setStyle(
                "-fx-background-color:#020617;" +
                        "-fx-mark-color:#eab308;" +
                        "-fx-text-fill:#e5e7eb;" +
                        "-fx-border-color:#1e293b;" +
                        "-fx-border-radius:999; -fx-background-radius:999;"
        );

        Button btnSend = new Button("Send split requests");
        btnSend.setDefaultButton(true);
        btnSend.setStyle(
                "-fx-background-color: linear-gradient(to right,#6366f1,#ec4899);" +
                        "-fx-text-fill:white; -fx-font-weight:bold;" +
                        "-fx-background-radius:999; -fx-padding:10 26;"
        );

        btnSend.setOnAction(e -> {
            User buyer = currentUser.get();
            List<User> group = new ArrayList<>(lvPeople.getSelectionModel().getSelectedItems());
            if (buyer == null || group.isEmpty()) {
                alert(Alert.AlertType.ERROR, "Pick at least one beneficiary.");
                return;
            }

            try {
                com.peerpay.util.Validators.requireAmount(tfAmount.getText());
            } catch (IllegalArgumentException ex) {
                alert(Alert.AlertType.ERROR, ex.getMessage());
                return;
            }

            BigDecimal total;
            try {
                total = new BigDecimal(tfAmount.getText().trim());
            } catch (Exception ex) {
                alert(Alert.AlertType.ERROR, "Invalid amount.");
                return;
            }
            String desc = tfDesc.getText().isBlank() ? "Shared expense" : tfDesc.getText().trim();

            LocalDateTime due = LocalDateTime.now();
            switch (cbDue.getValue()) {
                case "5 hours" -> due = due.plusHours(5);
                case "1 day"   -> due = due.plusDays(1);
                case "3 days"  -> due = due.plusDays(3);
                default        -> due = due.plusDays(1);
            }

            group.removeIf(u -> u.getId().equals(buyer.getId()));
            if (group.isEmpty()) {
                alert(Alert.AlertType.ERROR, "Beneficiaries cannot be empty (excluding buyer).");
                return;
            }

            BigDecimal share = total
                    .divide(BigDecimal.valueOf(group.size()), 2, RoundingMode.HALF_UP);
            for (User u : group) {
                var o = new Obligation(u.getId(), buyer.getId(), share, desc, due);
                o.setStatus(ObligationStatus.PENDING);

                obligations.add(o);
                snapshot.obligations.add(o);

                try {
                    oblRepo.save(o);
                } catch (Exception ex) {
                    ex.printStackTrace();
                    alert(Alert.AlertType.ERROR, "DB save failed: " + ex.getMessage());
                }


                notifications.add(new Notification(u.getId(),
                        "Expense request: " + handle(buyer.getId()) + " " + share + " (" + desc + ")",
                        NotificationType.REMINDER_DUE_SOON));
            }

            toast("Requests sent (" + group.size() + ")");
            tfAmount.clear();
            tfDesc.clear();
            lvPeople.getSelectionModel().clearSelection();
        });

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.setPadding(new Insets(4));
        form.addRow(0, new Label(" "), meLbl);
        form.add(new Label("Beneficiaries:"), 0, 1); form.add(lvPeople, 1, 1);
        form.addRow(2, new Label("Total amount:"), tfAmount);
        form.addRow(3, new Label("Description:"), tfDesc);
        form.addRow(4, new Label("Due in:"), cbDue);
        form.getChildren().stream()
                .filter(n -> n instanceof Label)
                .forEach(n -> n.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:12;"));

        VBox box = new VBox(8, title, subtitle, form, btnSend);
        box.setPadding(new Insets(8));
        box.setStyle("-fx-background-color: transparent;");
        return box;
    }

    private Pane buildTransactionsPane() {
        Label title = new Label("My transactions");
        title.setFont(Font.font("", FontWeight.BOLD, 18));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("Switch between different views of your debts.");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        ToggleButton bOweMe    = new ToggleButton("Owe me");
        ToggleButton bIOwe     = new ToggleButton("I owe");
        ToggleButton bNeedMe   = new ToggleButton("Needs my approval");
        ToggleButton bNeedThem = new ToggleButton("Pending others");

        ToggleGroup grp = new ToggleGroup();
        List<ToggleButton> tabs = List.of(bOweMe, bIOwe, bNeedMe, bNeedThem);
        for (ToggleButton tb : tabs) {
            tb.setToggleGroup(grp);
            tb.setStyle(
                    "-fx-background-color:rgba(15,23,42,0.9);" +
                            "-fx-text-fill:#9ca3af;" +
                            "-fx-background-radius:999;" +
                            "-fx-padding:6 14;"
            );
            tb.selectedProperty().addListener((obs, was, isSel) -> {
                if (isSel) {
                    tb.setStyle(
                            "-fx-background-color:#4f46e5;" +
                                    "-fx-text-fill:white;" +
                                    "-fx-background-radius:999;" +
                                    "-fx-padding:6 14;"
                    );
                } else {
                    tb.setStyle(
                            "-fx-background-color:rgba(15,23,42,0.9);" +
                                    "-fx-text-fill:#9ca3af;" +
                                    "-fx-background-radius:999;" +
                                    "-fx-padding:6 14;"
                    );
                }
            });
        }
        bOweMe.setSelected(true);

        FilteredList<Obligation> filtered = new FilteredList<>(obligations);

        Runnable setOweMe    = () -> filtered.setPredicate(predicateOthersOweMe());
        Runnable setIOwe     = () -> filtered.setPredicate(predicateIOweOthers());
        Runnable setNeedMe   = () -> filtered.setPredicate(predicateNeedMyApproval());
        Runnable setNeedThem = () -> filtered.setPredicate(predicateNeedTheirApproval());

        setOweMe.run();

        TableView<Obligation> table = obligationsTable(filtered);
        resetActionsColumns(table);
        addActionsColumnForOweMe(table);
        fitTableToItems(table, 4, 10);

        bOweMe.setOnAction(e -> {
            setOweMe.run();
            resetActionsColumns(table);
            addActionsColumnForOweMe(table);
            fitTableToItems(table, 4, 10);
        });

        bIOwe.setOnAction(e -> {
            setIOwe.run();
            resetActionsColumns(table);
            addActionsColumnForIOwe(table);
            fitTableToItems(table, 4, 10);
        });

        bNeedMe.setOnAction(e -> {
            setNeedMe.run();
            resetActionsColumns(table);
            addActionsColumnForNeedMyApproval(table);
            fitTableToItems(table, 4, 10);
        });

        bNeedThem.setOnAction(e -> {
            setNeedThem.run();
            resetActionsColumns(table);
            addActionsColumnForPendingOthers(table);
            fitTableToItems(table, 4, 10);
        });

        HBox tabBar = new HBox(8, bOweMe, bIOwe, bNeedMe, bNeedThem);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPadding(new Insets(6, 0, 10, 0));

        VBox box = new VBox(8, title, subtitle, tabBar, table);
        box.setPadding(new Insets(8));
        box.setStyle("-fx-background-color: transparent;");
        return box;
    }

    private Predicate<Obligation> predicateOthersOweMe() {
        return o -> {
            User me = currentUser.get();
            if (me == null) return false;
            if (!Objects.equals(o.getToUserId(), me.getId())) return false;
            return o.getStatus() == ObligationStatus.ACTIVE
                    || o.getStatus() == ObligationStatus.OVERDUE;
        };
    }

    private Predicate<Obligation> predicateNeedMyApproval() {
        return o -> {
            User me = currentUser.get();
            if (me == null) return false;
            return o.getStatus() == ObligationStatus.PENDING
                    && Objects.equals(o.getToUserId(), me.getId());
        };
    }

    private Predicate<Obligation> predicateNeedTheirApproval() {
        return o -> {
            User me = currentUser.get();
            if (me == null) return false;
            return o.getStatus() == ObligationStatus.PENDING
                    && Objects.equals(o.getFromUserId(), me.getId());
        };
    }


    private Predicate<Obligation> predicateIOweOthers() {
        return o -> {
            User me = currentUser.get();
            if (me == null) return false;
            if (!Objects.equals(o.getFromUserId(), me.getId())) return false;
            return o.getStatus() == ObligationStatus.ACTIVE
                    || o.getStatus() == ObligationStatus.OVERDUE;
        };
    }

    private void resetActionsColumns(TableView<Obligation> table) {
        table.getColumns().removeIf(c -> "Actions".equals(c.getText()));
    }

    private void addActionsColumnForOweMe(TableView<Obligation> table) {
        TableColumn<Obligation, Void> cAct = new TableColumn<>("Actions");
        cAct.setPrefWidth(260);

        cAct.setCellFactory(col -> new TableCell<>() {
            final Button bConfirm = new Button("Confirm paid");
            final Button bCancel  = new Button("Cancel");
            final HBox box = new HBox(10, bConfirm, bCancel);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                box.setPadding(new Insets(4, 0, 4, 0));

                bConfirm.setStyle("-fx-background-color: linear-gradient(to right,#eab308,#facc15);" +
                        "-fx-text-fill:#020617; -fx-font-weight:bold; -fx-background-radius:999;");
                bCancel.setStyle("-fx-background-color: transparent; -fx-border-color:#f97316;" +
                        "-fx-border-radius:999; -fx-text-fill:#f97316;");

                bConfirm.setOnAction(e -> {
                    Obligation o = getTableView().getItems().get(getIndex());
                    if (o == null) return;
                    if (o.getStatus() == ObligationStatus.ACTIVE
                            || o.getStatus() == ObligationStatus.OVERDUE) {
                        o.setStatus(ObligationStatus.PAID);
                        getTableView().refresh();
                        toast("Marked as paid");
                    }
                });

                bCancel.setOnAction(e -> {
                    Obligation o = getTableView().getItems().get(getIndex());
                    if (o == null) return;
                    if (o.getStatus() == ObligationStatus.ACTIVE
                            || o.getStatus() == ObligationStatus.OVERDUE) {
                        o.setStatus(ObligationStatus.DECLINED);
                        getTableView().refresh();
                        toast("Transaction cancelled");
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Obligation o = getTableView().getItems().get(getIndex());
                boolean enabled = o != null &&
                        (o.getStatus() == ObligationStatus.ACTIVE
                                || o.getStatus() == ObligationStatus.OVERDUE);
                bConfirm.setDisable(!enabled);
                bCancel.setDisable(!enabled);
                setGraphic(box);
            }
        });

        table.getColumns().add(cAct);
    }

    private void addActionsColumnForIOwe(TableView<Obligation> table) {
    }

    private void addActionsColumnForNeedMyApproval(TableView<Obligation> table) {
        TableColumn<Obligation, Void> cAct = new TableColumn<>("Actions");
        cAct.setPrefWidth(260);

        cAct.setCellFactory(col -> new TableCell<>() {
            final Button bApprove = new Button("Approve");
            final Button bReject  = new Button("Reject");
            final HBox box = new HBox(10, bApprove, bReject);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                box.setPadding(new Insets(4, 0, 4, 0));

                bApprove.setStyle("-fx-background-color:#22c55e; -fx-text-fill:#020617;" +
                        "-fx-font-weight:bold; -fx-background-radius:999;");
                bReject.setStyle("-fx-background-color: transparent; -fx-border-color:#f97316;" +
                        "-fx-border-radius:999; -fx-text-fill:#f97316;");

                bApprove.setOnAction(e -> {
                    Obligation o = getTableView().getItems().get(getIndex());
                    if (o == null) return;
                    if (o.getStatus() == ObligationStatus.PENDING) {
                        o.setStatus(ObligationStatus.ACTIVE);
                        getTableView().refresh();
                        toast("Request approved");
                    }
                });

                bReject.setOnAction(e -> {
                    Obligation o = getTableView().getItems().get(getIndex());
                    if (o == null) return;
                    if (o.getStatus() == ObligationStatus.PENDING) {
                        o.setStatus(ObligationStatus.DECLINED);
                        getTableView().refresh();
                        toast("Request rejected");
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                setGraphic(box);
            }
        });

        table.getColumns().add(cAct);
    }

    private void addActionsColumnForPendingOthers(TableView<Obligation> table) {
        TableColumn<Obligation, Void> cAct = new TableColumn<>("Actions");
        cAct.setPrefWidth(220);

        cAct.setCellFactory(col -> new TableCell<>() {
            final Button bCancel = new Button("Cancel request");
            final HBox box = new HBox(10, bCancel);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                box.setPadding(new Insets(4, 0, 4, 0));

                bCancel.setStyle("-fx-background-color: transparent; -fx-border-color:#f97316;" +
                        "-fx-border-radius:999; -fx-text-fill:#f97316;");

                bCancel.setOnAction(e -> {
                    Obligation o = getTableView().getItems().get(getIndex());
                    if (o == null) return;
                    if (o.getStatus() == ObligationStatus.PENDING) {
                        o.setStatus(ObligationStatus.DECLINED);
                        getTableView().refresh();
                        toast("Request cancelled");
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Obligation o = getTableView().getItems().get(getIndex());
                setGraphic(o.getStatus() == ObligationStatus.PENDING ? box : null);
            }
        });

        table.getColumns().add(cAct);
    }

    private void fitTableToItems(TableView<?> table, int minRows, int maxRows) {
        final double rowH = 52;
        final double headerH = 30;
        table.setFixedCellSize(rowH);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        Runnable resize = () -> {
            int n = table.getItems() == null ? 0 : table.getItems().size();
            int rows = Math.max(minRows, Math.min(maxRows, n == 0 ? 1 : n));
            table.setPrefHeight(headerH + rows * rowH + 12);
        };

        table.getItems().addListener((ListChangeListener<Object>) c -> Platform.runLater(resize));
        Platform.runLater(resize);

        table.setStyle("-fx-background-color: transparent;" +
                "-fx-control-inner-background:#020617;" +
                "-fx-table-cell-border-color: rgba(148,163,184,0.18);" +
                "-fx-padding: 6;");
    }

    private TableView<Obligation> obligationsTable(ObservableList<Obligation> src) {
        return configureOblCols(new TableView<>(src));
    }

    private TableView<Obligation> obligationsTable(FilteredList<Obligation> src) {
        return configureOblCols(new TableView<>(src));
    }

    private TableView<Obligation> configureOblCols(TableView<Obligation> table) {
        TableColumn<Obligation, String> cFrom = new TableColumn<>("From");
        TableColumn<Obligation, String> cTo   = new TableColumn<>("To");
        TableColumn<Obligation, String> cAmt  = new TableColumn<>("Amount");
        TableColumn<Obligation, String> cDesc = new TableColumn<>("Description");
        TableColumn<Obligation, String> cDue  = new TableColumn<>("Due");
        TableColumn<Obligation, String> cStat = new TableColumn<>("Status");

        cFrom.setCellValueFactory(cd -> new SimpleStringProperty(handle(cd.getValue().getFromUserId())));
        cTo.setCellValueFactory(cd -> new SimpleStringProperty(handle(cd.getValue().getToUserId())));
        cAmt.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getAmount() == null ? "-" : cd.getValue().getAmount().toPlainString()));
        cDesc.setCellValueFactory(new PropertyValueFactory<>("description"));
        cDue.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getDueAt() == null ? "-"
                        : cd.getValue().getDueAt().toString().replace('T', ' ')));
        cStat.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getStatus() == null ? "-" : cd.getValue().getStatus().name()));

        cFrom.setPrefWidth(160);
        cTo.setPrefWidth(160);
        cAmt.setPrefWidth(90);
        cDesc.setPrefWidth(260);
        cDue.setPrefWidth(170);
        cStat.setPrefWidth(110);

        table.getColumns().setAll(cFrom, cTo, cAmt, cDesc, cDue, cStat);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Obligation o, boolean empty) {
                super.updateItem(o, empty);
                setStyle("");
                if (empty || o == null) return;

                String base = "-fx-text-fill:#e5e7eb;";

                if (o.getStatus() == ObligationStatus.PAID || o.getStatus() == ObligationStatus.DECLINED) {
                    setStyle(base + "-fx-background-color:#020617; -fx-opacity:0.55;");
                    return;
                }

                if (o.getDueAt() == null) {
                    setStyle(base + "-fx-background-color:#020617;");
                    return;
                }

                long hours = ChronoUnit.HOURS.between(LocalDateTime.now(), o.getDueAt());
                if (hours <= 5) {
                    setStyle(base + "-fx-background-color:#14532d;");
                } else if (hours <= 24) {
                    setStyle(base + "-fx-background-color:#78350f;");
                } else if (hours <= 72) {
                    setStyle(base + "-fx-background-color:#4a044e;");
                } else {
                    setStyle(base + "-fx-background-color:#020617;");
                }
            }
        });

        return table;
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private Pane buildFriendsPane() {
        Label title = new Label("Friends");
        title.setFont(Font.font("", FontWeight.BOLD, 18));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("Add friends by handle (username#1234).");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        TextField tfAdd = new TextField();
        tfAdd.setPromptText("Add friend (username#1234)");
        tfAdd.setStyle("""
        -fx-background-color:#020617;
        -fx-text-fill:#e5e7eb;
        -fx-prompt-text-fill:#6b7280;
        -fx-border-color:#1e293b;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:6 14;
        """);

        Button btnAdd = new Button("Add");
        btnAdd.setStyle("""
        -fx-background-color:#4f46e5;
        -fx-text-fill:white;
        -fx-background-radius:999;
        -fx-padding:6 16;
        """);

        Button btnReq = new Button("Requests");
        btnReq.setStyle("""
    -fx-background-color:#0f172a;
    -fx-text-fill:#e5e7eb;
    -fx-border-color:#4b5563;
    -fx-border-radius:999;
    -fx-background-radius:999;
    -fx-padding:6 16;
""");

        Label reqBadge = new Label("0");
        reqBadge.setStyle("""
    -fx-background-color:#ef4444;
    -fx-text-fill:white;
    -fx-font-size:10;
    -fx-font-weight:bold;
    -fx-padding:2 7;
    -fx-background-radius:999;
""");
        reqBadge.setVisible(false);
        reqBadge.setManaged(false);

        StackPane reqWrap = new StackPane(btnReq, reqBadge);
        StackPane.setAlignment(reqBadge, Pos.TOP_RIGHT);
        StackPane.setMargin(reqBadge, new Insets(-6, -6, 0, 0));

        Button btnRefresh = new Button("Refresh");
        btnRefresh.setStyle("""
        -fx-background-color:#0f172a;
        -fx-text-fill:#e5e7eb;
        -fx-border-color:#4b5563;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:6 16;
        """);

        tfAdd.setOnAction(e -> btnAdd.fire());

        VBox listBox = new VBox(12);
        listBox.setFillWidth(true);
        listBox.setPadding(new Insets(4, 0, 4, 0));

        Runnable rebuildCards = () -> {
            listBox.getChildren().clear();

            User me = currentUser.get();
            if (me == null) {
                Label empty = new Label("Not logged in.");
                empty.setStyle("-fx-text-fill:#6b7280; -fx-font-size:12;");
                listBox.getChildren().add(empty);
                return;
            }

            List<String> ids = me.getFriendIds() == null ? List.of() : me.getFriendIds();
            if (ids.isEmpty()) {
                Label empty = new Label("No friends yet. Add using username#1234.");
                empty.setStyle("-fx-text-fill:#6b7280; -fx-font-size:12;");
                listBox.getChildren().add(empty);
                return;
            }

            Map<String, User> idx = userRepo.findAll().stream()
                    .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

            for (String fid : ids) {
                User f = idx.get(fid);
                if (f != null) listBox.getChildren().add(createFriendCard(f));
            }

            if (listBox.getChildren().isEmpty()) {
                Label empty = new Label("Friends list is empty (could not load friend users).");
                empty.setStyle("-fx-text-fill:#6b7280; -fx-font-size:12;");
                listBox.getChildren().add(empty);
            }
        };
        Runnable refreshRequestsBadge = () -> {
            User me = currentUser.get();
            if (me == null) {
                reqBadge.setVisible(false);
                reqBadge.setManaged(false);
                return;
            }
            try {
                int n = friendRequestRepo.pendingFor(me.getId()).size();
                reqBadge.setText(String.valueOf(n));
                reqBadge.setVisible(n > 0);
                reqBadge.setManaged(n > 0);
            } catch (Exception ex) {
                reqBadge.setVisible(false);
                reqBadge.setManaged(false);
            }
        };

        btnAdd.setOnAction(e -> {
            try {
                User me = currentUser.get();
                if (me == null) { alert(Alert.AlertType.WARNING, "You are not logged in."); return; }

                String input = tfAdd.getText() == null ? "" : tfAdd.getText().trim();
                if (input.isEmpty()) { alert(Alert.AlertType.INFORMATION, "Type username#1234."); return; }

                if (!input.contains("#")) {
                    alert(Alert.AlertType.INFORMATION, "Use format username#1234.");
                    return;
                }

                String[] parts = input.split("#", 2);
                String uname = parts[0].trim();
                String tag   = parts.length > 1 ? parts[1].trim() : "";

                if (uname.isEmpty() || tag.isEmpty()) {
                    alert(Alert.AlertType.INFORMATION, "Use format username#1234.");
                    return;
                }

                AccountEntity acc = accRepo.findByUsernameTag(uname, tag);
                if (acc == null || acc.getUserId() == null) {
                    alert(Alert.AlertType.INFORMATION, "User not found: " + input);
                    return;
                }

                String otherId = acc.getUserId();
                if (otherId.equals(me.getId())) {
                    alert(Alert.AlertType.INFORMATION, "You cannot add yourself.");
                    return;
                }

                List<String> myFriends = (me.getFriendIds() == null) ? List.of() : me.getFriendIds();
                if (myFriends.contains(otherId)) {
                    toast("Already friends.");
                    return;
                }

                FriendRequest existing = friendRequestRepo.findBetween(me.getId(), otherId);
                if (existing != null) {
                    toast("Request already exists.");
                    return;
                }

                FriendRequest fr = new FriendRequest(me.getId(), otherId);
                friendRequestRepo.save(fr);

                toast("Friend request sent to " + input);
                tfAdd.clear();

            } catch (Exception ex) {
                ex.printStackTrace();
                alert(Alert.AlertType.ERROR, "Send friend request failed: " + ex.getMessage());
            }
        });


        btnRefresh.setOnAction(e -> {
            try {

                User me = currentUser.get();
                if (me != null) currentUser.set(userRepo.findById(me.getId()));
                users.setAll(userRepo.findAll());
                rebuildCards.run();
                toast("Refreshed");
                refreshRequestsBadge.run();

            } catch (Exception ex) {
                ex.printStackTrace();
                alert(Alert.AlertType.ERROR, "Refresh failed: " + ex.getMessage());
            }
        });

        btnReq.setOnAction(e -> {
            acceptFriendRequestsDialog();
            rebuildCards.run();
            refreshRequestsBadge.run();
        });

        currentUser.addListener((obs, o, n) -> rebuildCards.run());
        Platform.runLater(rebuildCards);

        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setStyle("""
        -fx-background-color: transparent;
        -fx-control-inner-background: transparent;
        """);

        HBox topRow = new HBox(10, tfAdd, btnAdd, reqWrap, btnRefresh);


        topRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(tfAdd, Priority.ALWAYS);

        VBox box = new VBox(8, title, subtitle, topRow, scroll);
        box.setPadding(new Insets(8));
        box.setStyle("-fx-background-color: transparent;");

        return box;
    }

    private Node createFriendCard(User friend) {

        Node avatar = createFriendAvatarNode(friend);

        String fullName = Optional.ofNullable(friend.getName()).orElse("Unnamed user");
        Label lblName = new Label(fullName);
        lblName.setStyle("-fx-text-fill:#0f172a; -fx-font-size:14; -fx-font-weight:bold;");

        Label lblHandle = new Label(handle(friend.getId()));
        lblHandle.setStyle("-fx-text-fill:#6b7280; -fx-font-size:11;");

        String owesMe = amountFriendOwesMe(friend);
        String iOwe   = amountIOweFriend(friend);
        String summary;
        if (!"-".equals(owesMe) || !"-".equals(iOwe)) {
            summary = "Owes me: " + owesMe + "   •   I owe: " + iOwe;
        } else {
            summary = "No active debts";
        }
        Label lblSummary = new Label(summary);
        lblSummary.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        VBox textBox = new VBox(2, lblName, lblHandle, lblSummary);
        textBox.setAlignment(Pos.CENTER_LEFT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button bChat = new Button("\uD83D\uDCAC");
        Button bMore = new Button("⋯");

        for (Button b : List.of(bChat, bMore)) {
            b.setMinSize(32, 32);
            b.setMaxSize(32, 32);
            b.setStyle("""
                -fx-background-color:white;
                -fx-text-fill:#0f172a;
                -fx-border-color:#d1d5db;
                -fx-border-radius:8;
                -fx-background-radius:8;
                """);
        }

        bChat.setOnAction(e -> {
            toast("Messaging " + handle(friend.getId()) + " (feature coming soon)");
        });

        bMore.setOnAction(e -> showFriendProfileDialog(friend));

        HBox actions = new HBox(8, bChat, bMore);
        actions.setAlignment(Pos.CENTER_RIGHT);

        HBox card = new HBox(12, avatar, textBox, spacer, actions);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(10, 14, 10, 14));
        card.setStyle("""
            -fx-background-color:#f9fafb;
            -fx-background-radius:14;
            -fx-border-radius:14;
            -fx-border-color:#e5e7eb;
            """);

        card.setOnMouseEntered(e ->
                card.setStyle("""
                    -fx-background-color:#ffffff;
                    -fx-background-radius:14;
                    -fx-border-radius:14;
                    -fx-border-color:#d1d5db;
                    -fx-effect:dropshadow(gaussian, rgba(15,23,42,0.15), 14, 0.2, 0, 4);
                    """));
        card.setOnMouseExited(e ->
                card.setStyle("""
                    -fx-background-color:#f9fafb;
                    -fx-background-radius:14;
                    -fx-border-radius:14;
                    -fx-border-color:#e5e7eb;
                    """));

        return card;
    }

    private Node createFriendAvatarNode(User u) {
        double SIZE = 44;

        StackPane circle = new StackPane();
        circle.setPrefSize(SIZE, SIZE);
        circle.setMaxSize(SIZE, SIZE);
        circle.setStyle("""
            -fx-background-color:linear-gradient(to bottom right,#6366f1,#a855f7);
            -fx-background-radius:999;
            """);

        ImageView img = new ImageView();
        img.setFitWidth(SIZE);
        img.setFitHeight(SIZE);
        img.setPreserveRatio(true);
        img.setSmooth(true);

        Circle clip = new Circle(SIZE / 2);
        clip.centerXProperty().bind(circle.widthProperty().divide(2));
        clip.centerYProperty().bind(circle.heightProperty().divide(2));
        img.setClip(clip);

        if (u.getAvatarPath() != null && !u.getAvatarPath().isBlank()) {
            loadAvatar(img, u.getAvatarPath());
        }

        String name = Optional.ofNullable(u.getName()).orElse("");
        String initials;
        if (!name.isBlank()) {
            String[] parts = name.trim().split("\\s+");
            if (parts.length >= 2) {
                initials = ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
            } else {
                initials = ("" + parts[0].charAt(0)).toUpperCase();
            }
        } else {
            String h = handle(u.getId());
            initials = h.isEmpty() ? "P" : ("" + h.charAt(0)).toUpperCase();
        }

        Label lblInit = new Label(initials);
        lblInit.setStyle("-fx-text-fill:white; -fx-font-size:14; -fx-font-weight:bold;");

        lblInit.visibleProperty().bind(img.imageProperty().isNull());

        circle.getChildren().addAll(img, lblInit);
        return circle;
    }

    private void showFriendProfileDialog(User friend) {
        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Friend profile");
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dlg.getDialogPane().setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;");

        Node avatar = createFriendAvatarNode(friend);

        Label lblName = new Label(Optional.ofNullable(friend.getName()).orElse("Unnamed user"));
        lblName.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:16; -fx-font-weight:bold;");

        Label lblHandle = new Label(handle(friend.getId()));
        lblHandle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;");

        Label lblRole = new Label("PeerPay user");
        lblRole.setStyle("-fx-text-fill:#22c55e; -fx-font-size:11;");

        VBox header = new VBox(4, lblName, lblHandle, lblRole);
        header.setAlignment(Pos.CENTER_LEFT);

        HBox top = new HBox(12, avatar, header);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(0, 0, 10, 0));

        String owesMe = amountFriendOwesMe(friend);
        String iOwe   = amountIOweFriend(friend);
        String score  = String.format(Locale.US, "%.2f", friend.getReliabilityScore());

        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(8);

        int r = 0;
        g.add(new Label("Handle:"), 0, r); g.add(new Label(handle(friend.getId())), 1, r++);
        g.add(new Label("Full name:"), 0, r); g.add(new Label(Optional.ofNullable(friend.getName()).orElse("-")), 1, r++);
        g.add(new Label("Phone:"), 0, r); g.add(new Label(Optional.ofNullable(friend.getPhone()).orElse("-")), 1, r++);
        g.add(new Label("Bank:"), 0, r); g.add(new Label(Optional.ofNullable(friend.getBank()).orElse("-")), 1, r++);
        g.add(new Label("IBAN (masked):"), 0, r); g.add(new Label(Optional.ofNullable(friend.getIbanMasked()).orElse("-")), 1, r++);
        g.add(new Label("Reliability score:"), 0, r); g.add(new Label(score), 1, r++);
        g.add(new Label("Owes me:"), 0, r); g.add(new Label(owesMe), 1, r++);
        g.add(new Label("I owe:"), 0, r); g.add(new Label(iOwe), 1, r++);

        g.getChildren().stream()
                .filter(n -> n instanceof Label)
                .forEach(n -> ((Label) n).setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:12;"));

        VBox content = new VBox(10, top, g);
        content.setPadding(new Insets(12));

        dlg.getDialogPane().setContent(content);
        dlg.showAndWait();
    }

    private String amountFriendOwesMe(User friend) {
        User me = currentUser.get();
        if (me == null) return "-";
        BigDecimal sum = obligations.stream()
                .filter(o -> Objects.equals(o.getFromUserId(), friend.getId())
                        && Objects.equals(o.getToUserId(), me.getId()))
                .filter(o -> o.getStatus() != ObligationStatus.PAID
                        && o.getStatus() != ObligationStatus.DECLINED)
                .map(Obligation::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.compareTo(BigDecimal.ZERO) == 0 ? "-" : sum.toPlainString();
    }

    private String amountIOweFriend(User friend) {
        User me = currentUser.get();
        if (me == null) return "-";
        BigDecimal sum = obligations.stream()
                .filter(o -> Objects.equals(o.getFromUserId(), me.getId())
                        && Objects.equals(o.getToUserId(), friend.getId()))
                .filter(o -> o.getStatus() != ObligationStatus.PAID
                        && o.getStatus() != ObligationStatus.DECLINED)
                .map(Obligation::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.compareTo(BigDecimal.ZERO) == 0 ? "-" : sum.toPlainString();
    }

    private void addFriendDialog() {
        User me = currentUser.get();
        if (me == null) {
            alert(Alert.AlertType.WARNING, "You are not logged in as a user.");
            return;
        }

        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle("Add friend");
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dlg.getDialogPane().setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;");

        TextField tf = new TextField();
        tf.setPromptText("Type username / handle / name / phone...");
        tf.setStyle("""
        -fx-background-color:#020617;
        -fx-text-fill:#e5e7eb;
        -fx-prompt-text-fill:#6b7280;
        -fx-border-color:#1e293b;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:8 14;
        """);

        Label selectedLbl = new Label("Selected: -");
        selectedLbl.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");

        ObjectProperty<User> selected = new SimpleObjectProperty<>(null);

        ContextMenu suggestions = new ContextMenu();
        suggestions.setAutoHide(true);

        tf.textProperty().addListener((obs, oldV, newV) -> {
            String q = (newV == null) ? "" : newV.trim().toLowerCase();
            suggestions.getItems().clear();

            if (q.isEmpty()) {
                suggestions.hide();
                return;
            }

            List<User> matches = users.stream()
                    .filter(u -> !u.getId().equals(me.getId()))
                    .filter(u -> !me.getFriendIds().contains(u.getId()))
                    .filter(u -> {
                        String h = handle(u.getId()).toLowerCase();
                        String name = (u.getName() == null) ? "" : u.getName().toLowerCase();
                        String phone = (u.getPhone() == null) ? "" : u.getPhone().toLowerCase();
                        String un = (u.getUsername() == null) ? "" : u.getUsername().toLowerCase();

                        return h.startsWith(q)
                                || un.startsWith(q)
                                || name.startsWith(q)
                                || phone.startsWith(q);
                    })
                    .sorted(Comparator.comparing(u -> handle(u.getId()).toLowerCase()))
                    .limit(8)
                    .toList();

            if (matches.isEmpty()) {
                suggestions.hide();
                return;
            }

            for (User u : matches) {
                String line = handle(u.getId()) + " · " + (u.getName() == null ? "-" : u.getName());

                Label item = new Label(line);
                item.setStyle("-fx-text-fill:#e5e7eb; -fx-padding:6 10;");

                CustomMenuItem mi = new CustomMenuItem(item, true);
                mi.setOnAction(e -> {
                    selected.set(u);
                    selectedLbl.setText("Selected: " + line);
                    tf.setText(handle(u.getId()));
                    tf.positionCaret(tf.getText().length());
                    suggestions.hide();
                });

                suggestions.getItems().add(mi);
            }

            if (!suggestions.isShowing()) {
                suggestions.show(tf, Side.BOTTOM, 0, 0);
            }
        });

        tf.setOnAction(e -> {
            if (!suggestions.getItems().isEmpty()) {
                MenuItem first = suggestions.getItems().get(0);
                first.fire();
            }
        });

        VBox content = new VBox(10, tf, selectedLbl);
        content.setPadding(new Insets(12));
        dlg.getDialogPane().setContent(content);

        Button okBtn = (Button) dlg.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.disableProperty().bind(selected.isNull());

        Optional<ButtonType> res = dlg.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {

            User sel = selected.get();
            if (sel == null) {
                alert(Alert.AlertType.WARNING, "Select a user from suggestions.");
                return;
            }

            List<String> myFriends = me.getFriendIds() == null ? List.of() : me.getFriendIds();
            if (myFriends.contains(sel.getId()))
            {
                toast("Already friends.");
                return;
            }

            String fromId = me.getId();
            String toId = sel.getId();

            boolean alreadySent = notifications.stream().anyMatch(n ->
                    Objects.equals(n.getUserId(), toId)
                            && n.getType() == NotificationType.FRIEND_REQUEST
                            && n.getMessage() != null
                            && n.getMessage().contains("userId=" + fromId)
            );
            if (alreadySent) {
                toast("Request already sent.");
                return;
            }

            notifications.add(new Notification(
                    toId,
                    "Friend request from " + handle(fromId) + " [userId=" + fromId + "]",
                    NotificationType.FRIEND_REQUEST
            ));

            toast("Friend request sent to " + handle(toId));
        }
    }


    private void acceptFriendRequestsDialog() {
        User me = currentUser.get();
        if (me == null) {
            alert(Alert.AlertType.WARNING, "You are not logged in.");
            return;
        }

        List<FriendRequest> incoming = friendRequestRepo.findIncomingPending(me.getId());

        if (incoming == null || incoming.isEmpty()) {
            alert(Alert.AlertType.INFORMATION, "No friend requests.");
            return;
        }

        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Friend requests");
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dlg.getDialogPane().setStyle("-fx-background-color:#020617; -fx-text-fill:#e5e7eb;");

        VBox box = new VBox(10);
        box.setPadding(new Insets(12));

        Map<String, User> idx = userRepo.findAll().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a,b)->a));

        for (FriendRequest fr : incoming) {
            User from = idx.get(fr.getFromUserId());
            String fromLabel = (from == null) ? fr.getFromUserId()
                    : (handle(from.getId()) + " · " + Optional.ofNullable(from.getName()).orElse(""));

            Label lbl = new Label(fromLabel);
            lbl.setStyle("-fx-text-fill:#e5e7eb;");

            Button bAccept = new Button("Accept");
            bAccept.setStyle("""
            -fx-background-color:#22c55e;
            -fx-text-fill:#020617;
            -fx-font-weight:bold;
            -fx-background-radius:999;
            -fx-padding:6 14;
        """);

            Button bDecline = new Button("Decline");
            bDecline.setStyle("""
            -fx-background-color: transparent;
            -fx-border-color:#f97316;
            -fx-border-radius:999;
            -fx-text-fill:#f97316;
            -fx-padding:6 14;
        """);

            bAccept.setOnAction(e -> {
                try {

                    friendRequestRepo.accept(fr.getId());

                    User meFresh = userRepo.findById(me.getId());
                    User fromFresh = userRepo.findById(fr.getFromUserId());

                    if (meFresh != null && fromFresh != null) {
                        meFresh.addFriend(fromFresh.getId());
                        fromFresh.addFriend(meFresh.getId());
                        userRepo.update(meFresh);
                        userRepo.update(fromFresh);

                        currentUser.set(userRepo.findById(me.getId()));
                        users.setAll(userRepo.findAll());
                    }

                    toast("Friend added: " + fromLabel);
                    dlg.close();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    alert(Alert.AlertType.ERROR, "Accept failed: " + ex.getMessage());
                }
            });

            bDecline.setOnAction(e -> {
                try {
                    friendRequestRepo.decline(fr.getId());
                    toast("Declined");
                    dlg.close();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    alert(Alert.AlertType.ERROR, "Decline failed: " + ex.getMessage());
                }
            });

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);

            HBox row = new HBox(10, lbl, sp, bAccept, bDecline);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8));
            row.setStyle("-fx-background-color:rgba(15,23,42,0.85); -fx-background-radius:14;");

            box.getChildren().add(row);
        }

        dlg.getDialogPane().setContent(box);
        dlg.showAndWait();
    }


    private Pane buildProfilePane() {

        Label title = new Label("Profile");
        title.setFont(Font.font("", FontWeight.BOLD, 22));
        title.setStyle("-fx-text-fill:#e5e7eb;");

        Label subtitle = new Label("View and update your PeerPay profile.");
        subtitle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:12;");

        User u0 = currentUser.get();
        String fullName0  = (u0 != null && u0.getName() != null) ? u0.getName() : "";
        String handle0    = (u0 != null) ? handle(u0.getId()) : "";
        String phone0     = (u0 != null && u0.getPhone() != null) ? u0.getPhone() : "";
        String bank0      = (u0 != null && u0.getBank() != null) ? u0.getBank() : "";
        String iban0      = (u0 != null && u0.getIbanMasked() != null) ? u0.getIbanMasked() : "";
        String avatarPath0= (u0 != null && u0.getAvatarPath() != null) ? u0.getAvatarPath() : null;

        String first0 = fullName0;
        String last0  = "";
        int idxSpace = fullName0.indexOf(' ');
        if (idxSpace > 0) {
            first0 = fullName0.substring(0, idxSpace);
            last0  = fullName0.substring(idxSpace + 1);
        }

        StackPane avatarCircle = new StackPane();
        avatarCircle.setPrefSize(140, 140);
        avatarCircle.setMaxSize(140, 140);
        avatarCircle.setStyle("""
    -fx-background-color:linear-gradient(to bottom right,#6366f1,#a855f7);
    -fx-background-radius:70;
    """);

        ImageView avatarImage = new ImageView();
        avatarImage.setFitWidth(140);
        avatarImage.setFitHeight(140);
        avatarImage.setPreserveRatio(true);
        avatarImage.setSmooth(true);

        Circle clip = new Circle(70);
        clip.centerXProperty().bind(avatarCircle.widthProperty().divide(2));
        clip.centerYProperty().bind(avatarCircle.heightProperty().divide(2));
        avatarImage.setClip(clip);

        if (avatarPath0 != null && !avatarPath0.isBlank()) {
            loadAvatar(avatarImage, avatarPath0);
        }

        String initials;
        if (!first0.isEmpty() && !last0.isEmpty()) {
            initials = ("" + first0.charAt(0) + last0.charAt(0)).toUpperCase();
        } else if (!fullName0.isEmpty()) {
            initials = ("" + fullName0.charAt(0)).toUpperCase();
        } else if (!handle0.isEmpty()) {
            initials = ("" + handle0.charAt(0)).toUpperCase();
        } else {
            initials = "P";
        }

        Label lblInitials = new Label(initials);
        lblInitials.setStyle("-fx-text-fill:white; -fx-font-size:40; -fx-font-weight:bold;");

        lblInitials.visibleProperty().bind(avatarImage.imageProperty().isNull());

        avatarCircle.getChildren().addAll(avatarImage, lblInitials);

        Label lblFullName = new Label(fullName0.isEmpty() ? "Unnamed user" : fullName0);
        lblFullName.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:20; -fx-font-weight:bold;");

        Label lblHandle = new Label(handle0.isEmpty() ? "peerpay user" : handle0);
        lblHandle.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:13;");

        Label lblRole = new Label("PeerPay user");
        lblRole.setStyle("-fx-text-fill:#22c55e; -fx-font-size:11; -fx-font-weight:bold;");

        Button bChangePhoto = new Button("Change photo");
        bChangePhoto.setStyle("""
        -fx-background-color:#020617;
        -fx-text-fill:#e5e7eb;
        -fx-border-color:#4b5563;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:4 14;
        -fx-font-size:11;
        """);

        VBox leftContent = new VBox(10, avatarCircle, lblFullName, lblHandle, lblRole, bChangePhoto);
        leftContent.setAlignment(Pos.CENTER_LEFT);

        VBox leftCard = new VBox(leftContent);
        leftCard.setPadding(new Insets(24));
        leftCard.setSpacing(10);
        leftCard.setStyle("""
        -fx-background-color:#020617;
        -fx-background-radius:22;
        -fx-border-radius:22;
        -fx-border-color:#111827;
        """);
        leftCard.setPrefWidth(320);

        TextField tfFirst = new TextField(first0);
        TextField tfLast  = new TextField(last0);
        TextField tfPhone = new TextField(phone0);
        TextField tfIban  = new TextField(iban0);

        tfPhone.setTextFormatter(phoneFormatter());
        tfIban.setTextFormatter(ibanMaskedFormatter());

        List<TextField> detailFields = List.of(tfFirst, tfLast, tfPhone, tfIban);
        for (TextField tf : detailFields) {
            tf.setStyle("""
            -fx-background-color:#020617;
            -fx-text-fill:#e5e7eb;
            -fx-border-color:#1e293b;
            -fx-border-radius:999;
            -fx-background-radius:999;
            -fx-padding:8 14;
            """);
        }

        ComboBox<String> bankCombo = new ComboBox<>();
        bankCombo.getItems().addAll(
                "Alpha Bank",
                "Banca Transilvania",
                "BCR",
                "BRD",
                "CEC Bank",
                "EximBank",
                "First Bank",
                "Garanti BBVA",
                "ING Bank",
                "Libra Internet Bank",
                "Monese",
                "N26",
                "OTP Bank",
                "Orange Money",
                "Raiffeisen Bank",
                "Revolut",
                "TBI Bank",
                "UniCredit Bank",
                "Vista Bank",
                "Wise"
        );
        if (bank0 != null && !bank0.isBlank() && bankCombo.getItems().contains(bank0)) {
            bankCombo.setValue(bank0);
        }
        bankCombo.setPromptText("Select bank");
        bankCombo.setEditable(false);
        bankCombo.setStyle("""
        -fx-background-color:#020617;
        -fx-text-fill:#e5e7eb;
        -fx-border-color:#1e293b;
        -fx-border-radius:999;
        -fx-background-radius:999;
        -fx-padding:6 12;
        """);

        Label lFirst = new Label("First name");
        Label lLast  = new Label("Last name");
        Label lPhone = new Label("Phone");
        Label lBank  = new Label("Bank");
        Label lIban  = new Label("IBAN (masked)");

        for (Label l : List.of(lFirst, lLast, lPhone, lBank, lIban)) {
            l.setStyle("-fx-text-fill:#9ca3af; -fx-font-size:11;");
        }

        GridPane detailsGrid = new GridPane();
        detailsGrid.setHgap(24);
        detailsGrid.setVgap(14);

        int r = 0;
        detailsGrid.add(lFirst, 0, r); detailsGrid.add(tfFirst,   1, r++);
        detailsGrid.add(lLast,  0, r); detailsGrid.add(tfLast,    1, r++);
        detailsGrid.add(lPhone, 0, r); detailsGrid.add(tfPhone,   1, r++);
        detailsGrid.add(lBank,  0, r); detailsGrid.add(bankCombo, 1, r++);
        detailsGrid.add(lIban,  0, r); detailsGrid.add(tfIban,    1, r++);

        Button bEdit   = new Button("Edit");
        Button bSave   = new Button("Save");
        Button bCancel = new Button("Cancel");

        bEdit.setStyle("""
        -fx-background-color:#4f46e5;
        -fx-text-fill:#f9fafb;
        -fx-font-weight:bold;
        -fx-background-radius:999;
        -fx-padding:6 20;
        """);
        for (Button b : List.of(bSave, bCancel)) {
            b.setStyle("""
            -fx-background-color:#020617;
            -fx-text-fill:#e5e7eb;
            -fx-border-color:#4b5563;
            -fx-border-radius:999;
            -fx-background-radius:999;
            -fx-padding:6 18;
            """);
        }

        HBox actions = new HBox(10, bEdit, bSave, bCancel);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.setPadding(new Insets(10, 0, 0, 0));

        setEditable(false, tfFirst, tfLast, tfPhone, tfIban);
        bankCombo.setDisable(true);
        bSave.setDisable(true);
        bCancel.setDisable(true);

        Runnable refresh = () -> {
            User u = currentUser.get();
            if (u == null) {
                tfFirst.clear();
                tfLast.clear();
                tfPhone.clear();
                tfIban.clear();
                bankCombo.setValue(null);
                avatarImage.setImage(null);
                lblFullName.setText("Unnamed user");
                lblHandle.setText("peerpay user");
                return;
            }
            String full = Optional.ofNullable(u.getName()).orElse("");
            String ff = full;
            String ll = "";
            int i = full.indexOf(' ');
            if (i > 0) {
                ff = full.substring(0, i);
                ll = full.substring(i + 1);
            }
            tfFirst.setText(ff);
            tfLast.setText(ll);
            tfPhone.setText(Optional.ofNullable(u.getPhone()).orElse(""));
            tfIban.setText(Optional.ofNullable(u.getIbanMasked()).orElse(""));

            String bnk = Optional.ofNullable(u.getBank()).orElse("");
            if (!bnk.isBlank() && bankCombo.getItems().contains(bnk)) {
                bankCombo.setValue(bnk);
            } else {
                bankCombo.setValue(null);
            }

            String ap = u.getAvatarPath();
            loadAvatar(avatarImage, ap);


            String h = handle(u.getId());
            lblFullName.setText(full.isEmpty() ? "Unnamed user" : full);
            lblHandle.setText(h);
        };
        currentUser.addListener((obs, o, n) -> refresh.run());
        Platform.runLater(refresh);

        bChangePhoto.setOnAction(e -> {
            User u = currentUser.get();
            if (u == null) return;

            FileChooser fc = new FileChooser();
            fc.setTitle("Select profile picture");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Image files", "*.png", "*.jpg", "*.jpeg", "*.gif")
            );
            File f = fc.showOpenDialog(((Stage) bChangePhoto.getScene().getWindow()));
            if (f != null) {
                String uri = f.toURI().toString();
                try {
                    loadAvatar(avatarImage, uri);
                    u.setAvatarPath(uri);
                    users.setAll(new ArrayList<>(users));
                    toast("Profile picture updated");
                } catch (Exception ex) {
                    alert(Alert.AlertType.ERROR, "Could not load image.");
                }
            }
        });

        bEdit.setOnAction(e -> {
            setEditable(true, tfFirst, tfLast, tfPhone, tfIban);
            bankCombo.setDisable(false);
            bSave.setDisable(false);
            bCancel.setDisable(false);
            bEdit.setDisable(true);
        });

        bCancel.setOnAction(e -> {
            refresh.run();
            setEditable(false, tfFirst, tfLast, tfPhone, tfIban);
            bankCombo.setDisable(true);
            bSave.setDisable(true);
            bCancel.setDisable(true);
            bEdit.setDisable(false);
        });

        bSave.setOnAction(e -> {
            User u = currentUser.get();
            if (u == null) return;

            String first = tfFirst.getText().trim();
            String last  = tfLast.getText().trim();
            String phone = tfPhone.getText().trim();
            String bank  = bankCombo.getValue() == null ? "" : bankCombo.getValue().trim();
            String iban  = tfIban.getText().trim();

            String full = (first + " " + last).trim();

            if (first.isBlank() || bank.isBlank()
                    || !phone.replaceAll("\\s+", "").matches("^\\+\\d{8,15}$")) {
                alert(Alert.AlertType.ERROR,
                        "Please complete first name, phone and bank correctly.");
                return;
            }

            boolean phoneUsed = users.stream()
                    .anyMatch(x -> !x.getId().equals(u.getId())
                            && phone.equals(x.getPhone()));
            if (phoneUsed) {
                alert(Alert.AlertType.ERROR, "Phone number already used by another user.");
                return;
            }
            boolean ibanUsed = users.stream()
                    .anyMatch(x -> !x.getId().equals(u.getId())
                            && iban.equals(x.getIbanMasked()));
            if (ibanUsed) {
                alert(Alert.AlertType.ERROR, "IBAN already used by another user.");
                return;
            }

            u.setName(full);
            u.setPhone(phone);
            u.setBank(bank);
            u.setIbanMasked(iban);

            users.setAll(new ArrayList<>(users));
            lblFullName.setText(full.isEmpty() ? "Unnamed user" : full);

            setEditable(false, tfFirst, tfLast, tfPhone, tfIban);
            bankCombo.setDisable(true);
            bSave.setDisable(true);
            bCancel.setDisable(true);
            bEdit.setDisable(false);
            toast("Profile saved");
        });

        VBox rightCard = new VBox(18);
        Label rightTitle = new Label("Bio & details");
        rightTitle.setStyle("-fx-text-fill:#e5e7eb; -fx-font-size:16; -fx-font-weight:bold;");
        rightCard.getChildren().addAll(rightTitle, detailsGrid, actions);
        rightCard.setPadding(new Insets(24));
        rightCard.setStyle("""
        -fx-background-color:#020617;
        -fx-background-radius:22;
        -fx-border-radius:22;
        -fx-border-color:#111827;
        """);
        VBox.setVgrow(detailsGrid, Priority.ALWAYS);

        HBox content = new HBox(28, leftCard, rightCard);
        content.setAlignment(Pos.TOP_LEFT);
        content.setPadding(new Insets(10, 0, 0, 0));
        HBox.setHgrow(rightCard, Priority.ALWAYS);

        VBox root = new VBox(8, title, subtitle, content);
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color: transparent;");

        return root;
    }


    private void setEditable(boolean on, TextField... fields) {
        for (var f : fields) {
            f.setEditable(on);
            f.setDisable(!on);
        }
    }

    private void loadAvatar(ImageView avatarImage, String uri) {
        if (uri == null || uri.isBlank()) {
            avatarImage.setImage(null);
            avatarImage.setViewport(null);
            return;
        }
        try {
            Image img = new Image(uri, false);
            avatarImage.setImage(img);

            double w = img.getWidth();
            double h = img.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            double side = Math.min(w, h);
            Rectangle2D viewport = new Rectangle2D(
                    (w - side) / 2,
                    (h - side) / 2,
                    side,
                    side
            );
            avatarImage.setViewport(viewport);

            avatarImage.setFitWidth(140);
            avatarImage.setFitHeight(140);
            avatarImage.setPreserveRatio(true);
            avatarImage.setSmooth(true);

        } catch (Exception e) {
            avatarImage.setImage(null);
            avatarImage.setViewport(null);
        }
    }

    private void ensureAdminAccount() {
        AccountEntity existing = accRepo.findByUsername("admin");
        if (existing != null) return;

        AccountEntity admin = new AccountEntity();
        admin.setUsername("admin");
        admin.setPassword("admin");
        admin.setRole("ADMIN");
        admin.setUserId(null);
        admin.setTag4(randomTag4DbSafe("admin"));

        accRepo.save(admin);
    }

    @Override
    public void start(Stage stage) {

        System.out.println("S1 start()");

        try {
            cfg = loadCfg();
            System.out.println("S2 cfg ok");
            System.out.println("CFG db.url=" + cfg.dbUrl);
            System.out.println("CFG db.user=" + cfg.dbUser);
            System.out.println("CFG db.pass=" + (cfg.dbPass == null ? "null" : "***len=" + cfg.dbPass.length()));

        } catch (Exception e) {
            e.printStackTrace();
            cfg = new Config();
            System.out.println("S2 cfg fallback");
        }

        try {
            Jpa.init(cfg);
            System.out.println("S2.1 Jpa.init ok");
        } catch (Exception ex) {
            ex.printStackTrace();

            String msg = ex.toString();
            Throwable c = ex.getCause();
            while (c != null) {
                msg += "\nCAUSE: " + c.toString();
                c = c.getCause();
            }

            alert(Alert.AlertType.ERROR, "DB init failed:\n" + msg);

            Platform.exit();
            return;
        }

        try {
            userRepo = new UserRepository();
            oblRepo = new ObligationRepository();
            accRepo = new AccountRepository();
            friendRequestRepo = new FriendRequestRepository(Jpa.em());
            System.out.println("S2.2 repositories init ok");
        } catch (Exception ex) {
            ex.printStackTrace();
            alert(Alert.AlertType.ERROR, "Repository init failed: " + ex.getMessage());
        }

        try {
            ensureAdminAccount();
            System.out.println("S3 ensureAdmin ok");
        } catch (Exception e) {
            e.printStackTrace();
            System.out.println("S3 ensureAdmin FAILED: " + e.getMessage());
        }

        System.out.println("S4 build scenes...");
        loginScene = buildLoginScene(stage);
        System.out.println("S5 loginScene ok");
        adminScene = buildAdminScene();
        System.out.println("S6 adminScene ok");
        userScene  = buildUserScene();
        System.out.println("S7 userScene ok");

        stage.setTitle("PeerPay");
        stage.setScene(loginScene);
        stage.centerOnScreen();
        stage.show();
        System.out.println("S8 stage.show() called");

        new Thread(() -> {
            com.peerpay.net.SqlServer srv = new com.peerpay.net.SqlServer(5555, cfg);
            srv.start();
        }, "SqlServerThread").start();

        Platform.runLater(() -> {
            System.out.println("S9 runLater DB load...");
            try {
                users.setAll(userRepo.findAll());
                obligations.setAll(oblRepo.findAll());
                System.out.println("S10 DB load ok");
                toast("Loaded from database");
            } catch (Exception ex) {
                ex.printStackTrace();
                alert(Alert.AlertType.ERROR, "DB load failed: " + ex.getMessage());
            }
        });
    }

    public static void main(String[] args) {
        launch(args);
    }
}
