package campus.web;

import campus.exception.CampusException;
import campus.exception.InvalidInputException;
import campus.model.Booking;
import campus.model.StudyRoom;
import campus.model.User;
import campus.service.StudySpaceService;
import campus.util.FileManager;
import campus.util.Validator;

/**
 * Web actions of StudySpace (study room booking and waitlist). All rules stay in StudySpaceService.
 * Everyone: rooms. Students: mine, book, waitlist, cancel. Admins: addRoom, updateRoom, deleteRoom.
 */
public class StudyApi extends ApiModule {

    private final StudySpaceService study;

    /** @param study the StudySpace service */
    public StudyApi(StudySpaceService study) {
        this.study = study;
    }

    /** Overrides ApiModule.getName(). @return "study" */
    @Override
    public String getName() {
        return "study";
    }

    /** Overrides ApiModule.handle() with the StudySpace actions. */
    @Override
    public String handle(String action, Request req, User user) throws CampusException, ApiException {
        switch (action) {
            case "rooms":
                return rooms(req.get("date").isEmpty() ? FileManager.today()
                        : Validator.requireDate(req.get("date"), "Date"));
            case "mine":
                return mine(user);
            case "book":
                requirePost(req);
                Booking b = study.book(requireStudent(user), req.get("roomId"), req.get("date"), slot(req));
                return ok("Booked " + b.getId() + ": " + b.getSummary());
            case "waitlist":
                requirePost(req);
                Booking w = study.joinWaitlist(requireStudent(user), req.get("roomId"), req.get("date"), slot(req));
                return ok("You are number " + study.getWaitlistPosition(w.getId()) + " on the waitlist ("
                        + w.getId() + "). You get the seat automatically if someone cancels.");
            case "cancel":
                requirePost(req);
                Booking promoted = study.cancel(requireStudent(user), req.get("bookingId"));
                return ok(promoted == null ? "Booking cancelled."
                        : "Booking cancelled. The seat went to the next student on the waitlist.");
            case "addRoom":
                requirePost(req);
                requireAdmin(user);
                StudyRoom r = study.addRoom(req.get("name"), req.get("location"),
                        Validator.requireInt(req.get("capacity"), 1, 100, "Capacity"));
                return ok("Room " + r.getRoomId() + " added.");
            case "updateRoom":
                requirePost(req);
                requireAdmin(user);
                study.updateRoom(req.get("roomId"), req.get("name"), req.get("location"),
                        Validator.requireInt(req.get("capacity"), 1, 100, "Capacity"), req.get("status"));
                return ok("Room updated.");
            case "deleteRoom":
                requirePost(req);
                requireAdmin(user);
                study.deleteRoom(req.get("roomId"));
                return ok("Room deleted.");
            default:
                throw unknown(action);
        }
    }

    /** Reads the slot field (1-7). */
    private int slot(Request req) throws InvalidInputException {
        return Validator.requireInt(req.get("slot"), 1, StudySpaceService.SLOT_TIMES.length, "Slot");
    }

    /** Every room with its booked seats for each slot of the date and the day's usage rate. */
    private String rooms(String date) {
        StudyRoom[] rooms = study.getRooms();
        String[] parts = new String[rooms.length];
        for (int i = 0; i < rooms.length; i++) {
            StudyRoom r = rooms[i];
            int[] booked = new int[StudySpaceService.SLOT_TIMES.length];
            for (int s = 0; s < booked.length; s++) {
                booked[s] = study.countBooked(r.getRoomId(), date, s + 1);
            }
            parts[i] = Json.obj(
                    "id", Json.str(r.getRoomId()),
                    "name", Json.str(r.getName()),
                    "location", Json.str(r.getLocation()),
                    "capacity", Json.num(r.getCapacity()),
                    "status", Json.str(r.getStatus()),
                    "booked", Json.intArr(booked),
                    "usage", Json.num(study.getUsageRate(r.getRoomId(), date)));
        }
        return Json.obj(
                "date", Json.str(date),
                "today", Json.str(FileManager.today()),
                "maxDaysAhead", Json.num(StudySpaceService.MAX_DAYS_AHEAD),
                "maxPerDay", Json.num(StudySpaceService.MAX_ACTIVE_PER_DAY),
                "slots", Json.strArr(StudySpaceService.SLOT_TIMES),
                "rooms", Json.arr(parts));
    }

    /** The student's own bookings, with the waitlist position of waitlisted ones. */
    private String mine(User user) {
        Booking[] list = study.getBookingsOf(user.getId());
        String[] parts = new String[list.length];
        for (int i = 0; i < list.length; i++) {
            Booking b = list[i];
            int pos = b.getStatus().equals(Booking.WAITLISTED) ? study.getWaitlistPosition(b.getId()) : 0;
            parts[i] = Json.obj(
                    "id", Json.str(b.getId()),
                    "roomId", Json.str(b.getRoomId()),
                    "date", Json.str(b.getDate()),
                    "slot", Json.num(b.getSlot()),
                    "time", Json.str(b.getSlotTime()),
                    "status", Json.str(b.getStatus()),
                    "position", Json.num(pos),
                    "created", Json.str(b.getCreatedDate()));
        }
        return Json.obj("bookings", Json.arr(parts));
    }
}
