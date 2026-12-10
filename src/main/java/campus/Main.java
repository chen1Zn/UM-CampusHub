package campus;

import campus.ui.console.ConsoleIO;
import campus.ui.console.ConsoleMenu;
import campus.ui.gui.LoginWindow;
import campus.web.WebMain;
import java.util.Scanner;
import javax.swing.SwingUtilities;

/**
 * Entry point. Loads all data, then lets the user choose the web interface (the main GUI,
 * opened in the browser), the Scanner text menu, or the classic Swing window.
 * All three use the same CampusSystem backend.
 */
public class Main {
    /**
     * Starts the program.
     * @param args not used
     */
    public static void main(String[] args) {
        CampusSystem system = new CampusSystem();
        system.loadAll();
        Scanner sc = new Scanner(System.in);
        System.out.println("=== UM Campus Service Platform ===");
        System.out.println("1. Web interface in the browser (recommended)");
        System.out.println("2. Text menu");
        System.out.println("3. Classic window (Swing)");
        int mode = ConsoleIO.readMenuChoice(sc, "Choose mode: ", 1, 3);
        if (mode == 1) {
            WebMain.run(system, sc);
        } else if (mode == 2) {
            new ConsoleMenu(system, sc).run();
        } else {
            useNimbusLook();
            SwingUtilities.invokeLater(() -> new LoginWindow(system));
        }
    }

    /**
     * Switches Swing to the built-in Nimbus look and feel (part of the JDK, no extra library).
     * If Nimbus is not available, the default look is kept.
     */
    private static void useNimbusLook() {
        try {
            javax.swing.UIManager.LookAndFeelInfo[] looks = javax.swing.UIManager.getInstalledLookAndFeels();
            for (int i = 0; i < looks.length; i++) {
                if (looks[i].getName().equals("Nimbus")) {
                    javax.swing.UIManager.setLookAndFeel(looks[i].getClassName());
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("Note: Nimbus look and feel not available, using the default look.");
        }
    }
}
