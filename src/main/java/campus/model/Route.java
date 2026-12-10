package campus.model;

import campus.exception.InvalidInputException;

/**
 * A walking route between two campus places: text directions plus, optionally,
 * the points along the road so it can be drawn on the campus map.
 * Stored in routes.txt as: fromPlaceId|toPlaceId|directions|minutes|waypoints
 * where waypoints is "x,y;x,y;..." in map pixels from the start to the end, or "-".
 * Old 4-field lines are still accepted (no waypoints).
 * One route serves both directions (A to B and B to A).
 */
public class Route {
    private String fromPlaceId;
    private String toPlaceId;
    private String directions;
    private int minutes;
    /** X pixels of the road points from the start place to the end place (length 0 when none). */
    private int[] waypointXs = new int[0];
    /** Y pixels of the road points, same length as waypointXs. */
    private int[] waypointYs = new int[0];

    /**
     * Creates a route.
     * @param fromPlaceId start place ID
     * @param toPlaceId end place ID
     * @param directions text directions from the start to the end
     * @param minutes estimated walking time in minutes
     */
    public Route(String fromPlaceId, String toPlaceId, String directions, int minutes) {
        this.fromPlaceId = fromPlaceId;
        this.toPlaceId = toPlaceId;
        this.directions = directions;
        this.minutes = minutes;
    }

    /**
     * Creates a route with road points for the map.
     * @param fromPlaceId start place ID
     * @param toPlaceId end place ID
     * @param directions text directions from the start to the end
     * @param minutes estimated walking time in minutes
     * @param xs x pixels of the road points (start to end)
     * @param ys y pixels of the road points, same length as xs
     */
    public Route(String fromPlaceId, String toPlaceId, String directions, int minutes, int[] xs, int[] ys) {
        this(fromPlaceId, toPlaceId, directions, minutes);
        this.waypointXs = xs;
        this.waypointYs = ys;
    }

    /** @return true when the route has road points to draw on the map */
    public boolean hasWaypoints() {
        return waypointXs.length >= 2;
    }

    /**
     * Gives the x pixels of the road points, walking from the given place.
     * @param fromPlaceId the place the walk starts at (either end of the route)
     * @return a new array; reversed when walking from the route's end place
     */
    public int[] getPathXs(String fromPlaceId) {
        return ordered(waypointXs, fromPlaceId);
    }

    /**
     * Gives the y pixels of the road points, walking from the given place.
     * @param fromPlaceId the place the walk starts at (either end of the route)
     * @return a new array; reversed when walking from the route's end place
     */
    public int[] getPathYs(String fromPlaceId) {
        return ordered(waypointYs, fromPlaceId);
    }

    /**
     * Gives the other end of the route.
     * @param placeId one end
     * @return the place ID at the other end
     */
    public String otherEnd(String placeId) {
        return fromPlaceId.equalsIgnoreCase(placeId) ? toPlaceId : fromPlaceId;
    }

    /** Copies the points in walking order (reversed when starting from the end place). */
    private int[] ordered(int[] values, String fromPlaceId) {
        int[] copy = new int[values.length];
        boolean reverse = toPlaceId.equalsIgnoreCase(fromPlaceId) && !fromPlaceId.equalsIgnoreCase(this.fromPlaceId);
        for (int i = 0; i < values.length; i++) {
            copy[i] = reverse ? values[values.length - 1 - i] : values[i];
        }
        return copy;
    }

    /** @return the start place ID */
    public String getFromPlaceId() {
        return fromPlaceId;
    }

    /** @return the end place ID */
    public String getToPlaceId() {
        return toPlaceId;
    }

    /** @return the text directions (written from the start place to the end place) */
    public String getDirections() {
        return directions;
    }

    /** @return the estimated walking time in minutes */
    public int getMinutes() {
        return minutes;
    }

    /**
     * Checks whether this route links two places, in either direction.
     * @param a one place ID
     * @param b the other place ID
     * @return true for A to B or B to A
     */
    public boolean connects(String a, String b) {
        return (fromPlaceId.equalsIgnoreCase(a) && toPlaceId.equalsIgnoreCase(b))
                || (fromPlaceId.equalsIgnoreCase(b) && toPlaceId.equalsIgnoreCase(a));
    }

    /**
     * Checks whether the route starts or ends at a place.
     * @param placeId place ID
     * @return true when the place is one of the two ends
     */
    public boolean uses(String placeId) {
        return fromPlaceId.equalsIgnoreCase(placeId) || toPlaceId.equalsIgnoreCase(placeId);
    }

    /** @return one line of routes.txt */
    public String toFileLine() {
        String points = "-";
        if (waypointXs.length > 0) {
            points = "";
            for (int i = 0; i < waypointXs.length; i++) {
                points += (i == 0 ? "" : ";") + waypointXs[i] + "," + waypointYs[i];
            }
        }
        return fromPlaceId + "|" + toPlaceId + "|" + directions + "|" + minutes + "|" + points;
    }

    /**
     * Rebuilds a route from one line of routes.txt.
     * @param line the text line
     * @return the route
     * Accepts the new 5-field format and the old 4-field format (no road points).
     * @throws InvalidInputException when the field count is wrong, minutes is not a number
     *         or the road points are not written as x,y;x,y
     */
    public static Route fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 4 && f.length != 5) {
            throw new InvalidInputException("Bad route line (need 5 fields): " + line);
        }
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
            throw new InvalidInputException("Route place IDs cannot be empty: " + line);
        }
        int minutes;
        try {
            minutes = Integer.parseInt(f[3].trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Route minutes is not a number: " + line);
        }
        if (minutes < 0) {
            throw new InvalidInputException("Route minutes cannot be negative: " + line);
        }
        int[] xs = new int[0];
        int[] ys = new int[0];
        if (f.length == 5 && !f[4].trim().isEmpty() && !f[4].trim().equals("-")) {
            String[] pairs = f[4].trim().split(";");
            xs = new int[pairs.length];
            ys = new int[pairs.length];
            for (int i = 0; i < pairs.length; i++) {
                String[] xy = pairs[i].split(",");
                if (xy.length != 2) {
                    throw new InvalidInputException("Route road point must be x,y: " + line);
                }
                try {
                    xs[i] = Integer.parseInt(xy[0].trim());
                    ys[i] = Integer.parseInt(xy[1].trim());
                } catch (NumberFormatException e) {
                    throw new InvalidInputException("Route road point is not a number: " + line);
                }
            }
        }
        return new Route(f[0].trim(), f[1].trim(), f[2].trim(), minutes, xs, ys);
    }

    /** @return a short label such as "P01 <-> P02 (8 min)" for lists and menus */
    @Override
    public String toString() {
        return fromPlaceId + " <-> " + toPlaceId + " (" + minutes + " min)";
    }
}
