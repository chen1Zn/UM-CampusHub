package campus.web;

import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.Student;
import campus.model.User;

/**
 * Parent of the four module APIs (CampusFind, StudySpace, CampusFix, CampusDesk).
 * The web server sends /api/&lt;module&gt;/&lt;action&gt; to the module whose getName() matches,
 * and each subclass overrides handle() with its own actions (polymorphism).
 * Every handle() returns the reply as JSON text built with the Json helper.
 */
public abstract class ApiModule {

    /** @return the module part of the address, e.g. "find" for /api/find/... */
    public abstract String getName();

    /**
     * Runs one action for a logged-in user.
     * @param action the last part of the address, e.g. "items"
     * @param req the request with its form fields
     * @param user the logged-in user
     * @return the reply as JSON text
     * @throws CampusException when a business rule is broken (sent to the page as a 400 error)
     * @throws ApiException when the action does not exist or the user's role may not use it
     */
    public abstract String handle(String action, Request req, User user) throws CampusException, ApiException;

    /**
     * @param user the logged-in user
     * @return the user as a Student
     * @throws ApiException 403 when the user is not a student
     */
    protected Student requireStudent(User user) throws ApiException {
        if (!(user instanceof Student)) {
            throw new ApiException(403, "Only students can do this.");
        }
        return (Student) user;
    }

    /**
     * @param user the logged-in user
     * @throws ApiException 403 when the user is not an admin
     */
    protected void requireAdmin(User user) throws ApiException {
        if (!(user instanceof Admin)) {
            throw new ApiException(403, "Only admins can do this.");
        }
    }

    /**
     * @param req the request
     * @throws ApiException 405 when the request is not a POST (every change must be a POST)
     */
    protected void requirePost(Request req) throws ApiException {
        if (!req.getMethod().equals("POST")) {
            throw new ApiException(405, "This action must be sent as POST.");
        }
    }

    /**
     * @param action the unknown action
     * @return the 404 error for an action this module does not have
     */
    protected ApiException unknown(String action) {
        return new ApiException(404, "Unknown action: " + getName() + "/" + action);
    }

    /** @return the JSON reply {"ok":true,"message":...} used after a change */
    protected static String ok(String message) {
        return Json.obj("ok", "true", "message", Json.str(message));
    }
}
