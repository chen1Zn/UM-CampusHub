package campus.ui.gui;

import campus.model.Place;
import campus.model.Route;
import campus.model.RoutePlan;
import campus.service.CampusDeskService;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;

/**
 * Draws the UM campus map (data/campus_map.png, from OpenStreetMap) with a marker for every
 * place and, when a route is planned, the walking route along the roads.
 * The user can zoom with the mouse wheel, drag to move the map and double-click to fit it again.
 * Clicking a marker tells the listener which place was clicked; in "pick" mode (admins)
 * clicking anywhere on the map reports the map pixel instead.
 */
public class CampusMapPanel extends JPanel {

    /** Receives clicks from the map. */
    public interface MapListener {
        /**
         * Called when the user clicks a place marker.
         * @param place the place that was clicked
         */
        void placeClicked(Place place);

        /**
         * Called in pick mode when the user clicks the map.
         * @param mapX pixel x on the map image
         * @param mapY pixel y on the map image
         */
        void mapPointPicked(int mapX, int mapY);
    }

    /** File of the map image, relative to the program's working folder. */
    public static final String MAP_FILE = "data/campus_map.png";

    private static final Color ROUTE_COLOR = new Color(0, 102, 204);
    private static final Color START_COLOR = new Color(30, 150, 60);
    private static final Color END_COLOR = new Color(210, 40, 40);
    private static final Color VIA_COLOR = new Color(240, 140, 0);
    private static final Color PLACE_COLOR = new Color(60, 70, 90);
    private static final double MAX_SCALE = 3.0;

    private final BufferedImage mapImage;
    private final int mapWidth;
    private final int mapHeight;
    private Place[] places = new Place[0];
    private RoutePlan plan;
    private String fromId;
    private String toId;
    private boolean pickMode;
    private String pickMessage = "";
    private MapListener listener;

    /** Current zoom: screen pixels per map pixel. 0 means "not set yet, fit on first paint". */
    private double scale = 0;
    /** Screen position of map pixel (0, 0). */
    private double offsetX;
    private double offsetY;
    private int pressX;
    private int pressY;
    private boolean dragging;
    /** Label boxes already drawn in the current paint, so later labels can avoid them. */
    private Rectangle[] usedBoxes = new Rectangle[16];
    private int usedCount = 0;

    /** Builds the map panel and loads the map image (a missing image is shown as a grey area). */
    public CampusMapPanel() {
        BufferedImage img = null;
        try {
            File f = campus.util.FileManager.inProject(MAP_FILE);
            if (f.exists()) {
                img = ImageIO.read(f);
            }
        } catch (IOException e) {
            img = null;
        }
        mapImage = img;
        mapWidth = (img != null) ? img.getWidth() : CampusDeskService.MAP_WIDTH;
        mapHeight = (img != null) ? img.getHeight() : CampusDeskService.MAP_HEIGHT;
        setBackground(new Color(236, 236, 236));
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                pressX = e.getX();
                pressY = e.getY();
                dragging = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (Math.abs(e.getX() - pressX) + Math.abs(e.getY() - pressY) > 3) {
                    dragging = true;
                }
                if (dragging) {
                    offsetX += e.getX() - pressX;
                    offsetY += e.getY() - pressY;
                    pressX = e.getX();
                    pressY = e.getY();
                    clampView();
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!dragging) {
                    handleClick(e);
                }
                dragging = false;
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                double factor = (e.getWheelRotation() < 0) ? 1.2 : 1 / 1.2;
                zoomAt(e.getX(), e.getY(), scale * factor);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    /** @return true when the map image file was found and loaded */
    public boolean hasMapImage() {
        return mapImage != null;
    }

    /** @param listener receives marker clicks and picked points */
    public void setMapListener(MapListener listener) {
        this.listener = listener;
    }

    /**
     * Sets the places to draw.
     * @param places every campus place (places not on the map are skipped)
     */
    public void setPlaces(Place[] places) {
        this.places = places;
        repaint();
    }

    /**
     * Highlights the chosen start and destination before a route is shown.
     * @param fromId start place ID, or null
     * @param toId destination place ID, or null
     */
    public void setSelection(String fromId, String toId) {
        this.fromId = fromId;
        this.toId = toId;
        repaint();
    }

    /**
     * Shows a planned route and zooms to it, or clears the route when plan is null.
     * @param plan the route to draw, or null
     */
    public void setPlan(RoutePlan plan) {
        this.plan = plan;
        if (plan != null) {
            zoomToPlan();
        }
        repaint();
    }

    /**
     * Turns the admin "click to place" mode on or off.
     * @param on true to report clicks as map points
     * @param message banner shown at the top of the map while picking
     */
    public void setPickMode(boolean on, String message) {
        pickMode = on;
        pickMessage = (message == null) ? "" : message;
        setCursor(on ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
        repaint();
    }

    /** Fits the whole map into the panel again. */
    public void fitToPanel() {
        if (getWidth() <= 0 || getHeight() <= 0) {
            scale = 0;
            return;
        }
        scale = fitScale();
        offsetX = (getWidth() - mapWidth * scale) / 2;
        offsetY = (getHeight() - mapHeight * scale) / 2;
        repaint();
    }

    // ------------------------------------------------------------------ drawing

    /** Paints the map, the route and the markers. */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (scale <= 0) {
            fitToPanel();
            if (plan != null) {
                zoomToPlan();
            }
        }
        Graphics2D g2 = (Graphics2D) g.create();
        usedCount = 0;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        int drawW = (int) Math.round(mapWidth * scale);
        int drawH = (int) Math.round(mapHeight * scale);
        int left = (int) Math.round(offsetX);
        int top = (int) Math.round(offsetY);
        if (mapImage != null) {
            g2.drawImage(mapImage, left, top, drawW, drawH, null);
        } else {
            g2.setColor(new Color(250, 250, 245));
            g2.fillRect(left, top, drawW, drawH);
            g2.setColor(Color.GRAY);
            g2.drawRect(left, top, drawW, drawH);
            drawBanner(g2, "Map image not found (" + MAP_FILE + ") - markers and routes are still shown",
                    new Color(120, 120, 120));
        }
        if (plan != null) {
            // soften the map so the route stands out
            Composite old = g2.getComposite();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.28f));
            g2.setColor(Color.WHITE);
            g2.fillRect(left, top, drawW, drawH);
            g2.setComposite(old);
            drawPlan(g2);
        }
        drawMarkers(g2);
        drawLegend(g2);
        if (pickMode) {
            drawBanner(g2, pickMessage, new Color(0, 90, 170));
        }
        drawAttribution(g2);
        g2.dispose();
    }

    /** Draws every leg of the planned route along its road points, with arrows and minute labels. */
    private void drawPlan(Graphics2D g2) {
        Route[] legs = plan.getLegs();
        Place[] stops = plan.getStops();
        for (int i = 0; i < legs.length; i++) {
            int[] xs = legPointsX(legs[i], stops[i], stops[i + 1]);
            int[] ys = legPointsY(legs[i], stops[i], stops[i + 1]);
            if (xs.length < 2) {
                continue;
            }
            Path2D.Double path = new Path2D.Double();
            path.moveTo(sx(xs[0]), sy(ys[0]));
            for (int k = 1; k < xs.length; k++) {
                path.lineTo(sx(xs[k]), sy(ys[k]));
            }
            g2.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 255, 255, 230));
            g2.draw(path);
            g2.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(ROUTE_COLOR);
            g2.draw(path);
            drawArrows(g2, xs, ys);
            int mid = xs.length / 2;
            double lx = (sx(xs[mid - 1]) + sx(xs[mid])) / 2;
            double ly = (sy(ys[mid - 1]) + sy(ys[mid])) / 2;
            drawLabel(g2, legs[i].getMinutes() + " min", (int) lx, (int) ly, ROUTE_COLOR, Color.WHITE, true);
        }
    }

    /** Draws small white arrowheads along a leg, pointing in the walking direction. */
    private void drawArrows(Graphics2D g2, int[] xs, int[] ys) {
        g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(Color.WHITE);
        double gap = 70;
        double carried = gap / 2;
        for (int k = 1; k < xs.length; k++) {
            double x1 = sx(xs[k - 1]);
            double y1 = sy(ys[k - 1]);
            double x2 = sx(xs[k]);
            double y2 = sy(ys[k]);
            double len = Math.hypot(x2 - x1, y2 - y1);
            if (len < 1) {
                continue;
            }
            double ux = (x2 - x1) / len;
            double uy = (y2 - y1) / len;
            double pos = carried;
            while (pos < len) {
                double cx = x1 + ux * pos;
                double cy = y1 + uy * pos;
                Path2D.Double arrow = new Path2D.Double();
                arrow.moveTo(cx - ux * 4 - uy * 4, cy - uy * 4 + ux * 4);
                arrow.lineTo(cx + ux * 3, cy + uy * 3);
                arrow.lineTo(cx - ux * 4 + uy * 4, cy - uy * 4 - ux * 4);
                g2.draw(arrow);
                pos += gap;
            }
            carried = pos - len;
        }
    }

    /** Draws a marker and a name label for every place that is on the map. */
    private void drawMarkers(Graphics2D g2) {
        for (int i = 0; i < places.length; i++) {
            if (places[i].isOnMap()) {
                int r = (roleOf(places[i]) == 0) ? 7 : 10;
                remember(new Rectangle((int) sx(places[i].getX()) - r, (int) sy(places[i].getY()) - r, r * 2, r * 2));
            }
        }
        // two passes: start / destination / stops first so their labels get the best spots
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < places.length; i++) {
                if (places[i].isOnMap() && ((roleOf(places[i]) != 0) == (pass == 0))) {
                    drawMarker(g2, places[i]);
                }
            }
        }
    }

    /** Draws one place marker with its name label. */
    private void drawMarker(Graphics2D g2, Place p) {
        int role = roleOf(p);
        int x = (int) sx(p.getX());
        int y = (int) sy(p.getY());
        int r = (role == 0) ? 7 : 10;
        Color fill = PLACE_COLOR;
        if (role == 1) {
            fill = START_COLOR;
        } else if (role == 2) {
            fill = END_COLOR;
        } else if (role == 3) {
            fill = VIA_COLOR;
        }
        g2.setColor(new Color(0, 0, 0, 60));
        g2.fillOval(x - r + 1, y - r + 2, r * 2, r * 2);
        g2.setColor(fill);
        g2.fillOval(x - r, y - r, r * 2, r * 2);
        g2.setStroke(new BasicStroke(2.5f));
        g2.setColor(Color.WHITE);
        g2.drawOval(x - r, y - r, r * 2, r * 2);
        String text = shortName(p.getName());
        if (role == 1) {
            text = "Start: " + text;
        } else if (role == 2) {
            text = "Destination: " + text;
        }
        Color border = (role == 0) ? new Color(160, 160, 160) : fill;
        drawPlaceLabel(g2, text, x, y, r, border);
    }

    /**
     * Draws a rounded text box.
     * @param centered true to centre the box on (x, y); false to start it at x, centred vertically on y
     */
    private void drawLabel(Graphics2D g2, String text, int x, int y, Color background, Color accent, boolean centered) {
        g2.setFont(getFont().deriveFont(Font.BOLD, 12.5f));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 12;
        int h = fm.getHeight() + 4;
        int bx = centered ? x - w / 2 : x;
        int by = y - h / 2;
        paintBox(g2, text, bx, by, w, h, background, accent, centered);
    }

    /**
     * Draws a place name next to its marker, trying right, left, below and above the marker
     * and using the first spot that does not cover a label drawn before it.
     */
    private void drawPlaceLabel(Graphics2D g2, String text, int x, int y, int r, Color accent) {
        g2.setFont(getFont().deriveFont(Font.BOLD, 12.5f));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 12;
        int h = fm.getHeight() + 4;
        int[] bxs = {x + r + 6, x - r - 6 - w, x - w / 2, x - w / 2, x + r + 6, x - r - 6 - w};
        int[] bys = {y - h / 2, y - h / 2, y + r + 4, y - r - 4 - h, y + r + 2, y - r - 2 - h};
        int pick = 0;
        for (int i = 0; i < bxs.length; i++) {
            if (isFree(new Rectangle(bxs[i], bys[i], w, h))) {
                pick = i;
                break;
            }
        }
        paintBox(g2, text, bxs[pick], bys[pick], w, h, Color.WHITE, accent, false);
    }

    /** @return true when the box does not overlap any label box drawn so far */
    private boolean isFree(Rectangle box) {
        for (int i = 0; i < usedCount; i++) {
            if (usedBoxes[i].intersects(box)) {
                return false;
            }
        }
        return true;
    }

    /** Remembers a drawn box (grows the array by copying when it is full). */
    private void remember(Rectangle box) {
        if (usedCount == usedBoxes.length) {
            Rectangle[] bigger = new Rectangle[usedBoxes.length * 2];
            for (int i = 0; i < usedCount; i++) {
                bigger[i] = usedBoxes[i];
            }
            usedBoxes = bigger;
        }
        usedBoxes[usedCount] = box;
        usedCount++;
    }

    /** Paints one rounded text box at (bx, by) and remembers it. */
    private void paintBox(Graphics2D g2, String text, int bx, int by, int w, int h,
                          Color background, Color accent, boolean centered) {
        FontMetrics fm = g2.getFontMetrics();
        remember(new Rectangle(bx - 2, by - 2, w + 4, h + 4));
        g2.setColor(new Color(0, 0, 0, 50));
        g2.fillRoundRect(bx + 1, by + 2, w, h, 10, 10);
        g2.setColor(background);
        g2.fillRoundRect(bx, by, w, h, 10, 10);
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(centered ? background.darker() : accent);
        g2.drawRoundRect(bx, by, w, h, 10, 10);
        g2.setColor(centered ? accent : new Color(30, 30, 30));
        g2.drawString(text, bx + 6, by + fm.getAscent() + 2);
    }

    /** Draws the colour key in the top-left corner. */
    private void drawLegend(Graphics2D g2) {
        g2.setFont(getFont().deriveFont(Font.PLAIN, 12f));
        FontMetrics fm = g2.getFontMetrics();
        String[] names = {"Start", "Stop on the way", "Destination", "Walking route"};
        Color[] colors = {START_COLOR, VIA_COLOR, END_COLOR, ROUTE_COLOR};
        int w = 150;
        int h = names.length * 18 + 26;
        g2.setColor(new Color(255, 255, 255, 225));
        g2.fillRoundRect(8, 8, w, h, 10, 10);
        g2.setColor(new Color(180, 180, 180));
        g2.drawRoundRect(8, 8, w, h, 10, 10);
        for (int i = 0; i < names.length; i++) {
            int y = 24 + i * 18;
            g2.setColor(colors[i]);
            if (i == 3) {
                g2.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(17, y - 4, 31, y - 4);
            } else {
                g2.fillOval(18, y - 10, 12, 12);
            }
            g2.setColor(new Color(40, 40, 40));
            g2.drawString(names[i], 40, y);
        }
        g2.setColor(new Color(110, 110, 110));
        g2.setFont(getFont().deriveFont(Font.PLAIN, 10.5f));
        g2.drawString("Wheel: zoom  Drag: move", 16, 24 + names.length * 18);
        g2.drawString("Double-click: fit map", 16, 24 + names.length * 18 + fm.getHeight() - 3);
    }

    /** Draws a coloured message bar across the top of the map. */
    private void drawBanner(Graphics2D g2, String text, Color color) {
        g2.setFont(getFont().deriveFont(Font.BOLD, 13f));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 24;
        int x = (getWidth() - w) / 2;
        g2.setColor(color);
        g2.fillRoundRect(x, 10, w, fm.getHeight() + 10, 12, 12);
        g2.setColor(Color.WHITE);
        g2.drawString(text, x + 12, 15 + fm.getAscent());
    }

    /** Draws the OpenStreetMap attribution in the bottom-right corner (required by its licence). */
    private void drawAttribution(Graphics2D g2) {
        String text = "Map data © OpenStreetMap contributors";
        g2.setFont(getFont().deriveFont(Font.PLAIN, 11f));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 10;
        int h = fm.getHeight() + 2;
        int x = getWidth() - w - 4;
        int y = getHeight() - h - 4;
        g2.setColor(new Color(255, 255, 255, 220));
        g2.fillRect(x, y, w, h);
        g2.setColor(new Color(60, 60, 60));
        g2.drawString(text, x + 5, y + fm.getAscent() + 1);
    }

    // ------------------------------------------------------------------ mouse and view

    /** Shows the place name, opening hours and description when the mouse is over a marker. */
    @Override
    public String getToolTipText(MouseEvent e) {
        Place p = placeAt(e.getX(), e.getY());
        if (p == null) {
            return null;
        }
        return "<html><b>" + escape(p.getName()) + "</b><br>" + escape(p.getOpeningHours())
                + "<br><i>" + escape(p.getDescription()) + "</i><br>Click to choose as start / destination</html>";
    }

    /** Sends a click to the listener: a marker click, or a picked map point in pick mode. */
    private void handleClick(MouseEvent e) {
        if (e.getClickCount() == 2 && !pickMode) {
            fitToPanel();
            return;
        }
        if (listener == null) {
            return;
        }
        if (pickMode) {
            int mx = (int) Math.round((e.getX() - offsetX) / scale);
            int my = (int) Math.round((e.getY() - offsetY) / scale);
            listener.mapPointPicked(mx, my);
            return;
        }
        Place p = placeAt(e.getX(), e.getY());
        if (p != null) {
            listener.placeClicked(p);
        }
    }

    /** @return the place whose marker is under the screen point, or null */
    private Place placeAt(int x, int y) {
        Place best = null;
        double bestDist = 14;
        for (int i = 0; i < places.length; i++) {
            if (!places[i].isOnMap()) {
                continue;
            }
            double d = Math.hypot(sx(places[i].getX()) - x, sy(places[i].getY()) - y);
            if (d <= bestDist) {
                bestDist = d;
                best = places[i];
            }
        }
        return best;
    }

    /** Zooms so that the whole planned route fits in the panel with a margin. */
    private void zoomToPlan() {
        if (getWidth() <= 0 || getHeight() <= 0 || plan == null) {
            return;
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        Route[] legs = plan.getLegs();
        Place[] stops = plan.getStops();
        for (int i = 0; i < legs.length; i++) {
            int[] xs = legPointsX(legs[i], stops[i], stops[i + 1]);
            int[] ys = legPointsY(legs[i], stops[i], stops[i + 1]);
            for (int k = 0; k < xs.length; k++) {
                minX = Math.min(minX, xs[k]);
                maxX = Math.max(maxX, xs[k]);
                minY = Math.min(minY, ys[k]);
                maxY = Math.max(maxY, ys[k]);
            }
        }
        if (minX == Integer.MAX_VALUE) {
            fitToPanel();
            return;
        }
        double margin = 110;
        double bw = (maxX - minX) + margin * 2;
        double bh = (maxY - minY) + margin * 2;
        double s = Math.min(getWidth() / bw, getHeight() / bh);
        s = Math.max(fitScale(), Math.min(1.6, s));
        scale = s;
        offsetX = getWidth() / 2.0 - ((minX + maxX) / 2.0) * scale;
        offsetY = getHeight() / 2.0 - ((minY + maxY) / 2.0) * scale;
        clampView();
    }

    /** Zooms around a screen point, keeping the map pixel under it in place. */
    private void zoomAt(int x, int y, double newScale) {
        double s = Math.max(fitScale(), Math.min(MAX_SCALE, newScale));
        double mapX = (x - offsetX) / scale;
        double mapY = (y - offsetY) / scale;
        scale = s;
        offsetX = x - mapX * scale;
        offsetY = y - mapY * scale;
        clampView();
        repaint();
    }

    /** Keeps the map from being dragged completely out of view. */
    private void clampView() {
        double w = mapWidth * scale;
        double h = mapHeight * scale;
        if (w <= getWidth()) {
            offsetX = (getWidth() - w) / 2;
        } else {
            offsetX = Math.min(0, Math.max(getWidth() - w, offsetX));
        }
        if (h <= getHeight()) {
            offsetY = (getHeight() - h) / 2;
        } else {
            offsetY = Math.min(0, Math.max(getHeight() - h, offsetY));
        }
    }

    /** @return the scale at which the whole map fits in the panel */
    private double fitScale() {
        return Math.min(getWidth() / (double) mapWidth, getHeight() / (double) mapHeight);
    }

    /** @return screen x of a map pixel x */
    private double sx(int mapX) {
        return offsetX + mapX * scale;
    }

    /** @return screen y of a map pixel y */
    private double sy(int mapY) {
        return offsetY + mapY * scale;
    }

    /** @return the x points of a leg: its road points, or a straight line between two placed stops */
    private int[] legPointsX(Route leg, Place from, Place to) {
        if (leg.hasWaypoints()) {
            return leg.getPathXs(from.getPlaceId());
        }
        if (from.isOnMap() && to.isOnMap()) {
            return new int[]{from.getX(), to.getX()};
        }
        return new int[0];
    }

    /** @return the y points of a leg, matching legPointsX */
    private int[] legPointsY(Route leg, Place from, Place to) {
        if (leg.hasWaypoints()) {
            return leg.getPathYs(from.getPlaceId());
        }
        if (from.isOnMap() && to.isOnMap()) {
            return new int[]{from.getY(), to.getY()};
        }
        return new int[0];
    }

    /** @return 0 = normal, 1 = start, 2 = destination, 3 = stop on the way */
    private int roleOf(Place p) {
        String id = p.getPlaceId();
        if (plan != null) {
            Place[] stops = plan.getStops();
            if (stops[0].getPlaceId().equals(id)) {
                return 1;
            }
            if (stops[stops.length - 1].getPlaceId().equals(id)) {
                return 2;
            }
            for (int i = 1; i < stops.length - 1; i++) {
                if (stops[i].getPlaceId().equals(id)) {
                    return 3;
                }
            }
            return 0;
        }
        if (id.equals(fromId)) {
            return 1;
        }
        if (id.equals(toId)) {
            return 2;
        }
        return 0;
    }

    /** @return the name without a bracketed part, e.g. "Main Library (Perpustakaan Utama)" gives "Main Library" */
    private static String shortName(String name) {
        int cut = name.indexOf(" (");
        return (cut > 0) ? name.substring(0, cut) : name;
    }

    /** Escapes text for the HTML tooltip. */
    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
