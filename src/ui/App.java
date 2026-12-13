package ui;

import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import model.User;

import java.io.File;
import java.net.URL;

/** JavaFX entry point and tiny "router" that swaps the root of the single window. */
public class App extends Application {

    private static Stage stage;
    private static String cssUrl;
    private static boolean lightTheme;

    @Override
    public void start(Stage primary) {
        stage = primary;
        showLogin();
        primary.show();
    }

    public static void showLogin() {
        show(new LoginView().getRoot(), 480, 600, "Smart City EV Charging - Login");
    }

    public static void showUser(User u) {
        show(new UserDashboardView(u).getRoot(), 1480, 920, "EV Charging - User Dashboard");
    }

    public static void showAdmin(User u) {
        show(new AdminDashboardView(u).getRoot(), 1480, 920, "EV Charging - Admin Dashboard");
    }

    private static void show(Parent root, double w, double h, String title) {
        Scene scene = new Scene(root, w, h);
        scene.getStylesheets().add(css());
        applyTheme(scene);
        stage.setScene(scene);
        stage.setTitle(title);
        stage.sizeToScene();
        stage.setMinWidth(w < 600 ? w : 1120);
        stage.setMinHeight(h < 700 ? h : 720);
        stage.centerOnScreen();
    }

    /** Switches the presentation theme for the current JavaFX window. */
    public static void toggleTheme() {
        lightTheme = !lightTheme;
        if (stage != null && stage.getScene() != null) applyTheme(stage.getScene());
    }

    private static void applyTheme(Scene scene) {
        Parent root = scene.getRoot();
        root.getStyleClass().removeAll("dark-theme", "light-theme");
        root.getStyleClass().add(lightTheme ? "light-theme" : "dark-theme");
    }

    /** Applies the shared stylesheet to dialogs/alerts. */
    public static void style(DialogPane pane) {
        pane.getStylesheets().add(css());
    }

    /** Loads style.css from the classpath, or falls back to ./resources/style.css. */
    private static synchronized String css() {
        if (cssUrl == null) {
            URL u = App.class.getResource("/style.css");
            cssUrl = (u != null) ? u.toExternalForm() : new File("resources/style.css").toURI().toString();
        }
        return cssUrl;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
