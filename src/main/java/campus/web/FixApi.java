package campus.web;

import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.RepairTicket;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusFixService;
import campus.util.Validator;

/**
 * Web actions of CampusFix (hostel repair tickets). All rules stay in CampusFixService.
 * Students see and rate their own tickets; admins see all tickets and move them forward.
 */
public class FixApi extends ApiModule {

    private final CampusFixService fix;

    /** @param fix the CampusFix service */
    public FixApi(CampusFixService fix) {
        this.fix = fix;
    }

    /** Overrides ApiModule.getName(). @return "fix" */
    @Override
    public String getName() {
        return "fix";
    }

    /** Overrides ApiModule.handle() with the CampusFix actions. */
    @Override
    public String handle(String action, Request req, User user) throws CampusException, ApiException {
        switch (action) {
            case "tickets":
                RepairTicket[] list;
                if (user instanceof Admin) {
                    String status = req.get("status");
                    list = status.isEmpty() ? fix.getAllTickets() : fix.getTicketsByStatus(status);
                } else {
                    list = fix.getTicketsOf(user.getId());
                }
                return tickets(list, user);
            case "submit":
                requirePost(req);
                Student s = requireStudent(user);
                String hostel = req.get("hostel").isEmpty() ? s.getHostel() : req.get("hostel");
                RepairTicket t = fix.submit(s, hostel, req.get("roomNo"), req.get("category"), req.get("description"), req.get("photo"));
                return ok("Ticket " + t.getId() + " submitted. You can follow its status here.");
            case "rate":
                requirePost(req);
                fix.rate(requireStudent(user), req.get("ticketId"),
                        Validator.requireInt(req.get("rating"), 1, 5, "Rating"));
                return ok("Thanks for rating the repair!");
            case "update":
                requirePost(req);
                requireAdmin(user);
                fix.updateStatus(req.get("ticketId"), req.get("status"), req.get("note"));
                return ok("Ticket moved to " + req.get("status").toUpperCase() + ".");
            default:
                throw unknown(action);
        }
    }

    /** Tickets as JSON, plus the category and status lists the page needs for its forms. */
    private String tickets(RepairTicket[] list, User user) {
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            RepairTicket t = list[i];
            parts[i] = Json.obj(
                    "id", Json.str(t.getId()),
                    "ownerId", Json.str(t.getOwnerId()),
                    "created", Json.str(t.getCreatedDate()),
                    "hostel", Json.str(t.getHostel()),
                    "roomNo", Json.str(t.getRoomNo()),
                    "category", Json.str(t.getCategory()),
                    "description", Json.str(t.getDescription()),
                    "photo", Json.str(t.getPhoto()),
                    "status", Json.str(t.getStatus()),
                    "rating", Json.num(t.getRating()),
                    "rated", Json.bool(t.isRated()),
                    "note", Json.str(t.getAdminNote()));
        }
        String hostel = (user instanceof Student) ? ((Student) user).getHostel() : "";
        return Json.obj(
                "tickets", Json.arr(parts),
                "categories", Json.strArr(CampusFixService.CATEGORIES),
                "statuses", Json.strArr(CampusFixService.STATUSES),
                "myHostel", Json.str(hostel),
                "hostels", Json.strArr(Validator.HOSTELS));
    }
}
