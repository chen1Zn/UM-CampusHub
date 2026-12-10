package campus;

import campus.ui.gui.LoginWindow;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Shortcut entry point that opens the Swing GUI directly, without the mode question.
 * Uses the same CampusSystem backend as Main (and the text menu).
 */
public class
GuiMain {
    /**
     * Loads all data and opens the login window.
     * @param args not used
     */
    public static void main(String[] args) {
        CampusSystem system = new CampusSystem();
        system.loadAll();
        try {
            UIManager.LookAndFeelInfo[] looks = UIManager.getInstalledLookAndFeels();
            for (int i = 0; i < looks.length; i++) {
                if (looks[i].getName().equals("Nimbus")) {
                    UIManager.setLookAndFeel(looks[i].getClassName());
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("Note: Nimbus look and feel not available, using the default look.");
        }
        SwingUtilities.invokeLater(() -> new LoginWindow(system));
    }
}
