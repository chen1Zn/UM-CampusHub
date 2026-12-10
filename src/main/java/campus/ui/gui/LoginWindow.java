package campus.ui.gui;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.model.User;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * First window of the GUI: login with matric number / staff ID and password,
 * or register a new student account.
 */
public class LoginWindow extends JFrame {
    private final CampusSystem system;
    private final JTextField idField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);

    /** Builds and shows the login window. */
    public LoginWindow(CampusSystem system) {
        super("UM Campus Service Platform - Login");
        this.system = system;

        JLabel heading = new JLabel("UM Campus Service Platform", SwingConstants.CENTER);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 18f));
        JLabel sub = new JLabel("CampusFind · StudySpace · CampusFix · CampusDesk", SwingConstants.CENTER);

        JPanel top = new JPanel(new GridLayout(2, 1));
        top.add(heading);
        top.add(sub);

        JPanel form = new JPanel(new GridLayout(2, 2, 8, 8));
        form.add(new JLabel("Matric number / staff ID"));
        form.add(idField);
        form.add(new JLabel("Password"));
        form.add(passwordField);

        JButton loginButton = new JButton("Login");
        JButton registerButton = new JButton("Register (student)");
        loginButton.addActionListener(e -> doLogin());
        passwordField.addActionListener(e -> doLogin());
        registerButton.addActionListener(e -> doRegister());
        JPanel buttons = new JPanel();
        buttons.add(loginButton);
        buttons.add(registerButton);

        JPanel content = new JPanel(new BorderLayout(10, 14));
        content.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));
        content.add(top, BorderLayout.NORTH);
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        pack();
        setLocationRelativeTo(null);
        setVisible(true);
    }

    /** Tries to log in and opens the main window on success. */
    private void doLogin() {
        try {
            User user = system.getAuth().login(idField.getText(), new String(passwordField.getPassword()));
            new MainWindow(system, user);
            dispose();
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Asks for the new student's details and registers the account. */
    private void doRegister() {
        String[] v = GuiUtil.askFields(this, "Register a student account",
                new String[]{"Matric number", "Full name", "Password (min 4)", "Residential college / hostel"},
                null);
        if (v == null) {
            return;
        }
        try {
            system.getAuth().registerStudent(v[0], v[1], v[2], v[3]);
            GuiUtil.showInfo(this, "Registered. You can log in now.");
            idField.setText(v[0].trim());
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }
}
