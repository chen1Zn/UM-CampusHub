package campus.web;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.CampusRecord;
import campus.model.Student;
import campus.model.User;
import campus.util.FileManager;
import campus.util.Validator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.Executors;

/**
 * The web front end's connection to the Java backend.
 * Uses the HTTP server that comes with the JDK (com.sun.net.httpserver, no extra library) and only
 * listens on this computer (127.0.0.1).
 * <ul>
 *   <li>/ and other paths: the page files in the web/ folder (HTML, CSS, JavaScript)</li>
 *   <li>/map.png: the campus map image data/campus_map.png</li>
 *   <li>/api/...: actions; each one calls the same CampusSystem services as the text menu
 *       and answers in JSON</li>
 * </ul>
 * All program logic stays in the Java services; the web page only shows data and sends forms.
 */
public class WebServer {

    /** Folder with index.html, app.css and app.js. */
    public static final String WEB_DIR = "web";
    /** Name of the login cookie. */
    private static final String COOKIE = "sid";

    private final CampusSystem system;
    private final SessionStore sessions = new SessionStore();
    private final ApiModule[] modules;
    private HttpServer server;
    private int port;

    /**
     * @param system the loaded backend shared with the text menu
     */
    public WebServer(CampusSystem system) {
        this.system = system;
        modules = new ApiModule[]{
            new FindApi(system.getFind()),
            new StudyApi(system.getStudy()),
            new FixApi(system.getFix()),
            new DeskApi(system.getDesk())
        };
    }

    /**
     * Starts the server on the first free port from firstPort to firstPort + 9.
     * @param firstPort port to try first, e.g. 8080
     * @return the address to open in a browser, e.g. http://localhost:8080/
     * @throws IOException when no port in the range is free
     */
    public String start(int firstPort) throws IOException {
        IOException last = null;
        for (int p = firstPort; p < firstPort + 10; p++) {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", p), 0);
                port = p;
                break;
            } catch (BindException e) {
                last = e;
            }
        }
        if (server == null) {
            throw new IOException("No free port between " + firstPort + " and " + (firstPort + 9), last);
        }
        server.createContext("/", this::handle);
        // a few threads so a slow AI answer does not block the rest of the page
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        return "http://localhost:" + port + "/";
    }

    /** Stops the server. */
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** Handles one request: API actions under /api/, otherwise a page file. */
    private void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/api/")) {
                handleApi(ex);
            } else {
                serveFile(ex, path);
            }
        } catch (RuntimeException e) {
            System.err.println("Unexpected error for " + ex.getRequestURI() + ": " + e);
            send(ex, 500, "application/json", Json.obj("error", Json.str("Unexpected error: " + e)));
        } finally {
            ex.close();
        }
    }

    // ------------------------------------------------------------------ API

    /** Runs an API action and sends its JSON reply, turning exceptions into error replies. */
    private void handleApi(HttpExchange ex) throws IOException {
        int status = 200;
        String body;
        try {
            Request req = new Request(ex);
            String rest = req.getPath().substring("/api/".length());
            if (rest.equals("desk/ask")) {
                // the AI call can take several seconds, so it does not hold the data lock
                body = runModule(rest, req, currentUser(req));
            } else {
                synchronized (system) {
                    body = route(ex, rest, req);
                }
            }
        } catch (CampusException e) {
            status = 400;
            body = Json.obj("error", Json.str(e.getMessage()));
        } catch (ApiException e) {
            status = e.getStatus();
            body = Json.obj("error", Json.str(e.getMessage()));
        }
        send(ex, status, "application/json", body);
    }

    /** Chooses what to do for an API path (everything here runs while holding the data lock). */
    private String route(HttpExchange ex, String rest, Request req) throws CampusException, ApiException {
        switch (rest) {
            case "login":
                return login(ex, req);
            case "register":
                return register(req);
            case "logout":
                if (!req.getMethod().equals("POST")) {
                    throw new ApiException(405, "Log out with POST.");
                }
                sessions.remove(req.getCookie(COOKIE));
                ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");
                return Json.obj("ok", "true");
            case "hostels":
                // public list for the registration form (no login needed)
                return Json.obj("hostels", Json.strArr(Validator.HOSTELS), "offCampus", Json.str(Validator.OFF_CAMPUS));
            case "me":
                return Json.obj("user", userJson(currentUser(req)));
            case "records":
                return records(currentUser(req));
            case "admin/report":
                return report(req, currentUser(req));
            case "admin/export":
                return export(req, currentUser(req));
            default:
                return runModule(rest, req, currentUser(req));
        }
    }

    /** Sends /api/&lt;module&gt;/&lt;action&gt; to the matching module (polymorphic call of handle). */
    private String runModule(String rest, Request req, User user) throws CampusException, ApiException {
        int slash = rest.indexOf('/');
        if (slash > 0) {
            String name = rest.substring(0, slash);
            String action = rest.substring(slash + 1);
            for (int i = 0; i < modules.length; i++) {
                if (modules[i].getName().equals(name)) {
                    return modules[i].handle(action, req, user);
                }
            }
        }
        throw new ApiException(404, "Unknown address: /api/" + rest);
    }

    /** @return the logged-in user of the request; throws 401 when there is none */
    private User currentUser(Request req) throws ApiException {
        User u = sessions.find(req.getCookie(COOKIE));
        if (u == null) {
            throw new ApiException(401, "Please log in first.");
        }
        return u;
    }

    /** Checks the ID and password with AuthService and starts a session (cookie). */
    private String login(HttpExchange ex, Request req) throws CampusException, ApiException {
        if (!req.getMethod().equals("POST")) {
            throw new ApiException(405, "Log in with POST.");
        }
        User u = system.getAuth().login(req.get("id"), req.getRaw("password"));
        String token = sessions.create(u);
        ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Strict");
        return Json.obj("user", userJson(u));
    }

    /** Registers a new student account with AuthService. */
    private String register(Request req) throws CampusException, ApiException {
        if (!req.getMethod().equals("POST")) {
            throw new ApiException(405, "Register with POST.");
        }
        Student s = system.getAuth().registerStudent(req.get("id"), req.get("name"), req.getRaw("password"),
                req.get("hostel"));
        return Json.obj("ok", "true", "message", Json.str("Account " + s.getId() + " created. You can log in now."));
    }

    /** Public details of a user (never the password). */
    private static String userJson(User u) {
        String extra = "";
        if (u instanceof Student) {
            extra = ((Student) u).getHostel();
        } else if (u instanceof Admin) {
            extra = ((Admin) u).getOffice();
        }
        return Json.obj(
                "id", Json.str(u.getId()),
                "name", Json.str(u.getName()),
                "role", Json.str(u.getRole()),
                "welcome", Json.str(u.getWelcomeMessage()),
                "extra", Json.str(extra));
    }

    /**
     * Every record of the student from all four modules, through the shared CampusRecord parent
     * (polymorphism: getType and getSummary differ per record type).
     */
    private String records(User user) {
        CampusRecord[] list = system.getRecordsOf(user.getId());
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            parts[i] = Json.obj(
                    "id", Json.str(list[i].getId()),
                    "type", Json.str(list[i].getType()),
                    "created", Json.str(list[i].getCreatedDate()),
                    "summary", Json.str(list[i].getSummary()));
        }
        return Json.obj("records", Json.arr(parts));
    }

    /** Admin: the text of one module's report, built by that module's service. */
    private String report(Request req, User user) throws ApiException {
        if (!(user instanceof Admin)) {
            throw new ApiException(403, "Only admins can see reports.");
        }
        String m = req.get("module");
        String text;
        if (m.equals("find")) {
            text = system.getFind().buildReport();
        } else if (m.equals("study")) {
            text = system.getStudy().buildReport();
        } else if (m.equals("fix")) {
            text = system.getFix().buildReport();
        } else if (m.equals("desk")) {
            text = system.getDesk().buildReport();
        } else {
            throw new ApiException(404, "Unknown report: " + m);
        }
        return Json.obj("report", Json.str(text));
    }

    /** Admin: writes all four reports to the reports/ folder. */
    private String export(Request req, User user) throws ApiException {
        if (!(user instanceof Admin)) {
            throw new ApiException(403, "Only admins can export reports.");
        }
        if (!req.getMethod().equals("POST")) {
            throw new ApiException(405, "Export with POST.");
        }
        String[] paths = system.exportAllReports();
        return Json.obj("ok", "true", "paths", Json.strArr(paths));
    }

    // ------------------------------------------------------------------ files

    /** Sends a file from the web/ folder (or the map image), refusing paths outside the folder. */
    private void serveFile(HttpExchange ex, String path) throws IOException {
        File file;
        if (path.equals("/map.png")) {
            file = FileManager.inProject("data/campus_map.png");
        } else {
            String name = path.equals("/") ? "index.html" : path.substring(1);
            File root = FileManager.inProject(WEB_DIR).getCanonicalFile();
            file = new File(root, name).getCanonicalFile();
            if (!file.getPath().startsWith(root.getPath() + File.separator)) {
                send(ex, 404, "text/plain", "Not found");
                return;
            }
        }
        if (!file.isFile()) {
            String msg = path.equals("/") ? "The web/ folder was not found. Run the program from the project folder."
                    : "Not found";
            send(ex, 404, "text/plain", msg);
            return;
        }
        byte[] data = Files.readAllBytes(file.toPath());
        ex.getResponseHeaders().add("Content-Type", contentType(file.getName()));
        ex.getResponseHeaders().add("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(data);
        }
    }

    /** @return the content type for a file name's extension */
    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html")) {
            return "text/html; charset=utf-8";
        } else if (n.endsWith(".css")) {
            return "text/css; charset=utf-8";
        } else if (n.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        } else if (n.endsWith(".png")) {
            return "image/png";
        } else if (n.endsWith(".svg")) {
            return "image/svg+xml";
        } else if (n.endsWith(".ico")) {
            return "image/x-icon";
        }
        return "application/octet-stream";
    }

    /** Sends a text reply with a status code. */
    private static void send(HttpExchange ex, int status, String type, String text) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        String t = type.startsWith("text/") || type.equals("application/json") ? type + "; charset=utf-8" : type;
        ex.getResponseHeaders().add("Content-Type", t);
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, data.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(data);
        }
    }
}
