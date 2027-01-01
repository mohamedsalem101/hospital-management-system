package finalproject;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Entry point of the JavaFX application: login screen + role based main window. */
public class HospitalApp extends Application {

    private AppContext ctx;
    private Stage stage;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        stage.setTitle("Hospital Management System");
        try {
            ctx = new AppContext();
        } catch (RuntimeException e) {
            UiUtil.error("The application could not start:\n" + UiUtil.messageOf(e));
            Platform.exit();
            return;
        }
        showLogin();
        stage.show();
    }

    // ===================== login =====================

    private void showLogin() {
        Label name = new Label("Hospital Management System");
        name.getStyleClass().add("title");
        Label sub = UiUtil.subtitle("Please sign in to continue");

        TextField username = new TextField();
        username.setPromptText("Username");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Label error = new Label();
        error.getStyleClass().add("error-text");

        Button login = new Button("Sign in");
        login.getStyleClass().add("primary");
        login.setDefaultButton(true);
        login.setMaxWidth(Double.MAX_VALUE);
        Runnable doLogin = () -> {
            try {
                ctx.authenticate(username.getText(), password.getText()).ifPresentOrElse(
                        this::showMain, () -> error.setText("Wrong username or password, or the account is inactive."));
            } catch (RuntimeException e) {
                error.setText(UiUtil.messageOf(e));
            }
        };
        login.setOnAction(e -> doLogin.run());

        Label hint = UiUtil.subtitle("Demo accounts (first run):\n"
                + "admin / admin123      reception / reception123\n"
                + "dr.ahmed / doctor123  dr.sara / doctor123\n"
                + "pharmacy / pharmacy123  accounts / accounts123");

        VBox card = new VBox(12, name, sub, username, password, login, error, hint);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(380);
        card.setAlignment(Pos.CENTER_LEFT);

        StackPane root = new StackPane(card);
        root.setStyle("-fx-background-color: linear-gradient(to bottom right, #0b5c8a, #4aa3d4);");
        Scene scene = new Scene(root, 620, 560);
        UiUtil.style(scene);
        stage.setScene(scene);
        stage.centerOnScreen();
        username.requestFocus();
    }

    // ===================== main window =====================

    private void showMain(User user) {
        Label status = new Label("Welcome, " + user.getFullName());
        HBox statusBar = new HBox(status);
        statusBar.getStyleClass().add("status-bar");

        // live feedback in the status bar (Observer pattern: EventBus listener)
        HospitalEventListener statusListener = ev -> Platform.runLater(() -> status.setText(ev.describe()));
        ctx.bus.subscribe(HospitalEvent.class, statusListener);
        ctx.lowStock.setAlertSink(msg -> Platform.runLater(() -> status.setText("WARNING - " + msg)));

        Label app = new Label("Hospital Management System");
        app.getStyleClass().add("app-name");
        Label who = new Label(user.getFullName() + "  (" + user.getRole() + ")");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button logout = new Button("Log out");
        logout.setOnAction(e -> {
            ctx.bus.unsubscribe(statusListener);
            ctx.lowStock.setAlertSink(null);
            ctx.dashboard.setOnChange(null);
            showLogin();
        });
        HBox top = new HBox(12, app, spacer, who, logout);
        top.setAlignment(Pos.CENTER_LEFT);
        top.getStyleClass().add("top-bar");

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        addTab(tabs, "Dashboard", new DashboardPanel(ctx));
        if (user.hasPermission(Permission.MANAGE_USERS) || user.hasPermission(Permission.MANAGE_DEPARTMENTS)) {
            addTab(tabs, "Administration", new AdminPanel(ctx, user));
        }
        if (user.hasPermission(Permission.BOOK_APPOINTMENT) || user.hasPermission(Permission.MANAGE_QUEUE)) {
            addTab(tabs, "Reception", new ReceptionPanel(ctx));
        }
        if (user instanceof Doctor && user.hasPermission(Permission.CONDUCT_CONSULTATION)) {
            addTab(tabs, "Consultations", new DoctorPanel(ctx, (Doctor) user));
        }
        if (user.hasPermission(Permission.DISPENSE_MEDICATION)) {
            addTab(tabs, "Pharmacy", new PharmacyPanel(ctx));
        }
        if (user.hasPermission(Permission.RECORD_PAYMENT)) {
            addTab(tabs, "Billing", new BillingPanel(ctx));
        }
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (b != null && b.getContent() instanceof BasePane) {
                ((BasePane) b.getContent()).refresh();
            }
        });

        BorderPane root = new BorderPane(tabs);
        root.setTop(top);
        root.setBottom(statusBar);
        BorderPane.setMargin(tabs, new Insets(0));

        Scene scene = new Scene(root, 1280, 800);
        UiUtil.style(scene);
        stage.setScene(scene);
        stage.centerOnScreen();
    }

    private static void addTab(TabPane tabs, String title, BasePane pane) {
        tabs.getTabs().add(new Tab(title, pane));
    }

    public static void main(String[] args) {
        launch(args);
    }
}
