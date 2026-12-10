package campus.web;

import campus.exception.AIServiceException;
import campus.exception.CampusException;
import campus.model.Errand;
import campus.model.ErrandGuide;
import campus.model.Place;
import campus.model.Route;
import campus.model.RoutePlan;
import campus.model.User;
import campus.service.CampusDeskService;
import campus.util.Validator;
import campus.service.ShuttleGuide;

/**
 * Web actions of CampusDesk (campus places, map navigation, errand checklists and the AI assistant).
 * All rules stay in CampusDeskService. The "ask" action is the only one that calls the AI,
 * through CampusDeskService.askAI and AIHelper.
 */
public class DeskApi extends ApiModule {

    private final CampusDeskService desk;

    /** @param desk the CampusDesk service */
    public DeskApi(CampusDeskService desk) {
        this.desk = desk;
    }

    /** Overrides ApiModule.getName(). @return "desk" */
    @Override
    public String getName() {
        return "desk";
    }

    /** Overrides ApiModule.handle() with the CampusDesk actions. */
    @Override
    public String handle(String action, Request req, User user) throws CampusException, ApiException {
        switch (action) {
            case "places":
                return places(desk.searchPlaces(req.get("q")));
            case "routes":
                return routes(desk.getRoutes());
            case "shuttle":
                return Json.obj("text", Json.str(ShuttleGuide.directions(req.get("from"), req.get("to"))),
                        "source", Json.str(ShuttleGuide.SOURCE));
            case "plan":
                return plan(desk.planRoute(req.get("from"), req.get("to")));
            case "guides":
                return guides();
            case "errands":
                return errands(user);
            case "start":
                requirePost(req);
                Errand e = desk.startErrand(requireStudent(user), req.get("guideId"));
                return ok("Checklist " + e.getId() + " is ready.");
            case "toggle":
                requirePost(req);
                desk.toggleStep(requireStudent(user), req.get("errandId"),
                        Validator.requireInt(req.get("step"), 1, 99, "Step"));
                return ok("Saved.");
            case "ask":
                requirePost(req);
                return ask(req.get("question"));
            case "addPlace":
                requirePost(req);
                requireAdmin(user);
                Place p = desk.addPlace(req.get("name"), req.get("description"), req.get("openingHours"),
                        req.get("note"));
                return ok("Place " + p.getPlaceId() + " added. Use 'Place on map' to put it on the map.");
            case "deletePlace":
                requirePost(req);
                requireAdmin(user);
                desk.deletePlace(req.get("placeId"));
                return ok("Place deleted.");
            case "setLocation":
                requirePost(req);
                requireAdmin(user);
                desk.setPlaceLocation(req.get("placeId"),
                        Validator.requireInt(req.get("x"), 0, CampusDeskService.MAP_WIDTH - 1, "X"),
                        Validator.requireInt(req.get("y"), 0, CampusDeskService.MAP_HEIGHT - 1, "Y"));
                return ok("Location saved.");
            case "addRoute":
                requirePost(req);
                requireAdmin(user);
                desk.addRoute(req.get("from"), req.get("to"), req.get("directions"),
                        Validator.requireInt(req.get("minutes"), 1, 300, "Minutes"));
                return ok("Route added.");
            case "deleteRoute":
                requirePost(req);
                requireAdmin(user);
                desk.deleteRoute(req.get("from"), req.get("to"));
                return ok("Route deleted.");
            case "addGuide":
                requirePost(req);
                requireAdmin(user);
                ErrandGuide g = desk.addGuide(req.get("title"), req.get("placeId"), req.get("steps"));
                return ok("Guide " + g.getGuideId() + " added.");
            case "deleteGuide":
                requirePost(req);
                requireAdmin(user);
                desk.deleteGuide(req.get("guideId"));
                return ok("Guide deleted.");
            default:
                throw unknown(action);
        }
    }

    /**
     * Asks the AI. When the AI cannot be used (no key, no internet, bad reply), AIServiceException
     * is caught here and the page gets the fallback message; the rest of the program keeps working.
     */
    private String ask(String question) throws CampusException {
        try {
            String answer = desk.askAI(question);
            return Json.obj("ok", "true", "answer", Json.str(answer));
        } catch (AIServiceException e) {
            return Json.obj("ok", "false", "fallback", "true",
                    "message", Json.str("AI assistant is unavailable right now (" + e.getMessage()
                            + "). Other features still work."));
        }
    }

    /** One place as JSON (x and y are -1 when it is not on the map yet). */
    private static String place(Place p) {
        return Json.obj(
                "id", Json.str(p.getPlaceId()),
                "name", Json.str(p.getName()),
                "description", Json.str(p.getDescription()),
                "hours", Json.str(p.getOpeningHours()),
                "note", Json.str(p.getNote()),
                "x", Json.num(p.getX()),
                "y", Json.num(p.getY()),
                "onMap", Json.bool(p.isOnMap()));
    }

    /** Places plus the map size, so the page can lay out the map image. */
    private String places(Place[] list) {
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            parts[i] = place(list[i]);
        }
        return Json.obj(
                "places", Json.arr(parts),
                "mapWidth", Json.num(CampusDeskService.MAP_WIDTH),
                "mapHeight", Json.num(CampusDeskService.MAP_HEIGHT));
    }

    /** Every route with its road points. */
    private String routes(Route[] list) {
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            Route r = list[i];
            parts[i] = Json.obj(
                    "from", Json.str(r.getFromPlaceId()),
                    "to", Json.str(r.getToPlaceId()),
                    "minutes", Json.num(r.getMinutes()),
                    "directions", Json.str(r.getDirections()),
                    "xs", Json.intArr(r.getPathXs(r.getFromPlaceId())),
                    "ys", Json.intArr(r.getPathYs(r.getFromPlaceId())));
        }
        return Json.obj("routes", Json.arr(parts));
    }

    /** A planned route: the stops, each leg's road points in walking order, and the step text. */
    private String plan(RoutePlan plan) {
        Place[] stops = plan.getStops();
        Route[] legs = plan.getLegs();
        String[] stopParts = new String[stops.length];
        for (int i = 0; i < stops.length; i++) {
            stopParts[i] = place(stops[i]);
        }
        String[] legParts = new String[legs.length];
        for (int i = 0; i < legs.length; i++) {
            String from = plan.getLegFrom(i);
            boolean reversed = !legs[i].getFromPlaceId().equalsIgnoreCase(from);
            int[] xs = legs[i].getPathXs(from);
            int[] ys = legs[i].getPathYs(from);
            // a leg without road points is drawn as a straight line between two placed stops
            if (xs.length < 2 && stops[i].isOnMap() && stops[i + 1].isOnMap()) {
                xs = new int[]{stops[i].getX(), stops[i + 1].getX()};
                ys = new int[]{stops[i].getY(), stops[i + 1].getY()};
            }
            legParts[i] = Json.obj(
                    "from", Json.str(stops[i].getName()),
                    "to", Json.str(stops[i + 1].getName()),
                    "minutes", Json.num(legs[i].getMinutes()),
                    "directions", Json.str(legs[i].getDirections()),
                    "reversed", Json.bool(reversed),
                    "xs", Json.intArr(xs),
                    "ys", Json.intArr(ys));
        }
        return Json.obj(
                "stops", Json.arr(stopParts),
                "legs", Json.arr(legParts),
                "totalMinutes", Json.num(plan.getTotalMinutes()),
                "text", Json.str(plan.toStepText()));
    }

    /** Every errand guide with its steps and the name of its place. */
    private String guides() {
        ErrandGuide[] list = desk.getGuides();
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            ErrandGuide g = list[i];
            Place p = desk.findPlace(g.getPlaceId());
            parts[i] = Json.obj(
                    "id", Json.str(g.getGuideId()),
                    "title", Json.str(g.getTitle()),
                    "placeId", Json.str(g.getPlaceId()),
                    "placeName", Json.str(p == null ? g.getPlaceId() : p.getName()),
                    "steps", Json.strArr(g.getSteps()));
        }
        return Json.obj("guides", Json.arr(parts));
    }

    /** The user's checklists with the text and done flag of every step. */
    private String errands(User user) {
        Errand[] list = desk.getErrandsOf(user.getId());
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            Errand e = list[i];
            ErrandGuide g = desk.findGuide(e.getGuideId());
            String[] steps = new String[e.getStepCount()];
            String[] done = new String[e.getStepCount()];
            for (int k = 0; k < steps.length; k++) {
                boolean known = g != null && k < g.getStepCount();
                steps[k] = Json.str(known ? g.getStep(k + 1) : "Step " + (k + 1));
                done[k] = Json.bool(e.isStepDone(k + 1));
            }
            parts[i] = Json.obj(
                    "id", Json.str(e.getId()),
                    "guideId", Json.str(e.getGuideId()),
                    "title", Json.str(e.getGuideTitle()),
                    "created", Json.str(e.getCreatedDate()),
                    "doneCount", Json.num(e.getDoneCount()),
                    "stepCount", Json.num(e.getStepCount()),
                    "complete", Json.bool(e.isComplete()),
                    "steps", Json.arr(steps),
                    "done", Json.arr(done));
        }
        return Json.obj("errands", Json.arr(parts));
    }
}
