package ui;

import dao.UserDAO;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;

import java.sql.SQLIntegrityConstraintViolationException;

/** Login screen: User / Admin role switch, credentials, and self-registration. */
public class LoginView {

    private final UserDAO userDao = new UserDAO();
    private final StackPane root = new StackPane();

    private final ToggleButton userToggle = new ToggleButton("User");
    private final ToggleButton adminToggle = new ToggleButton("Admin");
    private final TextField usernameField = new TextField();
    private final PasswordField passwordField = new PasswordField();
    private final Button loginBtn = new Button("Login");
    private final ProgressIndicator busy = new ProgressIndicator();
    private final Label errorLabel = new Label();

    public LoginView() {
        root.getStyleClass().add("login-bg");

        Label title = new Label("\u26A1 EV Charging");
        title.getStyleClass().add("login-title");
        Label sub = new Label("Station locator & booking system");
        sub.getStyleClass().add("login-sub");

        ToggleGroup group = new ToggleGroup();
        userToggle.setToggleGroup(group);
        adminToggle.setToggleGroup(group);
        userToggle.getStyleClass().add("role-toggle");
        adminToggle.getStyleClass().add("role-toggle");
        userToggle.setSelected(true);
        // Never allow "nothing selected": re-select the old toggle if the user clicks the active one.
        group.selectedToggleProperty().addListener((o, oldT, newT) -> { if (newT == null) oldT.setSelected(true); });
        HBox roles = new HBox(8, userToggle, adminToggle);
        roles.setAlignment(Pos.CENTER);

        usernameField.setPromptText("Username");
        passwordField.setPromptText("Password");
        usernameField.setOnAction(e -> passwordField.requestFocus());
        passwordField.setOnAction(e -> doLogin());

        loginBtn.getStyleClass().add("primary-button");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setDefaultButton(true);
        loginBtn.setOnAction(e -> doLogin());

        busy.setMaxSize(22, 22);
        busy.setVisible(false);
        busy.managedProperty().bind(busy.visibleProperty());   // takes no space while hidden
        HBox loginRow = new HBox(10, loginBtn, busy);
        loginRow.setAlignment(Pos.CENTER);
        HBox.setHgrow(loginBtn, javafx.scene.layout.Priority.ALWAYS);

        Button registerBtn = new Button("New here? Register an account");
        registerBtn.getStyleClass().add("link-button");
        registerBtn.setOnAction(e -> doRegister());

        errorLabel.getStyleClass().add("error-text");
        errorLabel.setWrapText(true);

        VBox card = new VBox(12, title, sub, roles, usernameField, passwordField, loginRow, errorLabel, registerBtn);
        card.getStyleClass().addAll("card", "login-card");
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(380);
        card.setMaxHeight(VBox.USE_PREF_SIZE);
        root.getChildren().add(card);
        Button theme = new Button("◐ Theme");
        theme.getStyleClass().add("logout-button");
        theme.setOnAction(e -> App.toggleTheme());
        StackPane.setAlignment(theme, Pos.TOP_RIGHT);
        root.getChildren().add(theme);
        root.setPadding(new Insets(24));
    }

    public StackPane getRoot() { return root; }

    private void setBusy(boolean b) {
        busy.setVisible(b);
        loginBtn.setDisable(b);
    }

    private void doLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        if (username.isEmpty() || password.isEmpty()) {
            errorLabel.setText("Please enter both username and password.");
            return;
        }
        errorLabel.setText("");
        String role = adminToggle.isSelected() ? "ADMIN" : "USER";
        setBusy(true);
        Async.run(() -> userDao.authenticate(username, password, role),
                user -> {
                    setBusy(false);
                    if (user == null) errorLabel.setText("Invalid credentials for the " + role + " role.");
                    else if (user.isAdmin()) App.showAdmin(user);
                    else App.showUser(user);
                },
                err -> { setBusy(false); Fx.showThrowable(err); });
    }

    private void doRegister() {
        Dialog<String[]> d = new Dialog<>();
        d.setTitle("Register New User");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        App.style(d.getDialogPane());

        TextField name = new TextField();
        TextField uname = new TextField();
        PasswordField pw = new PasswordField();
        PasswordField pw2 = new PasswordField();
        GridPane g = new GridPane();
        g.setHgap(10); g.setVgap(10); g.setPadding(new Insets(10));
        g.addRow(0, new Label("Full name"), name);
        g.addRow(1, new Label("Username"), uname);
        g.addRow(2, new Label("Password (min 6)"), pw);
        g.addRow(3, new Label("Confirm password"), pw2);
        Label err = new Label();
        err.getStyleClass().add("error-text");
        d.getDialogPane().setContent(new VBox(8, g, err));

        final String[][] holder = new String[1][];
        ((Button) d.getDialogPane().lookupButton(ButtonType.OK)).addEventFilter(ActionEvent.ACTION, ev -> {
            String full = name.getText().trim(), user = uname.getText().trim(), pass = pw.getText();
            String problem = null;
            if (full.isEmpty() || user.isEmpty()) problem = "Full name and username are required.";
            else if (!user.matches("[A-Za-z0-9_.]{3,30}")) problem = "Username: 3-30 letters, digits, '_' or '.'.";
            else if (pass.length() < 6) problem = "Password must be at least 6 characters.";
            else if (!pass.equals(pw2.getText())) problem = "Passwords do not match.";
            if (problem != null) { err.setText(problem); ev.consume(); }
            else holder[0] = new String[]{full, user, pass};
        });
        d.setResultConverter(bt -> bt == ButtonType.OK ? holder[0] : null);

        d.showAndWait().ifPresent(v -> Async.run(
                () -> { userDao.register(v[1], v[2], v[0]); return Boolean.TRUE; },
                ok -> {
                    Fx.info("Account created. You can now log in as '" + v[1] + "'.");
                    usernameField.setText(v[1]);
                    passwordField.clear();
                    passwordField.requestFocus();
                },
                e -> {
                    if (e instanceof SQLIntegrityConstraintViolationException) Fx.error("That username is already taken.");
                    else Fx.showThrowable(e);
                }));
    }
}
