package campus.service;

import campus.exception.AIServiceException;
import campus.exception.DuplicateIdException;
import campus.exception.InvalidInputException;
import campus.exception.InvalidStatusException;
import campus.model.CampusRecord;
import campus.model.Errand;
import campus.model.ErrandGuide;
import campus.model.Place;
import campus.model.Route;
import campus.model.RoutePlan;
import campus.model.Student;
import campus.util.AIHelper;
import campus.util.FileManager;
import campus.util.Validator;

/**
 * CampusDesk module: campus places, text routes between places, errand guides,
 * students' errand checklists and the AI question assistant.
 * Data is kept in plain arrays with counters and saved to places.txt, routes.txt,
 * guides.txt and errands.txt right after every change.
 * This class never prints to the screen; problems are reported with custom exceptions.
 */
public class CampusDeskService {
    private static final String PLACES_FILE = "places.txt";
    private static final String ROUTES_FILE = "routes.txt";
    private static final String GUIDES_FILE = "guides.txt";
    private static final String ERRANDS_FILE = "errands.txt";
    /** Longest question a student may send to the AI. */
    public static final int MAX_QUESTION_LENGTH = 300;
    /** Width in pixels of the campus map image data/campus_map.png. */
    public static final int MAP_WIDTH = 1260;
    /** Height in pixels of the campus map image data/campus_map.png. */
    public static final int MAP_HEIGHT = 1350;

    private final AIHelper ai;

    private Place[] places = new Place[20];
    private int placeCount = 0;
    private Route[] routes = new Route[20];
    private int routeCount = 0;
    private ErrandGuide[] guides = new ErrandGuide[20];
    private int guideCount = 0;
    private Errand[] errands = new Errand[50];
    private int errandCount = 0;

    /**
     * Creates the service.
     * @param ai helper that talks to the ILMU API (all AI requests go through it)
     */
    public CampusDeskService(AIHelper ai) {
        this.ai = ai;
    }

    // ------------------------------------------------------------------ load / save

    /** Loads all four data files; bad or duplicate lines are skipped with a warning. */
    public void load() {
        placeCount = 0;
        routeCount = 0;
        guideCount = 0;
        errandCount = 0;

        String[] lines = FileManager.readLines(PLACES_FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                Place p = Place.fromFileLine(lines[i]);
                if (findPlace(p.getPlaceId()) != null) {
                    throw new InvalidInputException("Duplicate place ID " + p.getPlaceId());
                }
                addPlaceToArray(p);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + PLACES_FILE + ": " + e.getMessage());
            }
        }

        lines = FileManager.readLines(ROUTES_FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                Route r = Route.fromFileLine(lines[i]);
                if (indexOfRoute(r.getFromPlaceId(), r.getToPlaceId()) >= 0) {
                    throw new InvalidInputException("Duplicate route " + r.getFromPlaceId() + "-" + r.getToPlaceId());
                }
                addRouteToArray(r);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + ROUTES_FILE + ": " + e.getMessage());
            }
        }

        lines = FileManager.readLines(GUIDES_FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                ErrandGuide g = ErrandGuide.fromFileLine(lines[i]);
                if (findGuide(g.getGuideId()) != null) {
                    throw new InvalidInputException("Duplicate guide ID " + g.getGuideId());
                }
                addGuideToArray(g);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + GUIDES_FILE + ": " + e.getMessage());
            }
        }

        lines = FileManager.readLines(ERRANDS_FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                Errand er = Errand.fromFileLine(lines[i]);
                if (findErrand(er.getId()) != null) {
                    throw new InvalidInputException("Duplicate errand ID " + er.getId());
                }
                linkToGuide(er);
                addErrandToArray(er);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + ERRANDS_FILE + ": " + e.getMessage());
            }
        }
    }

    /** Rewrites all four data files. */
    public void save() {
        savePlaces();
        saveRoutes();
        saveGuides();
        saveErrands();
    }

    /** Rewrites places.txt. */
    private void savePlaces() {
        String[] lines = new String[placeCount];
        for (int i = 0; i < placeCount; i++) {
            lines[i] = places[i].toFileLine();
        }
        FileManager.writeLines(PLACES_FILE, lines, placeCount);
    }

    /** Rewrites routes.txt. */
    private void saveRoutes() {
        String[] lines = new String[routeCount];
        for (int i = 0; i < routeCount; i++) {
            lines[i] = routes[i].toFileLine();
        }
        FileManager.writeLines(ROUTES_FILE, lines, routeCount);
    }

    /** Rewrites guides.txt. */
    private void saveGuides() {
        String[] lines = new String[guideCount];
        for (int i = 0; i < guideCount; i++) {
            lines[i] = guides[i].toFileLine();
        }
        FileManager.writeLines(GUIDES_FILE, lines, guideCount);
    }

    /** Rewrites errands.txt. */
    private void saveErrands() {
        String[] lines = new String[errandCount];
        for (int i = 0; i < errandCount; i++) {
            lines[i] = errands[i].toFileLine();
        }
        FileManager.writeLines(ERRANDS_FILE, lines, errandCount);
    }

    // ------------------------------------------------------------------ places and routes

    /**
     * Splits a keyword into the words used for searching: words of 3 or more letters.
     * When there are none (e.g. "P1" or "UM"), the whole keyword is the only word.
     * @param k keyword in lower case
     * @return the search words
     */
    private static String[] searchWords(String k) {
        String[] parts = k.split(" ");
        int count = 0;
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].length() >= 3) {
                count++;
            }
        }
        if (count == 0) {
            return new String[]{k};
        }
        String[] words = new String[count];
        int n = 0;
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].length() >= 3) {
                words[n] = parts[i];
                n++;
            }
        }
        return words;
    }

    /** @return true when the place contains every one of the words */
    private static boolean matchesAll(Place p, String[] words) {
        for (int i = 0; i < words.length; i++) {
            if (!p.matches(words[i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Searches places by ID, name, description, opening hours or note (ignoring case).
     * The keyword is split into words and a place matches when it contains every word of
     * 3 or more letters, so "UM library" finds "Main Library" (short words such as "UM" are skipped).
     * @param keyword search words; empty or null returns every place
     * @return the matching places (a new array of exactly that length)
     */
    public Place[] searchPlaces(String keyword) {
        String k = FileManager.clean(keyword).toLowerCase();
        String[] words = searchWords(k);
        Place[] temp = new Place[placeCount];
        int count = 0;
        for (int i = 0; i < placeCount; i++) {
            if (k.isEmpty() || matchesAll(places[i], words)) {
                temp[count] = places[i];
                count++;
            }
        }
        Place[] result = new Place[count];
        for (int i = 0; i < count; i++) {
            result[i] = temp[i];
        }
        return result;
    }

    /**
     * Finds a place by ID (ignoring case).
     * @param placeId e.g. P01
     * @return the place, or null when not found
     */
    public Place findPlace(String placeId) {
        String id = FileManager.clean(placeId);
        for (int i = 0; i < placeCount; i++) {
            if (places[i].getPlaceId().equalsIgnoreCase(id)) {
                return places[i];
            }
        }
        return null;
    }

    /**
     * Finds the route between two places. A route stored as A to B is also found for B to A.
     * @param fromId start place ID
     * @param toId end place ID
     * @return the stored route (its getFromPlaceId() may be toId when it was stored the other way)
     * @throws InvalidInputException when a place does not exist, both are the same, or there is no route
     */
    public Route findRoute(String fromId, String toId) throws InvalidInputException {
        Place from = requirePlace(fromId);
        Place to = requirePlace(toId);
        if (from == to) {
            throw new InvalidInputException("Start and destination are the same place.");
        }
        int index = indexOfRoute(from.getPlaceId(), to.getPlaceId());
        if (index < 0) {
            throw new InvalidInputException("No route is recorded between " + from.getName()
                    + " and " + to.getName() + ".");
        }
        return routes[index];
    }

    /**
     * Lists every route (used by the admin screens to show what can be deleted).
     * @return all routes (a new array of exactly that length)
     */
    public Route[] getRoutes() {
        Route[] result = new Route[routeCount];
        for (int i = 0; i < routeCount; i++) {
            result[i] = routes[i];
        }
        return result;
    }

    /**
     * Plans the quickest walk between two places using every recorded route,
     * so the walk may pass through other places on the way.
     * Uses Dijkstra's shortest-path algorithm on the route minutes, with plain arrays only.
     * @param fromId start place ID
     * @param toId destination place ID
     * @return the stops, the route of every leg and the total minutes
     * @throws InvalidInputException when a place does not exist, both are the same,
     *         or the destination cannot be reached through the recorded routes
     */
    public RoutePlan planRoute(String fromId, String toId) throws InvalidInputException {
        Place from = requirePlace(fromId);
        Place to = requirePlace(toId);
        if (from == to) {
            throw new InvalidInputException("Start and destination are the same place.");
        }
        int start = indexOfPlace(from.getPlaceId());
        int goal = indexOfPlace(to.getPlaceId());
        int infinity = Integer.MAX_VALUE;
        int[] dist = new int[placeCount];
        int[] prevPlace = new int[placeCount];
        int[] prevRoute = new int[placeCount];
        boolean[] done = new boolean[placeCount];
        for (int i = 0; i < placeCount; i++) {
            dist[i] = infinity;
            prevPlace[i] = -1;
            prevRoute[i] = -1;
        }
        dist[start] = 0;
        for (int round = 0; round < placeCount; round++) {
            // pick the closest place that is not finished yet (linear scan)
            int current = -1;
            for (int i = 0; i < placeCount; i++) {
                if (!done[i] && dist[i] != infinity && (current < 0 || dist[i] < dist[current])) {
                    current = i;
                }
            }
            if (current < 0 || current == goal) {
                break;
            }
            done[current] = true;
            String currentId = places[current].getPlaceId();
            for (int r = 0; r < routeCount; r++) {
                if (!routes[r].uses(currentId)) {
                    continue;
                }
                int next = indexOfPlace(routes[r].otherEnd(currentId));
                if (next < 0 || done[next]) {
                    continue;
                }
                int candidate = dist[current] + routes[r].getMinutes();
                if (candidate < dist[next]) {
                    dist[next] = candidate;
                    prevPlace[next] = current;
                    prevRoute[next] = r;
                }
            }
        }
        if (dist[goal] == infinity) {
            throw new InvalidInputException("No walking route is recorded from " + from.getName()
                    + " to " + to.getName() + ".");
        }
        // walk back from the goal to count the stops, then fill the arrays from the end
        int stopCount = 1;
        for (int p = goal; p != start; p = prevPlace[p]) {
            stopCount++;
        }
        Place[] stops = new Place[stopCount];
        Route[] legs = new Route[stopCount - 1];
        int k = stopCount - 1;
        for (int p = goal; p != start; p = prevPlace[p]) {
            stops[k] = places[p];
            legs[k - 1] = routes[prevRoute[p]];
            k--;
        }
        stops[0] = places[start];
        return new RoutePlan(stops, legs, dist[goal]);
    }

    /**
     * Places (or moves) a place on the campus map and saves places.txt. Used by admins.
     * @param placeId place ID
     * @param x pixel x on the map image, 0 to MAP_WIDTH - 1
     * @param y pixel y on the map image, 0 to MAP_HEIGHT - 1
     * @throws InvalidInputException when the place does not exist or the point is outside the map
     */
    public void setPlaceLocation(String placeId, int x, int y) throws InvalidInputException {
        Place p = requirePlace(placeId);
        if (x < 0 || x >= MAP_WIDTH || y < 0 || y >= MAP_HEIGHT) {
            throw new InvalidInputException("The point is outside the campus map.");
        }
        p.setLocation(x, y);
        savePlaces();
    }

    /** @return the array index of a place ID, or -1 when it does not exist */
    private int indexOfPlace(String placeId) {
        for (int i = 0; i < placeCount; i++) {
            if (places[i].getPlaceId().equalsIgnoreCase(placeId)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ guides and errands

    /** @return every errand guide (a new array of exactly that length) */
    public ErrandGuide[] getGuides() {
        ErrandGuide[] result = new ErrandGuide[guideCount];
        for (int i = 0; i < guideCount; i++) {
            result[i] = guides[i];
        }
        return result;
    }

    /**
     * Finds a guide by ID (ignoring case).
     * @param guideId e.g. G01
     * @return the guide, or null when not found
     */
    public ErrandGuide findGuide(String guideId) {
        String id = FileManager.clean(guideId);
        for (int i = 0; i < guideCount; i++) {
            if (guides[i].getGuideId().equalsIgnoreCase(id)) {
                return guides[i];
            }
        }
        return null;
    }

    /**
     * Starts a checklist for a guide. If the student already started this guide,
     * the existing errand is returned and nothing new is created.
     * @param s the student
     * @param guideId guide to follow
     * @return the new or existing errand
     * @throws InvalidInputException when the guide does not exist
     */
    public Errand startErrand(Student s, String guideId) throws InvalidInputException {
        if (s == null) {
            throw new InvalidInputException("Only students can start an errand checklist.");
        }
        String gid = Validator.requireText(guideId, "Guide ID");
        ErrandGuide g = findGuide(gid);
        if (g == null) {
            throw new InvalidInputException("Guide " + gid + " not found.");
        }
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getOwnerId().equals(s.getId())
                    && errands[i].getGuideId().equalsIgnoreCase(g.getGuideId())) {
                return errands[i];
            }
        }
        StringBuilder progress = new StringBuilder();
        for (int i = 0; i < g.getStepCount(); i++) {
            progress.append('0');
        }
        Errand er = new Errand(nextErrandId(), s.getId(), FileManager.today(), g.getGuideId(), progress.toString());
        er.setGuideTitle(g.getTitle());
        addErrandToArray(er);
        saveErrands();
        return er;
    }

    /**
     * Switches one step of the student's errand between not done and done, then saves.
     * @param s the student (must own the errand)
     * @param errandId e.g. E001
     * @param stepNo step number starting from 1
     * @throws InvalidInputException when the errand does not exist, belongs to someone else,
     *         or the step number is out of range
     */
    public void toggleStep(Student s, String errandId, int stepNo) throws InvalidInputException {
        if (s == null) {
            throw new InvalidInputException("Only students can update an errand checklist.");
        }
        String id = Validator.requireText(errandId, "Errand ID");
        Errand er = findErrand(id);
        if (er == null) {
            throw new InvalidInputException("Errand " + id + " not found.");
        }
        if (!er.getOwnerId().equals(s.getId())) {
            throw new InvalidInputException("You can only update your own errands.");
        }
        if (stepNo < 1 || stepNo > er.getStepCount()) {
            throw new InvalidInputException("Step number must be between 1 and " + er.getStepCount() + ".");
        }
        er.toggleStep(stepNo);
        saveErrands();
    }

    /**
     * @param studentId matric number
     * @return that student's errands (a new array of exactly that length)
     */
    public Errand[] getErrandsOf(String studentId) {
        int count = 0;
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getOwnerId().equals(studentId)) {
                count++;
            }
        }
        Errand[] result = new Errand[count];
        int k = 0;
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getOwnerId().equals(studentId)) {
                result[k] = errands[i];
                k++;
            }
        }
        return result;
    }

    /**
     * Returns the student's errands as their parent type, for My Records.
     * @param studentId matric number
     * @return the errands as CampusRecord objects
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        Errand[] mine = getErrandsOf(studentId);
        CampusRecord[] result = new CampusRecord[mine.length];
        for (int i = 0; i < mine.length; i++) {
            result[i] = mine[i];
        }
        return result;
    }

    // ------------------------------------------------------------------ AI assistant

    /**
     * Asks the AI assistant a question, giving it the campus places and errand guides as context.
     * @param question the student's question (required, at most 300 characters)
     * @return the AI's answer
     * @throws InvalidInputException when the question is empty or too long
     * @throws AIServiceException when the AI service cannot be used (no key, no network, bad reply)
     */
    public String askAI(String question) throws InvalidInputException, AIServiceException {
        String q = Validator.requireText(question, "Question");
        if (q.length() > MAX_QUESTION_LENGTH) {
            throw new InvalidInputException("Question is too long (" + q.length() + " characters, maximum "
                    + MAX_QUESTION_LENGTH + ").");
        }
        String topic = q.toLowerCase(java.util.Locale.ROOT);
        if (topic.contains("bank account") && (topic.contains("open") || topic.contains("make") || topic.contains("create"))) {
            return "Campus guide: Ask your chosen branch which documents and appointments it requires for your student status. "
                    + "If it requests proof of enrolment, ask your faculty office how to obtain it. "
                    + "For UM payments, update your bank details in MAYA. UM Bursary: https://bendahari.um.edu.my/student-finance-and-college-faq";
        }
        if (ai == null) {
            throw new AIServiceException("the AI helper is not set up");
        }
        return ai.ask(buildPrompt(q));
    }

    /**
     * Builds the prompt from the template in spec 7.5: instructions, places, guides and the question.
     * @param question the already validated question
     * @return the full prompt text
     */
    private String buildPrompt(String question) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the Campus Desk assistant of Universiti Malaya. Answer in at most 120 words,\n");
        sb.append("using the campus information below. If the answer is not in the information,\n");
        sb.append("say you are not sure and suggest which office the student should ask.\n");
        sb.append("For directions, combine the walking routes below (each works in both directions) and add up\n");
        sb.append("the minutes. Write plain text only: no markdown, no ** or #.\n");
        sb.append("\n");
        sb.append("For travel questions include the campus shuttle option. UM Touch lists buses and estimated arrivals; ")
          .append("use https://jpphb.um.edu.my/img/Pengangkutan/Oct.24/JADUAL%20SHUTTLE%202024.pdf for the UM shuttle schedule. Do not guess stops or times. ")
          .append("For unlisted places suggest searching Google Maps with the place name and Universiti Malaya.\n");
        sb.append(ShuttleGuide.reference());
        sb.append("Places:\n");
        for (int i = 0; i < placeCount; i++) {
            sb.append(places[i].toPromptLine()).append('\n');
        }
        sb.append("\n");
        sb.append("Walking routes:\n");
        for (int i = 0; i < routeCount; i++) {
            Place a = findPlace(routes[i].getFromPlaceId());
            Place b = findPlace(routes[i].getToPlaceId());
            sb.append("- ").append(a == null ? routes[i].getFromPlaceId() : a.getName())
              .append(" <-> ").append(b == null ? routes[i].getToPlaceId() : b.getName())
              .append(": about ").append(routes[i].getMinutes()).append(" min. ")
              .append(routes[i].getDirections()).append('\n');
        }
        sb.append("\n");
        sb.append("Errand guides:\n");
        for (int i = 0; i < guideCount; i++) {
            sb.append(guides[i].toPromptLine()).append('\n');
        }
        sb.append("\n");
        sb.append("Question: ").append(question);
        return sb.toString();
    }

    // ------------------------------------------------------------------ admin

    /**
     * Adds a new place with the next free ID (P01, P02, ...), then saves.
     * @param name required; must not already be used by another place
     * @param description required
     * @param openingHours required
     * @param note optional ("-" when empty)
     * @return the new place
     * @throws InvalidInputException when a required field is empty or the name is already used
     */
    public Place addPlace(String name, String description, String openingHours, String note)
            throws InvalidInputException {
        String n = Validator.requireText(name, "Name");
        String d = Validator.requireText(description, "Description");
        String h = Validator.requireText(openingHours, "Opening hours");
        String t = FileManager.clean(note);
        if (t.isEmpty()) {
            t = "-";
        }
        for (int i = 0; i < placeCount; i++) {
            if (places[i].getName().equalsIgnoreCase(n)) {
                throw new InvalidInputException("A place named " + n + " already exists (" + places[i].getPlaceId() + ").");
            }
        }
        int max = 0;
        for (int i = 0; i < placeCount; i++) {
            max = Math.max(max, FileManager.numberPart(places[i].getPlaceId()));
        }
        Place p = new Place(FileManager.formatId("P", max + 1, 2), n, d, h, t);
        addPlaceToArray(p);
        savePlaces();
        return p;
    }

    /**
     * Deletes a place, then saves.
     * @param placeId place to delete
     * @throws InvalidInputException when the place does not exist
     * @throws InvalidStatusException when a route or a guide still uses the place
     */
    public void deletePlace(String placeId) throws InvalidInputException, InvalidStatusException {
        Place p = requirePlace(placeId);
        for (int i = 0; i < routeCount; i++) {
            if (routes[i].uses(p.getPlaceId())) {
                throw new InvalidStatusException("Cannot delete " + p.getName() + ": it is used by the route "
                        + routes[i].getFromPlaceId() + "-" + routes[i].getToPlaceId() + ". Delete that route first.");
            }
        }
        for (int i = 0; i < guideCount; i++) {
            if (guides[i].getPlaceId().equalsIgnoreCase(p.getPlaceId())) {
                throw new InvalidStatusException("Cannot delete " + p.getName() + ": it is used by the guide "
                        + guides[i].getGuideId() + " (" + guides[i].getTitle() + "). Delete that guide first.");
            }
        }
        for (int i = 0; i < placeCount; i++) {
            if (places[i] == p) {
                for (int j = i; j < placeCount - 1; j++) {
                    places[j] = places[j + 1];
                }
                places[placeCount - 1] = null;
                placeCount--;
                break;
            }
        }
        savePlaces();
    }

    /**
     * Adds a route between two different existing places, then saves.
     * @param fromId start place ID
     * @param toId end place ID
     * @param directions required text directions from start to end
     * @param minutes walking time, 1 to 300
     * @throws InvalidInputException when a place does not exist, both are the same,
     *         the directions are empty or minutes is out of range
     * @throws DuplicateIdException when a route between the two places already exists (either direction)
     */
    public void addRoute(String fromId, String toId, String directions, int minutes)
            throws InvalidInputException, DuplicateIdException {
        Place from = requirePlace(fromId);
        Place to = requirePlace(toId);
        if (from == to) {
            throw new InvalidInputException("Start and destination must be different places.");
        }
        String d = Validator.requireText(directions, "Directions");
        if (minutes < 1 || minutes > 300) {
            throw new InvalidInputException("Minutes must be between 1 and 300.");
        }
        if (indexOfRoute(from.getPlaceId(), to.getPlaceId()) >= 0) {
            throw new DuplicateIdException("A route between " + from.getPlaceId() + " and "
                    + to.getPlaceId() + " already exists.");
        }
        addRouteToArray(new Route(from.getPlaceId(), to.getPlaceId(), d, minutes));
        saveRoutes();
    }

    /**
     * Deletes the route between two places (either direction), then saves.
     * @param fromId one place ID
     * @param toId the other place ID
     * @throws InvalidInputException when there is no such route
     */
    public void deleteRoute(String fromId, String toId) throws InvalidInputException {
        String a = Validator.requireText(fromId, "From place ID");
        String b = Validator.requireText(toId, "To place ID");
        int index = indexOfRoute(a, b);
        if (index < 0) {
            throw new InvalidInputException("No route between " + a + " and " + b + ".");
        }
        for (int i = index; i < routeCount - 1; i++) {
            routes[i] = routes[i + 1];
        }
        routes[routeCount - 1] = null;
        routeCount--;
        saveRoutes();
    }

    /**
     * Adds an errand guide with the next free ID (G01, G02, ...), then saves.
     * @param title required
     * @param placeId an existing place where the errand is done
     * @param stepsJoinedBySemicolon steps separated by ";" (empty parts are ignored; 1 to 20 steps)
     * @return the new guide
     * @throws InvalidInputException when the title is empty, the place does not exist or the steps are invalid
     */
    public ErrandGuide addGuide(String title, String placeId, String stepsJoinedBySemicolon)
            throws InvalidInputException {
        String t = Validator.requireText(title, "Title");
        Place p = requirePlace(placeId);
        String[] steps = ErrandGuide.splitSteps(FileManager.clean(stepsJoinedBySemicolon));
        if (steps.length == 0) {
            throw new InvalidInputException("A guide needs at least one step (separate steps with ;).");
        }
        if (steps.length > 20) {
            throw new InvalidInputException("A guide can have at most 20 steps.");
        }
        // Also count guide IDs still used by students' checklists, so a deleted guide's ID
        // is never reused and old checklists never attach to a different guide.
        int max = 0;
        for (int i = 0; i < guideCount; i++) {
            max = Math.max(max, FileManager.numberPart(guides[i].getGuideId()));
        }
        for (int i = 0; i < errandCount; i++) {
            max = Math.max(max, FileManager.numberPart(errands[i].getGuideId()));
        }
        ErrandGuide g = new ErrandGuide(FileManager.formatId("G", max + 1, 2), t, p.getPlaceId(), steps);
        addGuideToArray(g);
        saveGuides();
        return g;
    }

    /**
     * Deletes an errand guide, then saves. Students' existing errands for it are kept
     * as history and shown with "(guide removed)".
     * @param guideId guide to delete
     * @throws InvalidInputException when the guide does not exist
     */
    public void deleteGuide(String guideId) throws InvalidInputException {
        String id = Validator.requireText(guideId, "Guide ID");
        for (int i = 0; i < guideCount; i++) {
            if (guides[i].getGuideId().equalsIgnoreCase(id)) {
                for (int j = i; j < guideCount - 1; j++) {
                    guides[j] = guides[j + 1];
                }
                guides[guideCount - 1] = null;
                guideCount--;
                for (int k = 0; k < errandCount; k++) {
                    linkToGuide(errands[k]);
                }
                saveGuides();
                return;
            }
        }
        throw new InvalidInputException("Guide " + id + " not found.");
    }

    /**
     * Builds the CampusDesk report: number of places, routes and guides, and for each guide
     * how many students started it and how many completed every step.
     * @return the report text
     */
    public String buildReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("CampusDesk summary\n");
        sb.append("Places: ").append(placeCount).append('\n');
        sb.append("Routes: ").append(routeCount).append('\n');
        sb.append("Errand guides: ").append(guideCount).append('\n');
        sb.append("Errand checklists started: ").append(errandCount).append('\n');
        sb.append('\n');
        sb.append("Guide usage (students started / completed):\n");
        if (guideCount == 0) {
            sb.append("  (no guides)\n");
        }
        for (int i = 0; i < guideCount; i++) {
            int started = 0;
            int completed = 0;
            for (int k = 0; k < errandCount; k++) {
                if (errands[k].getGuideId().equalsIgnoreCase(guides[i].getGuideId())) {
                    started++;
                    if (errands[k].isComplete()) {
                        completed++;
                    }
                }
            }
            sb.append("  ").append(guides[i].getGuideId()).append(" ").append(guides[i].getTitle())
                    .append(": started ").append(started).append(", completed ").append(completed).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ private helpers

    /** @return the place with that ID, or throws InvalidInputException when it does not exist */
    private Place requirePlace(String placeId) throws InvalidInputException {
        String id = Validator.requireText(placeId, "Place ID");
        Place p = findPlace(id);
        if (p == null) {
            throw new InvalidInputException("Place " + id + " not found.");
        }
        return p;
    }

    /** @return the index of the route linking a and b in either direction, or -1 */
    private int indexOfRoute(String a, String b) {
        for (int i = 0; i < routeCount; i++) {
            if (routes[i].connects(a, b)) {
                return i;
            }
        }
        return -1;
    }

    /** @return the errand with that ID (ignoring case), or null */
    private Errand findErrand(String errandId) {
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getId().equalsIgnoreCase(errandId)) {
                return errands[i];
            }
        }
        return null;
    }

    /** Sets the errand's title from its guide and fits its progress to the guide's step count. */
    private void linkToGuide(Errand er) {
        ErrandGuide g = findGuide(er.getGuideId());
        if (g == null) {
            er.setGuideTitle(er.getGuideId() + " (guide removed)");
        } else {
            er.setGuideTitle(g.getTitle());
            if (er.getStepCount() != g.getStepCount()) {
                er.fitProgress(g.getStepCount());
            }
        }
    }

    /** @return the next errand ID: E + (largest number so far + 1), three digits */
    private String nextErrandId() {
        int max = 0;
        for (int i = 0; i < errandCount; i++) {
            max = Math.max(max, FileManager.numberPart(errands[i].getId()));
        }
        return FileManager.formatId("E", max + 1, 3);
    }

    /** Adds a place, doubling the array when it is full. */
    private void addPlaceToArray(Place p) {
        if (placeCount == places.length) {
            Place[] bigger = new Place[places.length * 2];
            for (int i = 0; i < placeCount; i++) {
                bigger[i] = places[i];
            }
            places = bigger;
        }
        places[placeCount] = p;
        placeCount++;
    }

    /** Adds a route, doubling the array when it is full. */
    private void addRouteToArray(Route r) {
        if (routeCount == routes.length) {
            Route[] bigger = new Route[routes.length * 2];
            for (int i = 0; i < routeCount; i++) {
                bigger[i] = routes[i];
            }
            routes = bigger;
        }
        routes[routeCount] = r;
        routeCount++;
    }

    /** Adds a guide, doubling the array when it is full. */
    private void addGuideToArray(ErrandGuide g) {
        if (guideCount == guides.length) {
            ErrandGuide[] bigger = new ErrandGuide[guides.length * 2];
            for (int i = 0; i < guideCount; i++) {
                bigger[i] = guides[i];
            }
            guides = bigger;
        }
        guides[guideCount] = g;
        guideCount++;
    }

    /** Adds an errand, doubling the array when it is full. */
    private void addErrandToArray(Errand er) {
        if (errandCount == errands.length) {
            Errand[] bigger = new Errand[errands.length * 2];
            for (int i = 0; i < errandCount; i++) {
                bigger[i] = errands[i];
            }
            errands = bigger;
        }
        errands[errandCount] = er;
        errandCount++;
    }
}
