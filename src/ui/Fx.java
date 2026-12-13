package ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.animation.FadeTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

/** Shared JavaFX helpers: dialogs, table columns, stat cards. */
public final class Fx {

    public static final String RUPEE = "\u20B9";
    public static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm");

    private Fx() { }

    public static String money(double v) { return String.format("%s%.2f", RUPEE, v); }

    // ------------------------------------------------------------------ dialogs

    private static void alert(Alert.AlertType type, String title, String msg) {
        Alert a = new Alert(type, msg, ButtonType.OK);
        a.setTitle(title);
        a.setHeaderText(null);
        a.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        App.style(a.getDialogPane());
        a.showAndWait();
    }

    public static void error(String msg) { alert(Alert.AlertType.ERROR, "Error", msg); }
    public static void warn(String msg)  { alert(Alert.AlertType.WARNING, "Please Note", msg); }
    public static void info(String msg)  { alert(Alert.AlertType.INFORMATION, "Information", msg); }

    public static boolean confirm(String msg) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, msg, ButtonType.YES, ButtonType.NO);
        a.setTitle("Please Confirm");
        a.setHeaderText(null);
        a.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        App.style(a.getDialogPane());
        return a.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    /** Default error handler used by Async: friendly text for SQL errors, message otherwise. */
    public static void showThrowable(Throwable t) {
        if (t instanceof SQLException) {
            SQLException e = (SQLException) t;
            String hint = (e.getSQLState() != null && e.getSQLState().startsWith("08"))
                    ? "\n\nCheck that MySQL is running and the URL/user/password are correct." : "";
            error("Database error: " + e.getMessage() + hint);
        } else {
            error(t.getMessage() == null ? t.toString() : t.getMessage());
        }
    }

    // ------------------------------------------------------------------ tables

    public static <T> TableView<T> table(String placeholder) {
        TableView<T> t = new TableView<>();
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label(placeholder));
        return t;
    }

    public static <T> TableColumn<T, String> col(String title, Function<T, String> getter) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new SimpleStringProperty(getter.apply(cd.getValue())));
        return c;
    }

    /** Column whose text is colour-coded: green (AVAILABLE/ACTIVE/CONFIRMED...) or red (MAINTENANCE/CANCELLED). */
    public static <T> TableColumn<T, String> statusCol(String title, Function<T, String> getter) {
        TableColumn<T, String> c = col(title, getter);
        c.setCellFactory(tc -> new TableCell<T, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("status-good", "status-bad", "status-neutral");
                if (empty || item == null) { setText(null); return; }
                setText(item);
                String u = item.toUpperCase();
                if (u.equals("AVAILABLE") || u.equals("ACTIVE") || u.equals("CONFIRMED")) getStyleClass().add("status-good");
                else if (u.equals("MAINTENANCE") || u.equals("CANCELLED")) getStyleClass().add("status-bad");
                else getStyleClass().add("status-neutral");
            }
        });
        return c;
    }

    /** Typing a value in an editable Spinner only counts once committed; do it when focus is lost. */
    public static void commitOnFocusLost(Spinner<?> s) {
        s.setEditable(true);
        s.focusedProperty().addListener((o, was, is) -> {
            if (!is) {
                try { s.increment(0); } catch (RuntimeException ignored) { /* invalid text: keep old value */ }
            }
        });
    }

    // ------------------------------------------------------------------ widgets

    /** Small KPI tile: title on top, big value below. */
    public static class StatCard extends VBox {
        private final Label value = new Label("-");

        public StatCard(String title) {
            super(2);
            Label t = new Label(title);
            t.getStyleClass().add("stat-title");
            value.getStyleClass().add("stat-value");
            getStyleClass().add("stat-card");
            getChildren().addAll(t, value);
            addHoverMotion(this);
            animateEntrance(this, 80);
        }

        public void set(String v) { value.setText(v); }
    }

    /** Small decorative lift on hover; does not affect layout or actions. */
    public static void addHoverMotion(Region node) {
        node.setOnMouseEntered(e -> {
            TranslateTransition lift = new TranslateTransition(Duration.millis(150), node);
            lift.setToY(-3);
            lift.play();
        });
        node.setOnMouseExited(e -> {
            TranslateTransition settle = new TranslateTransition(Duration.millis(170), node);
            settle.setToY(0);
            settle.play();
        });
    }

    /** Fades and lifts a dashboard section into place once it has been built. */
    public static void animateEntrance(Region node, double delayMillis) {
        node.setOpacity(0);
        node.setTranslateY(10);
        javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(Duration.millis(delayMillis));
        delay.setOnFinished(e -> {
            FadeTransition fade = new FadeTransition(Duration.millis(320), node);
            fade.setFromValue(0);
            fade.setToValue(1);
            TranslateTransition rise = new TranslateTransition(Duration.millis(320), node);
            rise.setFromY(10);
            rise.setToY(0);
            fade.play();
            rise.play();
        });
        delay.play();
    }
}
