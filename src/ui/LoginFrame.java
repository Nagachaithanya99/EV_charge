package ui;

import dao.UserDAO;
import model.User;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;

/** Entry point: login as User or Admin (or register a new user account). */
public class LoginFrame extends JFrame {
    private static final long serialVersionUID = 1L;

    private final UserDAO userDao = new UserDAO();
    private final JRadioButton userRadio = new JRadioButton("User", true);
    private final JRadioButton adminRadio = new JRadioButton("Admin");
    private final JTextField usernameField = new JTextField(16);
    private final JPasswordField passwordField = new JPasswordField(16);

    public LoginFrame() {
        super("Smart City EV Charging - Login");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JLabel title = new JLabel("EV Charging Station Locator & Booking", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        title.setBorder(BorderFactory.createEmptyBorder(14, 10, 6, 10));

        ButtonGroup group = new ButtonGroup();
        group.add(userRadio);
        group.add(adminRadio);
        JPanel rolePanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        rolePanel.add(new JLabel("Login as:"));
        rolePanel.add(userRadio);
        rolePanel.add(adminRadio);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.setBorder(BorderFactory.createEmptyBorder(6, 24, 6, 24));
        form.add(new JLabel("Username:"));
        form.add(usernameField);
        form.add(new JLabel("Password:"));
        form.add(passwordField);

        JButton loginBtn = new JButton("Login");
        JButton registerBtn = new JButton("Register (User)");
        loginBtn.addActionListener(e -> doLogin());
        registerBtn.addActionListener(e -> doRegister());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        buttons.add(loginBtn);
        buttons.add(registerBtn);

        JPanel center = new JPanel(new BorderLayout());
        center.add(rolePanel, BorderLayout.NORTH);
        center.add(form, BorderLayout.CENTER);
        center.add(buttons, BorderLayout.SOUTH);

        add(title, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        getRootPane().setDefaultButton(loginBtn);
        pack();
        setLocationRelativeTo(null);
    }

    private void doLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        if (username.isEmpty() || password.isEmpty()) {
            UiUtil.warn(this, "Please enter both username and password.");
            return;
        }
        String role = adminRadio.isSelected() ? "ADMIN" : "USER";
        try {
            User user = userDao.authenticate(username, password, role);
            if (user == null) {
                UiUtil.error(this, "Invalid credentials for role " + role + ".");
                return;
            }
            if (user.isAdmin()) new AdminDashboardFrame(user).setVisible(true);
            else new UserDashboardFrame(user).setVisible(true);
            dispose();
        } catch (SQLException ex) {
            UiUtil.dbError(this, ex);
        }
    }

    private void doRegister() {
        JTextField name = new JTextField();
        JTextField uname = new JTextField();
        JPasswordField pw = new JPasswordField();
        JPasswordField pw2 = new JPasswordField();
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Full name:")); p.add(name);
        p.add(new JLabel("Username:")); p.add(uname);
        p.add(new JLabel("Password (min 6):")); p.add(pw);
        p.add(new JLabel("Confirm password:")); p.add(pw2);

        if (JOptionPane.showConfirmDialog(this, p, "Register New User",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;

        String full = name.getText().trim();
        String user = uname.getText().trim();
        String pass = new String(pw.getPassword());
        if (full.isEmpty() || user.isEmpty()) { UiUtil.warn(this, "Full name and username are required."); return; }
        if (!user.matches("[A-Za-z0-9_.]{3,30}")) {
            UiUtil.warn(this, "Username must be 3-30 characters: letters, digits, '_' or '.'."); return;
        }
        if (pass.length() < 6) { UiUtil.warn(this, "Password must be at least 6 characters."); return; }
        if (!pass.equals(new String(pw2.getPassword()))) { UiUtil.warn(this, "Passwords do not match."); return; }
        try {
            userDao.register(user, pass, full);
            UiUtil.info(this, "Account created. You can now log in as '" + user + "'.");
            usernameField.setText(user);
            passwordField.setText("");
        } catch (SQLIntegrityConstraintViolationException dup) {
            UiUtil.error(this, "That username is already taken.");
        } catch (SQLException ex) {
            UiUtil.dbError(this, ex);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
