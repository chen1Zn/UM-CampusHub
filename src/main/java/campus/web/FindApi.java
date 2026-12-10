package campus.web;

import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.LostItem;
import campus.model.User;
import campus.service.CampusFindService;

/**
 * Web actions of CampusFind (lost and found). All rules stay in CampusFindService.
 * Students: items, post, claim, resolve. Admins: items, pending, approve, reject, delete.
 */
public class FindApi extends ApiModule {

    private final CampusFindService find;

    /** @param find the CampusFind service */
    public FindApi(CampusFindService find) {
        this.find = find;
    }

    /** Overrides ApiModule.getName(). @return "find" */
    @Override
    public String getName() {
        return "find";
    }

    /** Overrides ApiModule.handle() with the CampusFind actions. */
    @Override
    public String handle(String action, Request req, User user) throws CampusException, ApiException {
        switch (action) {
            case "items":
                return items(find.search(req.get("q")), user);
            case "post":
                requirePost(req);
                LostItem item = find.postItem(requireStudent(user), req.get("kind"), req.get("itemName"),
                        req.get("description"), req.get("location"), req.get("eventDate"), req.get("photo"));
                return ok("Posted as " + item.getId() + ".");
            case "claim":
                requirePost(req);
                find.submitClaim(requireStudent(user), req.get("itemId"), req.get("proof"));
                return ok("Claim sent. An admin will check your proof.");
            case "resolve":
                requirePost(req);
                find.markResolved(requireStudent(user), req.get("itemId"));
                return ok("Marked as resolved. Glad you found it!");
            case "pending":
                requireAdmin(user);
                return items(find.getPendingClaims(), user);
            case "approve":
                requirePost(req);
                requireAdmin(user);
                find.approveClaim(req.get("itemId"));
                return ok("Claim approved.");
            case "reject":
                requirePost(req);
                requireAdmin(user);
                find.rejectClaim(req.get("itemId"));
                return ok("Claim rejected; the item is open again.");
            case "delete":
                requirePost(req);
                requireAdmin(user);
                find.deleteItem(req.get("itemId"));
                return ok("Item deleted.");
            default:
                throw unknown(action);
        }
    }

    /**
     * Turns items into a JSON array. Claim proof and claimant are only sent to admins,
     * so students cannot read other people's proof.
     */
    private String items(LostItem[] list, User user) {
        boolean admin = user instanceof Admin;
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            LostItem it = list[i];
            parts[i] = Json.obj(
                    "id", Json.str(it.getId()),
                    "ownerId", Json.str(it.getOwnerId()),
                    "mine", Json.bool(it.getOwnerId().equals(user.getId())),
                    "created", Json.str(it.getCreatedDate()),
                    "kind", Json.str(it.getKind()),
                    "name", Json.str(it.getItemName()),
                    "description", Json.str(it.getDescription()),
                    "photo", Json.str(it.getPhoto()),
                    "location", Json.str(it.getLocation()),
                    "eventDate", Json.str(it.getEventDate()),
                    "status", Json.str(it.getStatus()),
                    "claimedByMe", Json.bool(user.getId().equals(it.getClaimantId())),
                    "claimantId", admin ? Json.str(it.getClaimantId()) : "null",
                    "proof", admin ? Json.str(it.getClaimProof()) : "null");
        }
        return Json.obj("items", Json.arr(parts));
    }
}
