package campus.model;

/**
 * The result of planning a walk across campus: the places passed in order
 * and the route used for each leg, plus the total walking time.
 * Built by CampusDeskService.planRoute with plain arrays.
 */
public class RoutePlan {
    private final Place[] stops;
    private final Route[] legs;
    private final int totalMinutes;

    /**
     * Creates a plan.
     * @param stops places from the start to the destination (at least 2)
     * @param legs the route of each leg; legs[i] goes from stops[i] to stops[i + 1]
     * @param totalMinutes sum of the legs' minutes
     */
    public RoutePlan(Place[] stops, Route[] legs, int totalMinutes) {
        this.stops = stops;
        this.legs = legs;
        this.totalMinutes = totalMinutes;
    }

    /** @return the places from start to destination (a copy) */
    public Place[] getStops() {
        Place[] copy = new Place[stops.length];
        for (int i = 0; i < stops.length; i++) {
            copy[i] = stops[i];
        }
        return copy;
    }

    /** @return the routes of every leg (a copy) */
    public Route[] getLegs() {
        Route[] copy = new Route[legs.length];
        for (int i = 0; i < legs.length; i++) {
            copy[i] = legs[i];
        }
        return copy;
    }

    /** @return the number of legs */
    public int getLegCount() {
        return legs.length;
    }

    /**
     * @param i leg number starting from 0
     * @return the ID of the place where leg i starts
     */
    public String getLegFrom(int i) {
        return stops[i].getPlaceId();
    }

    /** @return the total walking time in minutes */
    public int getTotalMinutes() {
        return totalMinutes;
    }

    /** @return the starting place */
    public Place getStart() {
        return stops[0];
    }

    /** @return the destination */
    public Place getDestination() {
        return stops[stops.length - 1];
    }

    /**
     * Builds the step-by-step text used by both user interfaces.
     * @return lines such as "Step 1: FSKTM -> Student Health Clinic (11 min)" with directions and a total
     */
    public String toStepText() {
        StringBuilder sb = new StringBuilder();
        sb.append(stops[0].getName()).append(" -> ").append(stops[stops.length - 1].getName()).append('\n');
        sb.append('\n');
        for (int i = 0; i < legs.length; i++) {
            sb.append("Step ").append(i + 1).append(": ").append(stops[i].getName()).append(" -> ")
                    .append(stops[i + 1].getName()).append(" (").append(legs[i].getMinutes()).append(" min)\n");
            String d = legs[i].getDirections();
            if (!legs[i].getFromPlaceId().equalsIgnoreCase(stops[i].getPlaceId())) {
                d = d + " (these directions are written the other way, follow them in reverse)";
            }
            sb.append("   ").append(d).append('\n');
        }
        sb.append('\n').append("Total: about ").append(totalMinutes).append(" min walking");
        return sb.toString();
    }
}
