package finalproject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Locale;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Small helpers shared by all screens. */
public final class UiUtil {

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String CSS = String.join("\n",
            ".root { -fx-font-family: 'Segoe UI', Arial, sans-serif; -fx-font-size: 13px; -fx-base: #f3f6f9; }",
            ".top-bar { -fx-background-color: #0b5c8a; -fx-padding: 10 16; }",
            ".top-bar .label { -fx-text-fill: white; }",
            ".app-name { -fx-font-size: 18px; -fx-font-weight: bold; }",
            ".title { -fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0b5c8a; }",
            ".subtitle { -fx-text-fill: #667788; }",
            ".card { -fx-background-color: white; -fx-background-radius: 8; -fx-padding: 14;"
                    + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.13), 8, 0, 0, 2); }",
            ".stat-value { -fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: #0b78b8; }",
            ".stat-name { -fx-text-fill: #667788; }",
            ".primary { -fx-background-color: #0b78b8; -fx-text-fill: white; -fx-font-weight: bold;"
                    + " -fx-background-radius: 5; -fx-cursor: hand; }",
            ".primary:hover { -fx-background-color: #0a68a0; }",
            ".danger { -fx-background-color: #c0392b; -fx-text-fill: white; -fx-background-radius: 5; -fx-cursor: hand; }",
            ".danger:hover { -fx-background-color: #a93226; }",
            ".low-row { -fx-background-color: #fdecea; }",
            ".status-bar { -fx-background-color: #e3e9ee; -fx-padding: 5 12; }",
            ".error-text { -fx-text-fill: #c0392b; }",
            ".login-card { -fx-background-color: white; -fx-background-radius: 12; -fx-padding: 28;"
                    + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 16, 0, 0, 4); }");

    private UiUtil() { }

    // ---------- text / numbers ----------

    public static String money(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static String required(String label, String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(label, label + " is required.");
        }
        return value.trim();
    }

    public static double number(String label, String text, double min) {
        double v;
        try {
            v = Double.parseDouble(required(label, text));
        } catch (NumberFormatException e) {
            throw new ValidationException(label, label + " must be a number.");
        }
        if (Double.isNaN(v) || Double.isInfinite(v) || v < min) {
            throw new ValidationException(label, label + " must be at least " + min + ".");
        }
        return v;
    }

    public static int integer(String label, String text, int min) {
        int v;
        try {
            v = Integer.parseInt(required(label, text));
        } catch (NumberFormatException e) {
            throw new ValidationException(label, label + " must be a whole number.");
        }
        if (v < min) {
            throw new ValidationException(label, label + " must be at least " + min + ".");
        }
        return v;
    }

    public static String messageOf(Throwable t) {
        if (t instanceof HospitalException) {
            return ((HospitalException) t).getUserMessage();
        }
        if (t instanceof DateTimeParseException) {
            return "Invalid date/time. Times must look like 09:00.";
        }
        return t.getMessage() == null ? t.toString() : t.getMessage();
    }

    // ---------- dialogs ----------

    public static void error(String message) {
        Alert a = new Alert(Alert.AlertType.ERROR, message);
        a.setTitle("Error");
        a.setHeaderText(null);
        a.showAndWait();
    }

    public static void info(String message) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, message);
        a.setTitle("Information");
        a.setHeaderText(null);
        a.showAndWait();
    }

    public static boolean confirm(String message) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        a.setTitle("Please confirm");
        a.setHeaderText(null);
        return a.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
    }

    /** Runs an action; any failure is shown to the user instead of crashing the screen. */
    public static boolean attempt(Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            error(messageOf(e));
            return false;
        }
    }

    /**
     * OK/Cancel dialog. onOk runs when OK is pressed; if it throws, the message is shown
     * and the dialog stays open so the user can fix the input.
     */
    public static boolean formDialog(String title, Node content, Runnable onOk) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(title);
        d.getDialogPane().setContent(content);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button ok = (Button) d.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            try {
                onOk.run();
            } catch (RuntimeException e) {
                error(messageOf(e));
                ev.consume();
            }
        });
        return d.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    // ---------- widgets ----------

    public static Label title(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("title");
        return l;
    }

    public static Label subtitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("subtitle");
        return l;
    }

    public static Button button(String text, Runnable action) {
        Button b = new Button(text);
        b.setOnAction(e -> attempt(action));
        return b;
    }

    public static Button primary(String text, Runnable action) {
        Button b = button(text, action);
        b.getStyleClass().add("primary");
        return b;
    }

    public static Button danger(String text, Runnable action) {
        Button b = button(text, action);
        b.getStyleClass().add("danger");
        return b;
    }

    public static HBox bar(Node... nodes) {
        HBox box = new HBox(8, nodes);
        box.setPadding(new Insets(2, 0, 2, 0));
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return box;
    }

    public static VBox card(Node... nodes) {
        VBox box = new VBox(8, nodes);
        box.getStyleClass().add("card");
        return box;
    }

    /** rows = label1, node1, label2, node2, ... */
    public static GridPane form(Object... rows) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.setPadding(new Insets(10));
        for (int i = 0, r = 0; i + 1 < rows.length; i += 2, r++) {
            g.add(new Label((String) rows[i]), 0, r);
            g.add((Node) rows[i + 1], 1, r);
        }
        return g;
    }

    public static <T> TableView<T> table() {
        TableView<T> t = new TableView<>();
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label("Nothing to show"));
        VBox.setVgrow(t, Priority.ALWAYS);
        return t;
    }

    public static <T> TableColumn<T, String> col(String title, Function<T, String> value, double width) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new ReadOnlyStringWrapper(value.apply(cd.getValue())));
        c.setPrefWidth(width);
        return c;
    }

    public static <T> ComboBox<T> combo(Collection<T> items, Function<T, String> label) {
        ComboBox<T> cb = new ComboBox<>(FXCollections.observableArrayList(items));
        cb.setConverter(new StringConverter<T>() {
            @Override
            public String toString(T t) {
                return t == null ? "" : label.apply(t);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        });
        cb.setPrefWidth(300);
        return cb;
    }

    /** Applies the application style sheet to a scene. */
    public static void style(Scene scene) {
        try {
            Path p = Files.createTempFile("hospital-style", ".css");
            Files.writeString(p, CSS);
            p.toFile().deleteOnExit();
            scene.getStylesheets().add(p.toUri().toString());
        } catch (IOException e) {
            // the application still works without the style sheet
        }
    }
}
