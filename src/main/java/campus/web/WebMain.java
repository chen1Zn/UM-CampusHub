package campus.web;

import campus.CampusSystem;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.Scanner;

/**
 * Starts the web version directly (handy in IntelliJ / NetBeans: right-click, Run).
 * Loads the data, starts the local web server and opens the page in the default browser.
 */
public class WebMain {

    /**
     * Starts the web version.
     * @param args not used
     */
    public static void main(String[] args) {
        CampusSystem system = new CampusSystem();
        system.loadAll();
        run(system, new Scanner(System.in));
    }

    /**
     * Starts the server, opens the browser and keeps running until the user types q.
     * @param system the loaded backend
     * @param sc Scanner on System.in (used to stop the server)
     */
    public static void run(CampusSystem system, Scanner sc) {
        WebServer web = new WebServer(system);
        String url;
        try {
            url = web.start(8080);
        } catch (IOException e) {
            System.out.println("Could not start the web server: " + e.getMessage());
            return;
        }
        System.out.println("Web interface running at " + url);
        openBrowser(url);
        System.out.println("Open the address above in your browser if it did not open by itself.");
        System.out.println("Type q and press Enter to stop the server.");
        while (sc.hasNextLine()) {
            if (sc.nextLine().trim().equalsIgnoreCase("q")) {
                break;
            }
        }
        web.stop();
        System.out.println("Server stopped. All data is already saved in the data/ folder.");
        System.exit(0);
    }

    /** Opens the address in the default browser when the computer supports it. */
    private static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
            }
        } catch (Exception e) {
            System.out.println("(Could not open the browser automatically: " + e.getMessage() + ")");
        }
    }
}
