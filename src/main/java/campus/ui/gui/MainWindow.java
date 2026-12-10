package campus.ui.gui;

import campus.CampusSystem;
import campus.model.Admin;
import campus.model.User;
import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;

/**
 * Main GUI window after login: one tab per module, plus My Records (students)
 * or Reports (admins), and a Logout button.
 */
public class MainWindow extends JFrame {
    private final CampusSystem system;
    private final User user;

    /** Builds and shows the window for the logged-in user. */
    public MainWindow(CampusSystem system, User user) {
        super("UM Campus Service Platform - " + user.getWelcomeMessage());
        this.system = system;
        this.user = user;

        JLabel welcome = new JLabel(user.getWelcomeMessage());
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD, 14f));
        JButton logout = new JButton("Logout");
        logout.addActionListener(e -> {
            dispose();
            new LoginWindow(system);
        });
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        header.add(welcome, BorderLayout.WEST);
        header.add(logout, BorderLayout.EAST);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("CampusFind", new CampusFindPanel(system, user));
        tabs.addTab("StudySpace", new StudySpacePanel(system, user));
        tabs.addTab("CampusFix", new CampusFixPanel(system, user));
        tabs.addTab("CampusDesk", new CampusDeskPanel(system, user));
        if (user instanceof Admin) {
            tabs.addTab("Reports", buildReportsPanel());
        } else {
            MyRecordsPanel records = new MyRecordsPanel(system, user);
            tabs.addTab("My Records", records);
            tabs.addChangeListener(e -> {
                if (tabs.getSelectedComponent() == records) {
                    records.refresh();
                }
            });
        }

        setLayout(new BorderLayout());
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(980, 620);
        setLocationRelativeTo(null);
        setVisible(true);
    }

    /** Admin tab with one button that exports every module report. */
    private JPanel buildReportsPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JTextArea output = new JTextArea();
        output.setEditable(false);
        JButton export = new JButton("Export all reports");
        export.addActionListener(e -> {
            String[] paths = system.exportAllReports();
            StringBuilder sb = new StringBuilder("Reports written:\n");
            for (int i = 0; i < paths.length; i++) {
                sb.append("  ").append(paths[i]).append('\n');
            }
            sb.append('\n').append("CampusFind\n").append(system.getFind().buildReport()).append("\n\n");
            sb.append("StudySpace\n").append(system.getStudy().buildReport()).append("\n\n");
            sb.append("CampusFix\n").append(system.getFix().buildReport()).append("\n\n");
            sb.append("CampusDesk\n").append(system.getDesk().buildReport()).append('\n');
            output.setText(sb.toString());
            output.setCaretPosition(0);
        });
        JPanel top = new JPanel(new BorderLayout());
        top.add(new JLabel("Each report is saved as reports/report_<module>_<date>.txt"), BorderLayout.CENTER);
        top.add(export, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(output), BorderLayout.CENTER);
        return panel;
    }
}
