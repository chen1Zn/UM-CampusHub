package campus.ui.gui;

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
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.FlowLayout;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/**
 * CampusDesk tab with two parts:
 * "Campus Map" shows the UM campus map with every place and draws the planned walking route;
 * "Places, Guides & AI" has a table of places, routes, errand guides or the student's checklists,
 * buttons that differ for students and admins, and an "Ask AI" area.
 * The AI call runs in a SwingWorker so the window never freezes while waiting.
 */
public class CampusDeskPanel extends JPanel {
    private static final String VIEW_PLACES = "Places";
    private static final String VIEW_ROUTES = "Routes";
    private static final String VIEW_GUIDES = "Errand guides";
    private static final String VIEW_ERRANDS = "My checklists";

    private final CampusDeskService desk;
    private final User user;
    private final JTable table = new JTable();
    private final JLabel viewLabel = new JLabel();
    private final JTextField questionField = new JTextField(40);
    private final JButton askButton = new JButton("Ask AI");
    private final JTextArea answerArea = new JTextArea(5, 60);
    private String currentView = VIEW_PLACES;
    /** Keyword of the last place search ("" = all places). */
    private String placeKeyword = "";

    // ---- campus map view
    private final JTabbedPane subTabs = new JTabbedPane();
    private final CampusMapPanel mapPanel = new CampusMapPanel();
    private final JComboBox<String> fromBox = new JComboBox<>();
    private final JComboBox<String> toBox = new JComboBox<>();
    private final JTextArea stepsArea = new JTextArea();
    private final JButton placeButton = new JButton("Set location on map");
    /** Places in the same order as the From/To lists (index 0 of the lists is "Choose a place..."). */
    private Place[] mapPlaces = new Place[0];
    /** True when the next marker click fills the destination instead of the start. */
    private boolean nextClickIsDestination = false;
    /** Place an admin is currently putting on the map, or null. */
    private Place placing = null;

    /**
     * Builds the panel for the logged-in user.
     * @param system the shared backend
     * @param user the logged-in student or admin
     */
    public CampusDeskPanel(CampusSystem system, User user) {
        super(new BorderLayout(8, 8));
        this.desk = system.getDesk();
        this.user = user;
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // top: which list is shown
        JPanel views = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        views.add(new JLabel("Show:"));
        views.add(viewButton(VIEW_PLACES));
        views.add(viewButton(VIEW_ROUTES));
        views.add(viewButton(VIEW_GUIDES));
        if (!(user instanceof Admin)) {
            views.add(viewButton(VIEW_ERRANDS));
        }
        views.add(viewLabel);
        JPanel listPanel = new JPanel(new BorderLayout(8, 8));
        listPanel.add(views, BorderLayout.NORTH);

        listPanel.add(new JScrollPane(table), BorderLayout.CENTER);

        // bottom: action buttons + AI area
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        if (user instanceof Admin) {
            actions.add(button("Add place", () -> addPlace()));
            actions.add(button("Delete place", () -> deletePlace()));
            actions.add(button("Add route", () -> addRoute()));
            actions.add(button("Delete route", () -> deleteRoute()));
            actions.add(button("Add guide", () -> addGuide()));
            actions.add(button("Delete guide", () -> deleteGuide()));
            actions.add(button("Export report", () -> exportReport()));
        } else {
            actions.add(button("Search places", () -> searchPlaces()));
            actions.add(button("Find route", () -> findRoute()));
            actions.add(button("Start checklist", () -> startErrand()));
            actions.add(button("Tick / untick step", () -> tickStep()));
        }

        JPanel ai = new JPanel(new BorderLayout(6, 6));
        ai.setBorder(BorderFactory.createTitledBorder("Ask the CampusDesk AI assistant (max "
                + CampusDeskService.MAX_QUESTION_LENGTH + " characters)"));
        JPanel askRow = new JPanel(new BorderLayout(6, 0));
        askRow.add(questionField, BorderLayout.CENTER);
        askRow.add(askButton, BorderLayout.EAST);
        answerArea.setEditable(false);
        answerArea.setLineWrap(true);
        answerArea.setWrapStyleWord(true);
        ai.add(askRow, BorderLayout.NORTH);
        ai.add(new JScrollPane(answerArea), BorderLayout.CENTER);
        askButton.addActionListener(e -> askAI());
        questionField.addActionListener(e -> askAI());

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.add(actions, BorderLayout.NORTH);
        bottom.add(ai, BorderLayout.CENTER);
        listPanel.add(bottom, BorderLayout.SOUTH);

        subTabs.addTab("Campus Map", buildMapView());
        subTabs.addTab("Places, Guides & AI", listPanel);
        add(subTabs, BorderLayout.CENTER);

        refresh();
    }

    /**
     * Builds the map view: the campus map on the left, and on the right the start/destination
     * lists, the route buttons and the step-by-step directions.
     */
    private JPanel buildMapView() {
        JPanel view = new JPanel(new BorderLayout(8, 8));
        view.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        mapPanel.setMapListener(new CampusMapPanel.MapListener() {
            @Override
            public void placeClicked(Place place) {
                markerClicked(place);
            }

            @Override
            public void mapPointPicked(int mapX, int mapY) {
                pointPicked(mapX, mapY);
            }
        });
        view.add(mapPanel, BorderLayout.CENTER);

        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        JLabel title = new JLabel("Find a walking route");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        form.add(title);
        form.add(new JLabel("From (start)"));
        form.add(fromBox);
        form.add(new JLabel("To (destination)"));
        form.add(toBox);
        JPanel routeButtons = new JPanel(new GridLayout(1, 3, 4, 0));
        JButton show = new JButton("Show route");
        JButton swap = new JButton("Swap");
        JButton clear = new JButton("Clear");
        show.addActionListener(e -> showRoute());
        swap.addActionListener(e -> {
            int f = fromBox.getSelectedIndex();
            fromBox.setSelectedIndex(toBox.getSelectedIndex());
            toBox.setSelectedIndex(f);
            showRoute();
        });
        clear.addActionListener(e -> clearRoute());
        routeButtons.add(show);
        routeButtons.add(swap);
        routeButtons.add(clear);
        form.add(routeButtons);
        if (user instanceof Admin) {
            placeButton.addActionListener(e -> togglePlacing());
            form.add(placeButton);
        }
        JLabel hint = new JLabel("<html><i>Tip: click a marker for the start, then another for the destination.</i></html>");
        form.add(hint);

        stepsArea.setEditable(false);
        stepsArea.setLineWrap(true);
        stepsArea.setWrapStyleWord(true);
        stepsArea.setText(mapPanel.hasMapImage()
                ? "Choose a start and a destination to see the route on the map."
                : "The map image (data/campus_map.png) was not found, so only markers and routes are drawn.");
        JScrollPane stepsScroll = new JScrollPane(stepsArea);
        stepsScroll.setBorder(BorderFactory.createTitledBorder("Directions"));

        JPanel side = new JPanel(new BorderLayout(6, 6));
        side.setPreferredSize(new Dimension(310, 400));
        side.add(form, BorderLayout.NORTH);
        side.add(stepsScroll, BorderLayout.CENTER);
        view.add(side, BorderLayout.EAST);
        return view;
    }

    /** Reloads the places on the map and in the From/To lists, keeping the chosen places. */
    private void reloadMapPlaces() {
        String from = selectedPlaceId(fromBox);
        String to = selectedPlaceId(toBox);
        mapPlaces = desk.searchPlaces("");
        String[] labels = new String[mapPlaces.length + 1];
        labels[0] = "Choose a place...";
        for (int i = 0; i < mapPlaces.length; i++) {
            labels[i + 1] = mapPlaces[i].getName() + (mapPlaces[i].isOnMap() ? "" : "  (not on map yet)");
        }
        fromBox.setModel(new javax.swing.DefaultComboBoxModel<>(labels));
        toBox.setModel(new javax.swing.DefaultComboBoxModel<>(labels));
        selectPlace(fromBox, from);
        selectPlace(toBox, to);
        mapPanel.setPlaces(mapPlaces);
    }

    /** @return the place ID chosen in a From/To list, or null when nothing is chosen */
    private String selectedPlaceId(JComboBox<String> box) {
        int i = box.getSelectedIndex();
        if (i <= 0 || i > mapPlaces.length) {
            return null;
        }
        return mapPlaces[i - 1].getPlaceId();
    }

    /** Selects a place by ID in a From/To list ("Choose a place..." when not found). */
    private void selectPlace(JComboBox<String> box, String placeId) {
        int index = 0;
        for (int i = 0; i < mapPlaces.length; i++) {
            if (mapPlaces[i].getPlaceId().equals(placeId)) {
                index = i + 1;
            }
        }
        box.setSelectedIndex(index);
    }

    /** First click on a marker fills the start, the second fills the destination and shows the route. */
    private void markerClicked(Place place) {
        if (placing != null) {
            return;
        }
        if (!nextClickIsDestination) {
            selectPlace(fromBox, place.getPlaceId());
            selectPlace(toBox, null);
            mapPanel.setPlan(null);
            mapPanel.setSelection(place.getPlaceId(), null);
            stepsArea.setText("Start: " + place.getName() + "\nNow click the destination on the map.");
            nextClickIsDestination = true;
        } else {
            selectPlace(toBox, place.getPlaceId());
            nextClickIsDestination = false;
            showRoute();
        }
    }

    /** Plans the route between the chosen places and draws it on the map with step-by-step text. */
    private void showRoute() {
        String from = selectedPlaceId(fromBox);
        String to = selectedPlaceId(toBox);
        nextClickIsDestination = false;
        mapPanel.setSelection(from, to);
        if (from == null || to == null) {
            mapPanel.setPlan(null);
            GuiUtil.showError(this, "Choose both a start and a destination.");
            return;
        }
        try {
            RoutePlan plan = desk.planRoute(from, to);
            mapPanel.setPlan(plan);
            String text = plan.toStepText();
            Place[] stops = plan.getStops();
            for (int i = 0; i < stops.length; i++) {
                if (!stops[i].isOnMap()) {
                    text += "\n\nNote: " + stops[i].getName()
                            + " is not on the map yet, so that part is shown as text only.";
                }
            }
            stepsArea.setText(text);
            stepsArea.setCaretPosition(0);
        } catch (CampusException ex) {
            mapPanel.setPlan(null);
            stepsArea.setText("No route shown.");
            GuiUtil.showError(this, ex.getMessage());
        }
    }

    /** Removes the route and the chosen places from the map. */
    private void clearRoute() {
        selectPlace(fromBox, null);
        selectPlace(toBox, null);
        nextClickIsDestination = false;
        mapPanel.setPlan(null);
        mapPanel.setSelection(null, null);
        mapPanel.fitToPanel();
        stepsArea.setText("Choose a start and a destination to see the route on the map.");
    }

    /** Admin: starts (or cancels) putting a chosen place on the map with the next click. */
    private void togglePlacing() {
        if (placing != null) {
            placing = null;
            mapPanel.setPickMode(false, null);
            placeButton.setText("Set location on map");
            return;
        }
        Place p = choosePlace("Set location on map", "Which place do you want to put on the map?");
        if (p == null) {
            return;
        }
        placing = p;
        mapPanel.setPickMode(true, "Click on the map where " + p.getName() + " is");
        placeButton.setText("Cancel placing");
    }

    /** Admin: saves the clicked map point as the location of the place being placed. */
    private void pointPicked(int mapX, int mapY) {
        if (placing == null) {
            return;
        }
        try {
            desk.setPlaceLocation(placing.getPlaceId(), mapX, mapY);
            GuiUtil.showInfo(this, placing.getName() + " is now on the map.");
        } catch (CampusException ex) {
            GuiUtil.showError(this, ex.getMessage());
        }
        placing = null;
        mapPanel.setPickMode(false, null);
        placeButton.setText("Set location on map");
        refresh();
    }

    /** An action that may throw one of the custom exceptions. */
    private interface Action {
        void run() throws CampusException;
    }

    /** Creates a button whose action shows any CampusException with GuiUtil.showError. */
    private JButton button(String text, Action action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> {
            try {
                action.run();
            } catch (CampusException ex) {
                GuiUtil.showError(this, ex.getMessage());
            }
            refresh();
        });
        return b;
    }

    /** Creates a button that switches the table to another list. */
    private JButton viewButton(String view) {
        JButton b = new JButton(view);
        b.addActionListener(e -> {
            currentView = view;
            if (view.equals(VIEW_PLACES)) {
                placeKeyword = "";
            }
            refresh();
        });
        return b;
    }

    /** Redraws the table for the current view and the places on the map. */
    public void refresh() {
        reloadMapPlaces();
        if (currentView.equals(VIEW_ROUTES)) {
            showRoutes();
        } else if (currentView.equals(VIEW_GUIDES)) {
            showGuides();
        } else if (currentView.equals(VIEW_ERRANDS)) {
            showErrands();
        } else {
            showPlaces();
        }
    }

    /** Fills the table with places (filtered by the last search keyword). */
    private void showPlaces() {
        Place[] list = desk.searchPlaces(placeKeyword);
        Object[][] rows = new Object[list.length][5];
        for (int i = 0; i < list.length; i++) {
            rows[i][0] = list[i].getPlaceId();
            rows[i][1] = list[i].getName();
            rows[i][2] = list[i].getDescription();
            rows[i][3] = list[i].getOpeningHours();
            rows[i][4] = list[i].getNote();
        }
        GuiUtil.setTableData(table, rows, new String[]{"ID", "Name", "Description", "Opening hours", "Note"});
        viewLabel.setText(placeKeyword.isEmpty() ? "  Showing all places" : "  Places matching \"" + placeKeyword + "\"");
    }

    /** Fills the table with routes. */
    private void showRoutes() {
        Route[] list = desk.getRoutes();
        Object[][] rows = new Object[list.length][5];
        for (int i = 0; i < list.length; i++) {
            rows[i][0] = list[i].getFromPlaceId();
            rows[i][1] = list[i].getToPlaceId();
            rows[i][2] = placeName(list[i].getFromPlaceId()) + " <-> " + placeName(list[i].getToPlaceId());
            rows[i][3] = list[i].getMinutes();
            rows[i][4] = list[i].getDirections();
        }
        GuiUtil.setTableData(table, rows, new String[]{"From", "To", "Between", "Minutes", "Directions"});
        viewLabel.setText("  Routes work in both directions");
    }

    /** Fills the table with errand guides. */
    private void showGuides() {
        ErrandGuide[] list = desk.getGuides();
        Object[][] rows = new Object[list.length][4];
        for (int i = 0; i < list.length; i++) {
            rows[i][0] = list[i].getGuideId();
            rows[i][1] = list[i].getTitle();
            rows[i][2] = placeName(list[i].getPlaceId());
            rows[i][3] = numberedSteps(list[i]);
        }
        GuiUtil.setTableData(table, rows, new String[]{"ID", "Title", "Place", "Steps"});
        viewLabel.setText("  Select a guide and press Start checklist");
    }

    /** Fills the table with the student's checklists. */
    private void showErrands() {
        Errand[] list = desk.getErrandsOf(user.getId());
        Object[][] rows = new Object[list.length][4];
        for (int i = 0; i < list.length; i++) {
            rows[i][0] = list[i].getId();
            rows[i][1] = list[i].getSummary();
            rows[i][2] = list[i].getCreatedDate();
            rows[i][3] = checklistText(list[i]);
        }
        GuiUtil.setTableData(table, rows, new String[]{"ID", "Progress", "Started", "Steps"});
        viewLabel.setText("  Select a checklist and press Tick / untick step");
    }

    // ------------------------------------------------------------------ student actions

    /** Asks for a keyword and shows matching places. */
    private void searchPlaces() {
        String[] v = GuiUtil.askFields(this, "Search places", new String[]{"Keyword (blank = all)"}, null);
        if (v == null) {
            return;
        }
        placeKeyword = FileManager.clean(v[0]);
        currentView = VIEW_PLACES;
        if (desk.searchPlaces(placeKeyword).length == 0) {
            GuiUtil.showInfo(this, "No place matches \"" + placeKeyword + "\".");
        }
    }

    /** Lets the student pick two places, then opens the map and draws the route there. */
    private void findRoute() throws CampusException {
        Place from = choosePlace("Find route", "From:");
        if (from == null) {
            return;
        }
        Place to = choosePlace("Find route", "To:");
        if (to == null) {
            return;
        }
        desk.planRoute(from.getPlaceId(), to.getPlaceId());
        selectPlace(fromBox, from.getPlaceId());
        selectPlace(toBox, to.getPlaceId());
        subTabs.setSelectedIndex(0);
        showRoute();
    }

    /** Starts (or reopens) a checklist for the selected or chosen guide. */
    private void startErrand() throws CampusException {
        ErrandGuide g = null;
        if (currentView.equals(VIEW_GUIDES) && GuiUtil.selectedId(table) != null) {
            g = desk.findGuide(GuiUtil.selectedId(table));
        }
        if (g == null) {
            ErrandGuide[] all = desk.getGuides();
            String[] labels = new String[all.length];
            for (int i = 0; i < all.length; i++) {
                labels[i] = all[i].getGuideId() + " - " + all[i].getTitle();
            }
            int index = chooseIndex("Start checklist", "Choose an errand guide:", labels);
            if (index < 0) {
                return;
            }
            g = all[index];
        }
        int before = desk.getErrandsOf(user.getId()).length;
        Errand er = desk.startErrand(asStudent(), g.getGuideId());
        boolean isNew = desk.getErrandsOf(user.getId()).length > before;
        currentView = VIEW_ERRANDS;
        GuiUtil.showInfo(this, (isNew ? "Checklist started: " : "You already started this guide: ")
                + er.getId() + " - " + er.getSummary());
    }

    /** Lets the student pick a checklist and a step, then toggles that step. */
    private void tickStep() throws CampusException {
        Errand[] mine = desk.getErrandsOf(user.getId());
        if (mine.length == 0) {
            GuiUtil.showInfo(this, "You have not started any checklist yet. Open Errand guides and press Start checklist.");
            return;
        }
        Errand er = null;
        if (currentView.equals(VIEW_ERRANDS) && GuiUtil.selectedId(table) != null) {
            String id = GuiUtil.selectedId(table);
            for (int i = 0; i < mine.length; i++) {
                if (mine[i].getId().equals(id)) {
                    er = mine[i];
                }
            }
        }
        if (er == null) {
            String[] labels = new String[mine.length];
            for (int i = 0; i < mine.length; i++) {
                labels[i] = mine[i].getId() + " - " + mine[i].getSummary();
            }
            int index = chooseIndex("Tick / untick step", "Choose a checklist:", labels);
            if (index < 0) {
                return;
            }
            er = mine[index];
        }
        ErrandGuide g = desk.findGuide(er.getGuideId());
        String[] steps = new String[er.getStepCount()];
        for (int k = 1; k <= steps.length; k++) {
            String text = (g != null && k <= g.getStepCount()) ? g.getStep(k) : "Step " + k;
            steps[k - 1] = k + ". [" + (er.isStepDone(k) ? "x" : " ") + "] " + text;
        }
        int index = chooseIndex("Tick / untick step", er.getSummary() + "\nChoose the step to switch:", steps);
        if (index < 0) {
            return;
        }
        desk.toggleStep(asStudent(), er.getId(), index + 1);
        currentView = VIEW_ERRANDS;
    }

    // ------------------------------------------------------------------ admin actions

    /** Form for a new place. */
    private void addPlace() throws CampusException {
        String[] v = GuiUtil.askFields(this, "Add place",
                new String[]{"Name", "Description", "Opening hours", "Note (optional)"}, null);
        if (v == null) {
            return;
        }
        Place p = desk.addPlace(v[0], v[1], v[2], v[3]);
        currentView = VIEW_PLACES;
        placeKeyword = "";
        GuiUtil.showInfo(this, "Added place " + p.getPlaceId() + " - " + p.getName() + ".");
    }

    /** Deletes the selected or chosen place after confirmation. */
    private void deletePlace() throws CampusException {
        Place p = null;
        if (currentView.equals(VIEW_PLACES) && GuiUtil.selectedId(table) != null) {
            p = desk.findPlace(GuiUtil.selectedId(table));
        }
        if (p == null) {
            p = choosePlace("Delete place", "Place to delete:");
        }
        if (p == null || !GuiUtil.confirm(this, "Delete " + p.getPlaceId() + " - " + p.getName() + "?")) {
            return;
        }
        desk.deletePlace(p.getPlaceId());
        currentView = VIEW_PLACES;
    }

    /** Form for a new route. */
    private void addRoute() throws CampusException {
        Place from = choosePlace("Add route", "From:");
        if (from == null) {
            return;
        }
        Place to = choosePlace("Add route", "To:");
        if (to == null) {
            return;
        }
        String[] v = GuiUtil.askFields(this, "Add route " + from.getName() + " -> " + to.getName(),
                new String[]{"Directions", "Walking minutes (1-300)"}, null);
        if (v == null) {
            return;
        }
        int minutes = Validator.requireInt(v[1], 1, 300, "Minutes");
        desk.addRoute(from.getPlaceId(), to.getPlaceId(), v[0], minutes);
        currentView = VIEW_ROUTES;
    }

    /** Deletes a chosen route after confirmation. */
    private void deleteRoute() throws CampusException {
        Route[] all = desk.getRoutes();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].getFromPlaceId() + " <-> " + all[i].getToPlaceId() + "  ("
                    + placeName(all[i].getFromPlaceId()) + " / " + placeName(all[i].getToPlaceId()) + ")";
        }
        int index = chooseIndex("Delete route", "Route to delete:", labels);
        if (index < 0 || !GuiUtil.confirm(this, "Delete route " + labels[index] + "?")) {
            return;
        }
        desk.deleteRoute(all[index].getFromPlaceId(), all[index].getToPlaceId());
        currentView = VIEW_ROUTES;
    }

    /** Form for a new errand guide. */
    private void addGuide() throws CampusException {
        Place p = choosePlace("Add guide", "Where is this errand done?");
        if (p == null) {
            return;
        }
        String[] v = GuiUtil.askFields(this, "Add guide at " + p.getName(),
                new String[]{"Title", "Steps separated by ;"}, null);
        if (v == null) {
            return;
        }
        ErrandGuide g = desk.addGuide(v[0], p.getPlaceId(), v[1]);
        currentView = VIEW_GUIDES;
        GuiUtil.showInfo(this, "Added guide " + g.getGuideId() + " with " + g.getStepCount() + " steps.");
    }

    /** Deletes the selected or chosen guide after confirmation. */
    private void deleteGuide() throws CampusException {
        ErrandGuide g = null;
        if (currentView.equals(VIEW_GUIDES) && GuiUtil.selectedId(table) != null) {
            g = desk.findGuide(GuiUtil.selectedId(table));
        }
        if (g == null) {
            ErrandGuide[] all = desk.getGuides();
            String[] labels = new String[all.length];
            for (int i = 0; i < all.length; i++) {
                labels[i] = all[i].getGuideId() + " - " + all[i].getTitle();
            }
            int index = chooseIndex("Delete guide", "Guide to delete:", labels);
            if (index < 0) {
                return;
            }
            g = all[index];
        }
        if (!GuiUtil.confirm(this, "Delete guide " + g.getGuideId() + " - " + g.getTitle() + "?")) {
            return;
        }
        desk.deleteGuide(g.getGuideId());
        currentView = VIEW_GUIDES;
    }

    /** Writes the CampusDesk report file and shows its path. */
    private void exportReport() {
        String path = FileManager.writeReport("campusdesk", desk.buildReport());
        if (path == null) {
            GuiUtil.showError(this, "The report file could not be written.");
        } else {
            GuiUtil.showInfo(this, "Report saved to " + path + "\n\n" + desk.buildReport());
        }
    }

    // ------------------------------------------------------------------ AI

    /**
     * Sends the question to the AI in a background thread (SwingWorker) and shows the answer.
     * When the AI is unavailable, the fallback message is shown and everything else keeps working.
     */
    private void askAI() {
        if (!askButton.isEnabled()) {
            return;
        }
        final String question = questionField.getText();
        askButton.setEnabled(false);
        answerArea.setText("Asking the AI assistant, please wait...");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return desk.askAI(question);
            }

            @Override
            protected void done() {
                askButton.setEnabled(true);
                try {
                    answerArea.setText(get());
                    answerArea.setCaretPosition(0);
                } catch (InterruptedException e) {
                    answerArea.setText("The request was interrupted.");
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof AIServiceException) {
                        String msg = "AI assistant is unavailable right now (" + cause.getMessage()
                                + "). Other features still work.";
                        answerArea.setText(msg);
                        GuiUtil.showError(CampusDeskPanel.this, msg);
                    } else if (cause instanceof CampusException) {
                        answerArea.setText("");
                        GuiUtil.showError(CampusDeskPanel.this, cause.getMessage());
                    } else {
                        answerArea.setText("");
                        GuiUtil.showError(CampusDeskPanel.this, "Unexpected error: " + cause);
                    }
                }
            }
        }.execute();
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Shows a list of labels and returns the position of the chosen one.
     * @return the index, or -1 when cancelled or the list is empty
     */
    private int chooseIndex(String title, String message, String[] labels) {
        if (labels.length == 0) {
            GuiUtil.showInfo(this, "There is nothing to choose from yet.");
            return -1;
        }
        String chosen = GuiUtil.askChoice(this, title, message, labels);
        if (chosen == null) {
            return -1;
        }
        for (int i = 0; i < labels.length; i++) {
            if (labels[i].equals(chosen)) {
                return i;
            }
        }
        return -1;
    }

    /** Lets the user pick a place from a list. @return the place, or null when cancelled */
    private Place choosePlace(String title, String message) {
        Place[] all = desk.searchPlaces("");
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].getPlaceId() + " - " + all[i].getName();
        }
        int index = chooseIndex(title, message, labels);
        return index < 0 ? null : all[index];
    }

    /** @return the logged-in user as a Student (only called from student buttons) */
    private Student asStudent() {
        return (user instanceof Student) ? (Student) user : null;
    }

    /** @return the place name for an ID, or the ID itself when the place is unknown */
    private String placeName(String placeId) {
        Place p = desk.findPlace(placeId);
        return p == null ? placeId : p.getName();
    }

    /** @return "1. step; 2. step; ..." */
    private static String numberedSteps(ErrandGuide g) {
        StringBuilder sb = new StringBuilder();
        String[] steps = g.getSteps();
        for (int i = 0; i < steps.length; i++) {
            if (i > 0) {
                sb.append("   ");
            }
            sb.append(i + 1).append(". ").append(steps[i]);
        }
        return sb.toString();
    }

    /** @return the checklist as "[x] step   [ ] step ..." */
    private String checklistText(Errand er) {
        ErrandGuide g = desk.findGuide(er.getGuideId());
        StringBuilder sb = new StringBuilder();
        for (int k = 1; k <= er.getStepCount(); k++) {
            if (k > 1) {
                sb.append("   ");
            }
            String text = (g != null && k <= g.getStepCount()) ? g.getStep(k) : "Step " + k;
            sb.append("[").append(er.isStepDone(k) ? "x" : " ").append("] ").append(text);
        }
        return sb.toString();
    }
}
