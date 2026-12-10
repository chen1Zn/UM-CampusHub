package campus.ui.console;

import campus.CampusSystem;
import campus.exception.AIServiceException;
import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.Errand;
import campus.model.ErrandGuide;
import campus.model.Place;
import campus.model.Route;
import campus.model.RoutePlan;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusDeskService;
import campus.util.FileManager;
import campus.util.Validator;
import campus.service.ShuttleGuide;
import java.util.Scanner;

/**
 * Text menu for CampusDesk: places, routes, errand guides with checklists and the AI assistant.
 * Students and admins see different menus. Every action is wrapped in try/catch so
 * bad input only prints "Error: ..." and the menu continues.
 */
public class CampusDeskConsole {
    private final CampusSystem system;
    private final CampusDeskService desk;
    private final Scanner sc;

    /**
     * @param system the shared backend
     * @param sc the one Scanner used by the whole text menu
     */
    public CampusDeskConsole(CampusSystem system, Scanner sc) {
        this.system = system;
        this.desk = system.getDesk();
        this.sc = sc;
    }

    /**
     * Shows the student or admin menu until the user chooses 0 = Back.
     * @param user the logged-in user
     */
    public void run(User user) {
        if (user instanceof Admin) {
            adminMenu();
        } else if (user instanceof Student) {
            studentMenu((Student) user);
        }
    }

    /** Student menu loop. */
    private void studentMenu(Student s) {
        while (true) {
            ConsoleIO.title("CampusDesk - Places, Routes, Errand Guides");
            System.out.println("1. Search places");
            System.out.println("2. Find route between two places");
            System.out.println("3. Errand guides & my checklist");
            System.out.println("4. Start an errand checklist");
            System.out.println("5. Tick / untick a step");
            System.out.println("6. Ask AI assistant");
            System.out.println("7. Find a UM shuttle");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 7);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        searchPlaces();
                        break;
                    case 2:
                        findRoute();
                        break;
                    case 3:
                        listGuides();
                        listMyErrands(s);
                        break;
                    case 4:
                        startErrand(s);
                        break;
                    case 5:
                        tickStep(s);
                        break;
                    case 6:
                        askAI();
                        break;
                    case 7:
                        findShuttle();
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Admin menu loop. */
    private void adminMenu() {
        while (true) {
            ConsoleIO.title("CampusDesk - Admin");
            System.out.println("1. List places");
            System.out.println("2. Add place");
            System.out.println("3. Delete place");
            System.out.println("4. List routes");
            System.out.println("5. Add route");
            System.out.println("6. Delete route");
            System.out.println("7. List errand guides");
            System.out.println("8. Add errand guide");
            System.out.println("9. Delete errand guide");
            System.out.println("10. Export report");
            System.out.println("11. Ask AI assistant");
            System.out.println("12. Find a UM shuttle");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 12);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        printPlaces(desk.searchPlaces(""));
                        break;
                    case 2:
                        addPlace();
                        break;
                    case 3:
                        deletePlace();
                        break;
                    case 4:
                        listRoutes();
                        break;
                    case 5:
                        addRoute();
                        break;
                    case 6:
                        deleteRoute();
                        break;
                    case 7:
                        listGuides();
                        break;
                    case 8:
                        addGuide();
                        break;
                    case 9:
                        deleteGuide();
                        break;
                    case 10:
                        exportReport();
                        break;
                    case 11:
                        askAI();
                        break;
                    case 12:
                        findShuttle();
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ shared actions

    /** Prints a direct trip using the published UM route guide. */
    private void findShuttle() {
        String from = ConsoleIO.readLine(sc, "From (place or stop): ");
        String to = ConsoleIO.readLine(sc, "To (place or stop): ");
        System.out.println(ShuttleGuide.directions(from, to));
        System.out.println("UM route guide (2024): " + ShuttleGuide.SOURCE);
    }

    /** Asks for a keyword and prints matching places. */
    private void searchPlaces() {
        String k = ConsoleIO.readLine(sc, "Keyword (blank = show all): ");
        Place[] found = desk.searchPlaces(k);
        if (found.length == 0) {
            System.out.println("No place matches \"" + k + "\".");
            System.out.println("Search the campus area in Maps: https://www.google.com/maps/search/?api=1&query="
                    + java.net.URLEncoder.encode(k + ", Universiti Malaya, Kuala Lumpur", java.nio.charset.StandardCharsets.UTF_8));
            return;
        }
        printPlaces(found);
    }

    /** Prints places with all details. */
    private void printPlaces(Place[] list) {
        if (list.length == 0) {
            System.out.println("No places yet.");
            return;
        }
        for (int i = 0; i < list.length; i++) {
            Place p = list[i];
            System.out.println(p.getPlaceId() + "  " + p.getName());
            System.out.println("     " + p.getDescription());
            System.out.println("     Hours: " + p.getOpeningHours());
            System.out.println("     Note : " + p.getNote());
        }
    }

    /** Prints the short place list used before asking for place IDs. */
    private void printPlaceIds() {
        Place[] all = desk.searchPlaces("");
        StringBuilder sb = new StringBuilder("Places: ");
        for (int i = 0; i < all.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(all[i].getPlaceId()).append(" ").append(all[i].getName());
        }
        System.out.println(all.length == 0 ? "No places yet." : sb.toString());
    }

    /**
     * Asks for two place IDs and prints the shortest walking route, step by step.
     * The route may pass through other places (the GUI draws the same route on the campus map).
     */
    private void findRoute() throws CampusException {
        System.out.println("For other destinations or your current location, open CampusDesk in the browser.");
        System.out.println("Campus shuttle timetable: https://jpphb.um.edu.my/img/Pengangkutan/Oct.24/JADUAL%20SHUTTLE%202024.pdf");
        Place[] all = desk.searchPlaces("");
        if (all.length < 2) {
            System.out.println("There are not enough places yet to plan a route.");
            return;
        }
        ConsoleIO.title("Where are you now?");
        Place from = pickPlace(all, "Start");
        if (from == null) {
            return;
        }
        ConsoleIO.title("Where do you want to go?");
        Place to = pickPlace(all, "Destination");
        if (to == null) {
            return;
        }
        RoutePlan plan = desk.planRoute(from.getPlaceId(), to.getPlaceId());
        System.out.println(plan.toStepText());
        System.out.println("(Tip: the GUI shows this route on the campus map.)");
    }

    /**
     * Lets the user choose a place from a numbered list (by number or by part of its name).
     * @param all the places to choose from
     * @param prompt question, e.g. "Start"
     * @return the chosen place, or null when the user cancelled
     */
    private Place pickPlace(Place[] all, String prompt) {
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].getName();
        }
        int k = ConsoleIO.pick(sc, labels, prompt);
        return (k < 0) ? null : all[k];
    }

    /** Prints routes. */
    private void listRoutes() {
        Route[] all = desk.getRoutes();
        if (all.length == 0) {
            System.out.println("No routes yet.");
            return;
        }
        for (int i = 0; i < all.length; i++) {
            Route r = all[i];
            System.out.println(r.getFromPlaceId() + " <-> " + r.getToPlaceId() + "  (" + placeName(r.getFromPlaceId())
                    + " / " + placeName(r.getToPlaceId()) + ", " + r.getMinutes() + " min)");
            System.out.println("     " + r.getDirections());
        }
    }

    /** Prints every guide with its steps. */
    private void listGuides() {
        ErrandGuide[] all = desk.getGuides();
        ConsoleIO.title("Errand guides");
        if (all.length == 0) {
            System.out.println("No errand guides yet.");
            return;
        }
        for (int i = 0; i < all.length; i++) {
            ErrandGuide g = all[i];
            System.out.println(g.getGuideId() + "  " + g.getTitle() + "  (at " + placeName(g.getPlaceId()) + ")");
            String[] steps = g.getSteps();
            for (int k = 0; k < steps.length; k++) {
                System.out.println("     " + (k + 1) + ". " + steps[k]);
            }
        }
    }

    /** Prints the student's checklists with [x] / [ ] for every step. */
    private void listMyErrands(Student s) {
        Errand[] mine = desk.getErrandsOf(s.getId());
        ConsoleIO.title("My checklists");
        if (mine.length == 0) {
            System.out.println("You have not started any errand yet (use option 4).");
            return;
        }
        for (int i = 0; i < mine.length; i++) {
            printErrand(mine[i]);
        }
    }

    /** Prints one errand with its steps. */
    private void printErrand(Errand er) {
        System.out.println(er.getId() + "  " + er.getSummary() + "  (started " + er.getCreatedDate() + ")");
        ErrandGuide g = desk.findGuide(er.getGuideId());
        for (int k = 1; k <= er.getStepCount(); k++) {
            String text = (g != null && k <= g.getStepCount()) ? g.getStep(k) : "Step " + k;
            System.out.println("     " + k + ". [" + (er.isStepDone(k) ? "x" : " ") + "] " + text);
        }
    }

    /** Starts (or reopens) a checklist for a guide. */
    private void startErrand(Student s) throws CampusException {
        ErrandGuide[] all = desk.getGuides();
        if (all.length == 0) {
            System.out.println("There are no errand guides yet, so no checklist can be started.");
            return;
        }
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].getTitle() + "  (" + all[i].getStepCount() + " steps, at " + placeName(all[i].getPlaceId()) + ")";
        }
        ConsoleIO.title("Errand guides");
        int k = ConsoleIO.pick(sc, labels, "Guide to start");
        if (k < 0) {
            return;
        }
        String gid = all[k].getGuideId();
        int before = desk.getErrandsOf(s.getId()).length;
        Errand er = desk.startErrand(s, gid);
        if (desk.getErrandsOf(s.getId()).length == before) {
            System.out.println("You already started this guide. Here is your checklist:");
        } else {
            System.out.println("Checklist started:");
        }
        printErrand(er);
    }

    /** Asks for an errand and a step number, then toggles that step. */
    private void tickStep(Student s) throws CampusException {
        Errand[] mine = desk.getErrandsOf(s.getId());
        if (mine.length == 0) {
            System.out.println("You have not started any errand yet (use option 4).");
            return;
        }
        String[] labels = new String[mine.length];
        for (int i = 0; i < mine.length; i++) {
            labels[i] = mine[i].getSummary();
        }
        ConsoleIO.title("My checklists");
        int k = ConsoleIO.pick(sc, labels, "Checklist");
        if (k < 0) {
            return;
        }
        printErrand(mine[k]);
        String id = mine[k].getId();
        // build one [x]/[ ]-marked label per step of the errand's guide
        Errand er = mine[k];
        ErrandGuide g = desk.findGuide(er.getGuideId());
        String[] stepLabels = new String[er.getStepCount()];
        for (int i = 0; i < stepLabels.length; i++) {
            int stepNo = i + 1;
            String text = (g != null && stepNo <= g.getStepCount()) ? g.getStep(stepNo) : "Step " + stepNo;
            stepLabels[i] = "[" + (er.isStepDone(stepNo) ? "x" : " ") + "] " + text;
        }
        int stepIndex = ConsoleIO.pick(sc, stepLabels, "Step");
        if (stepIndex < 0) {
            return;
        }
        desk.toggleStep(s, id, stepIndex + 1);
        Errand[] updated = desk.getErrandsOf(s.getId());
        for (int i = 0; i < updated.length; i++) {
            if (updated[i].getId().equalsIgnoreCase(id.trim())) {
                System.out.println("Updated:");
                printErrand(updated[i]);
            }
        }
    }

    /** Asks the AI assistant; when the AI is unavailable, prints the fallback message and returns. */
    private void askAI() throws CampusException {
        System.out.println("Ask about campus places, opening hours or errands (max "
                + CampusDeskService.MAX_QUESTION_LENGTH + " characters).");
        String q = ConsoleIO.readLine(sc, "Your question: ");
        if (!q.isEmpty() && q.length() <= CampusDeskService.MAX_QUESTION_LENGTH) {
            System.out.println("Asking the AI assistant, please wait...");
        }
        try {
            String answer = desk.askAI(q);
            System.out.println();
            System.out.println("AI assistant:");
            System.out.println(answer);
        } catch (AIServiceException e) {
            System.out.println("AI assistant is unavailable right now (" + e.getMessage() + "). Other features still work.");
        }
    }

    // ------------------------------------------------------------------ admin actions

    /** Reads the fields for a new place. */
    private void addPlace() throws CampusException {
        String name = ConsoleIO.readLine(sc, "Name: ");
        String desc = ConsoleIO.readLine(sc, "Description: ");
        String hours = ConsoleIO.readLine(sc, "Opening hours (e.g. Mon-Fri 08:30-16:30): ");
        String note = ConsoleIO.readLine(sc, "Note (optional): ");
        Place p = desk.addPlace(name, desc, hours, note);
        System.out.println("Added place " + p.getPlaceId() + " - " + p.getName() + ".");
    }

    /** Asks for a place ID and deletes it after confirmation. */
    private void deletePlace() throws CampusException {
        printPlaceIds();
        String id = ConsoleIO.readLine(sc, "Place ID to delete: ");
        Place p = desk.findPlace(id);
        if (p == null) {
            System.out.println("Error: Place " + id + " not found.");
            return;
        }
        if (ConsoleIO.confirm(sc, "Delete " + p.getPlaceId() + " - " + p.getName() + "?")) {
            desk.deletePlace(id);
            System.out.println("Place deleted.");
        }
    }

    /** Reads the fields for a new route. */
    private void addRoute() throws CampusException {
        printPlaceIds();
        String from = ConsoleIO.readLine(sc, "From place ID: ");
        String to = ConsoleIO.readLine(sc, "To place ID: ");
        String directions = ConsoleIO.readLine(sc, "Directions (from the first place to the second): ");
        String minText = ConsoleIO.readLine(sc, "Walking minutes (1-300): ");
        int minutes = Validator.requireInt(minText, 1, 300, "Minutes");
        desk.addRoute(from, to, directions, minutes);
        System.out.println("Route added.");
    }

    /** Asks for two place IDs and deletes their route. */
    private void deleteRoute() throws CampusException {
        listRoutes();
        String from = ConsoleIO.readLine(sc, "One place ID: ");
        String to = ConsoleIO.readLine(sc, "Other place ID: ");
        if (ConsoleIO.confirm(sc, "Delete this route?")) {
            desk.deleteRoute(from, to);
            System.out.println("Route deleted.");
        } else {
            System.out.println("Cancelled.");
        }
    }

    /** Reads the fields for a new guide. */
    private void addGuide() throws CampusException {
        printPlaceIds();
        String title = ConsoleIO.readLine(sc, "Title: ");
        String placeId = ConsoleIO.readLine(sc, "Place ID where it is done: ");
        String steps = ConsoleIO.readLine(sc, "Steps separated by ; (e.g. Bring IC;Pay at counter;Collect card): ");
        ErrandGuide g = desk.addGuide(title, placeId, steps);
        System.out.println("Added guide " + g.getGuideId() + " - " + g.getTitle() + " with "
                + g.getStepCount() + " steps.");
    }

    /** Asks for a guide ID and deletes it after confirmation. */
    private void deleteGuide() throws CampusException {
        listGuides();
        String id = ConsoleIO.readLine(sc, "Guide ID to delete: ");
        ErrandGuide g = desk.findGuide(id);
        if (g == null) {
            System.out.println("Error: Guide " + id + " not found.");
            return;
        }
        if (ConsoleIO.confirm(sc, "Delete " + g.getGuideId() + " - " + g.getTitle() + "?")) {
            desk.deleteGuide(id);
            System.out.println("Guide deleted.");
        }
    }

    /** Writes reports/report_campusdesk_&lt;date&gt;.txt and prints it. */
    private void exportReport() {
        String content = desk.buildReport();
        String path = FileManager.writeReport("campusdesk", content);
        System.out.println(content);
        if (path == null) {
            System.out.println("Error: the report file could not be written.");
        } else {
            System.out.println("Report saved to " + path);
        }
    }

    /** @return the place name for an ID, or the ID itself when the place is unknown */
    private String placeName(String placeId) {
        Place p = desk.findPlace(placeId);
        return p == null ? placeId : p.getName();
    }
}
