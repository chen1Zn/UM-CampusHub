package campus.model;

import campus.exception.InvalidInputException;

/**
 * A place on the UM campus (faculty, library, office, clinic ...).
 * Stored in places.txt as: placeId|name|description|openingHours|note|x|y
 * where x and y are the pixel position on the campus map image (-1 when not placed yet).
 * Old 5-field lines are still accepted and load as "not on the map".
 * A place is campus information, not a student record, so it is not a CampusRecord.
 */
public class Place {
    private String placeId;
    private String name;
    private String description;
    private String openingHours;
    private String note;
    /** Pixel x on the campus map image, -1 when the place is not on the map yet. */
    private int x = -1;
    /** Pixel y on the campus map image, -1 when the place is not on the map yet. */
    private int y = -1;

    /**
     * Creates a place.
     * @param placeId two-digit ID such as P01
     * @param name short name, e.g. "FSKTM"
     * @param description what the place is
     * @param openingHours opening hours as free text
     * @param note extra hint ("-" when empty)
     */
    public Place(String placeId, String name, String description, String openingHours, String note) {
        this.placeId = placeId;
        this.name = name;
        this.description = description;
        this.openingHours = openingHours;
        this.note = note;
    }

    /**
     * Creates a place that already has a position on the campus map.
     * @param placeId two-digit ID such as P01
     * @param name short name
     * @param description what the place is
     * @param openingHours opening hours as free text
     * @param note extra hint ("-" when empty)
     * @param x pixel x on the map image (-1 when not placed)
     * @param y pixel y on the map image (-1 when not placed)
     */
    public Place(String placeId, String name, String description, String openingHours, String note, int x, int y) {
        this(placeId, name, description, openingHours, note);
        this.x = x;
        this.y = y;
    }

    /** @return pixel x on the map image, -1 when not placed */
    public int getX() {
        return x;
    }

    /** @return pixel y on the map image, -1 when not placed */
    public int getY() {
        return y;
    }

    /** @return true when the place has a position on the campus map */
    public boolean isOnMap() {
        return x >= 0 && y >= 0;
    }

    /**
     * Moves the place to a new position on the campus map.
     * @param x pixel x on the map image
     * @param y pixel y on the map image
     */
    public void setLocation(int x, int y) {
        this.x = x;
        this.y = y;
    }

    /** @return the place ID, e.g. P01 */
    public String getPlaceId() {
        return placeId;
    }

    /** @return the place name */
    public String getName() {
        return name;
    }

    /** @return what the place is */
    public String getDescription() {
        return description;
    }

    /** @return the opening hours text */
    public String getOpeningHours() {
        return openingHours;
    }

    /** @return the extra note ("-" when empty) */
    public String getNote() {
        return note;
    }

    /**
     * Checks whether a keyword appears in the ID, name, description, opening hours or note.
     * @param keywordLower keyword already in lower case
     * @return true when it matches (ignoring case)
     */
    public boolean matches(String keywordLower) {
        return placeId.toLowerCase().contains(keywordLower)
                || name.toLowerCase().contains(keywordLower)
                || description.toLowerCase().contains(keywordLower)
                || openingHours.toLowerCase().contains(keywordLower)
                || note.toLowerCase().contains(keywordLower);
    }

    /** @return one line for the AI prompt: name - description - openingHours - note */
    public String toPromptLine() {
        return name + " - " + description + " - " + openingHours + " - " + note;
    }

    /** @return one line of places.txt */
    public String toFileLine() {
        return placeId + "|" + name + "|" + description + "|" + openingHours + "|" + note + "|" + x + "|" + y;
    }

    /**
     * Rebuilds a place from one line of places.txt.
     * @param line the text line
     * @return the place
     * Accepts the new 7-field format and the old 5-field format (no map position).
     * @throws InvalidInputException when the field count is wrong, the ID/name is empty
     *         or x/y are not whole numbers
     */
    public static Place fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 5 && f.length != 7) {
            throw new InvalidInputException("Bad place line (need 7 fields): " + line);
        }
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
            throw new InvalidInputException("Place ID and name cannot be empty: " + line);
        }
        int px = -1;
        int py = -1;
        if (f.length == 7) {
            try {
                px = Integer.parseInt(f[5].trim());
                py = Integer.parseInt(f[6].trim());
            } catch (NumberFormatException e) {
                throw new InvalidInputException("Place map position is not a number: " + line);
            }
            if (px < 0 || py < 0) {
                px = -1;
                py = -1;
            }
        }
        return new Place(f[0].trim(), f[1].trim(), f[2].trim(), f[3].trim(), f[4].trim(), px, py);
    }

    /** @return a short label such as "P01 - FSKTM" for lists and menus */
    @Override
    public String toString() {
        return placeId + " - " + name;
    }
}
