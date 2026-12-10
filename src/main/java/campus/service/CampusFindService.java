package campus.service;

import campus.exception.AlreadyClaimedException;
import campus.exception.InvalidInputException;
import campus.exception.InvalidStatusException;
import campus.model.CampusRecord;
import campus.model.LostItem;
import campus.model.Student;
import campus.util.FileManager;
import campus.util.Validator;
import java.time.LocalDate;

/**
 * CampusFind (lost and found) business logic.
 * Keeps every LostItem in a plain array with a counter, enforces the claim rules
 * and rewrites data/lostitems.txt after every change.
 * This class never prints or shows dialogs; problems are reported by throwing
 * the custom exceptions from campus.exception.
 */
public class CampusFindService {
    /** Data file name inside data/. */
    private static final String FILE = "lostitems.txt";
    /** Prefix of item IDs (L001, L002, ...). */
    private static final String ID_PREFIX = "L";

    private LostItem[] items = new LostItem[50];
    private int itemCount = 0;

    /**
     * Loads data/lostitems.txt. Bad lines and repeated IDs are skipped with a warning
     * on System.err so one broken line never stops the program.
     */
    public void load() {
        items = new LostItem[50];
        itemCount = 0;
        String[] lines = FileManager.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                LostItem item = LostItem.fromFileLine(lines[i]);
                if (findIndex(item.getId()) >= 0) {
                    throw new InvalidInputException("Duplicate item ID " + item.getId());
                }
                addItem(item);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + FILE + ": " + e.getMessage());
            }
        }
    }

    /** Rewrites data/lostitems.txt with every item. */
    public void save() {
        String[] lines = new String[itemCount];
        for (int i = 0; i < itemCount; i++) {
            lines[i] = items[i].toFileLine();
        }
        FileManager.writeLines(FILE, lines, itemCount);
    }

    /**
     * Posts a new LOST or FOUND item and saves the file.
     * @param s the student posting
     * @param kind LOST or FOUND (case does not matter)
     * @param itemName short item name (required)
     * @param description longer description (optional)
     * @param location where it was lost or found (required)
     * @param eventDate date lost or found, yyyy-MM-dd, not later than today
     * @return the new item with status OPEN
     * @throws InvalidInputException when a field is missing or invalid
     */
    public LostItem postItem(Student s, String kind, String itemName, String description,
                             String location, String eventDate) throws InvalidInputException {
        return postItem(s, kind, itemName, description, location, eventDate, "");
    }

    /** Posts an item together with its optional thumbnail in a single save. */
    public LostItem postItem(Student s, String kind, String itemName, String description,
                             String location, String eventDate, String photo) throws InvalidInputException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can post an item.");
        }
        String cleanKind = Validator.requireOneOf(kind, LostItem.KINDS, "Kind");
        String cleanName = Validator.requireText(itemName, "Item name");
        String cleanDescription = FileManager.clean(description);
        String cleanLocation = Validator.requireText(location, "Location");
        String cleanDate = Validator.requireDate(eventDate, "Date");
        if (LocalDate.parse(cleanDate).isAfter(LocalDate.parse(FileManager.today()))) {
            throw new InvalidInputException("Date cannot be later than today (" + FileManager.today() + ").");
        }
        LostItem item = new LostItem(nextId(), s.getId(), FileManager.today(), cleanKind, cleanName,
                cleanDescription, cleanLocation, cleanDate, LostItem.STATUS_OPEN, "", "");
        item.setPhoto(photo);
        addItem(item);
        save();
        return item;
    }

    /**
     * Searches item name, description and location, ignoring case.
     * @param keyword the text to look for; empty or null returns every item
     * @return the matching items (a new array of exactly the right length)
     */
    public LostItem[] search(String keyword) {
        String k = FileManager.clean(keyword).toLowerCase();
        if (k.isEmpty()) {
            return getAllItems();
        }
        LostItem[] found = new LostItem[itemCount];
        int count = 0;
        for (int i = 0; i < itemCount; i++) {
            LostItem it = items[i];
            if (it.getItemName().toLowerCase().contains(k)
                    || it.getDescription().toLowerCase().contains(k)
                    || it.getLocation().toLowerCase().contains(k)) {
                found[count] = it;
                count++;
            }
        }
        return copyOf(found, count);
    }

    /** @return every item, in the order they were posted (a new array) */
    public LostItem[] getAllItems() {
        return copyOf(items, itemCount);
    }

    /**
     * Submits a claim for a FOUND item; the item becomes CLAIM_PENDING until an admin decides.
     * @param s the student claiming
     * @param itemId ID of the FOUND item, e.g. L001
     * @param proof description of the item's features that proves ownership (required)
     * @throws InvalidInputException when the ID does not exist, the item is a LOST post,
     *         the student posted it, or the proof is empty
     * @throws AlreadyClaimedException when the item is already CLAIM_PENDING or CLAIMED
     */
    public void submitClaim(Student s, String itemId, String proof)
            throws InvalidInputException, AlreadyClaimedException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can claim an item.");
        }
        LostItem item = requireItem(itemId);
        if (!item.isFound()) {
            throw new InvalidInputException("Item " + item.getId() + " is a LOST post. Only FOUND items can be claimed.");
        }
        if (item.getOwnerId().equals(s.getId())) {
            throw new InvalidInputException("You cannot claim an item you posted yourself.");
        }
        if (item.getStatus().equals(LostItem.STATUS_CLAIM_PENDING)) {
            throw new AlreadyClaimedException("Item " + item.getId() + " already has a claim waiting for approval.");
        }
        if (item.getStatus().equals(LostItem.STATUS_CLAIMED)) {
            throw new AlreadyClaimedException("Item " + item.getId() + " has already been claimed.");
        }
        String cleanProof = Validator.requireText(proof, "Proof");
        item.setClaim(s.getId(), cleanProof);
        save();
    }

    /** @return every FOUND item whose claim is waiting for approval (a new array) */
    public LostItem[] getPendingClaims() {
        LostItem[] found = new LostItem[itemCount];
        int count = 0;
        for (int i = 0; i < itemCount; i++) {
            if (items[i].getStatus().equals(LostItem.STATUS_CLAIM_PENDING)) {
                found[count] = items[i];
                count++;
            }
        }
        return copyOf(found, count);
    }

    /**
     * Approves the pending claim of an item; the item becomes CLAIMED. (Admin)
     * @param itemId the item ID
     * @throws InvalidInputException when the ID does not exist
     * @throws InvalidStatusException when the item is not CLAIM_PENDING
     */
    public void approveClaim(String itemId) throws InvalidInputException, InvalidStatusException {
        LostItem item = requirePending(itemId);
        item.setStatus(LostItem.STATUS_CLAIMED);
        save();
    }

    /**
     * Rejects the pending claim of an item: claimant and proof are cleared
     * and the item goes back to OPEN. (Admin)
     * @param itemId the item ID
     * @throws InvalidInputException when the ID does not exist
     * @throws InvalidStatusException when the item is not CLAIM_PENDING
     */
    public void rejectClaim(String itemId) throws InvalidInputException, InvalidStatusException {
        LostItem item = requirePending(itemId);
        item.clearClaim();
        save();
    }

    /**
     * Marks the student's own LOST post as RESOLVED (the item was found).
     * @param s the student
     * @param itemId the item ID
     * @throws InvalidInputException when the ID does not exist, the post belongs to someone else,
     *         or it is a FOUND post
     * @throws InvalidStatusException when the post is already RESOLVED
     */
    public void markResolved(Student s, String itemId) throws InvalidInputException, InvalidStatusException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can update a post.");
        }
        LostItem item = requireItem(itemId);
        if (!item.getOwnerId().equals(s.getId())) {
            throw new InvalidInputException("Item " + item.getId() + " was not posted by you.");
        }
        if (item.isFound()) {
            throw new InvalidInputException("Item " + item.getId() + " is a FOUND post. Only LOST posts can be marked as resolved.");
        }
        if (!item.getStatus().equals(LostItem.STATUS_OPEN)) {
            throw new InvalidStatusException("Item " + item.getId() + " is already " + item.getStatus() + ".");
        }
        item.setStatus(LostItem.STATUS_RESOLVED);
        save();
    }

    /**
     * Deletes an item and saves the file. (Admin)
     * @param itemId the item ID
     * @throws InvalidInputException when the ID is empty or does not exist
     */
    public void deleteItem(String itemId) throws InvalidInputException {
        LostItem item = requireItem(itemId);
        removeAt(findIndex(item.getId()));
        save();
    }

    /**
     * @param studentId matric number
     * @return every item posted by this student, as CampusRecord (for My Records)
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        int count = 0;
        for (int i = 0; i < itemCount; i++) {
            if (items[i].getOwnerId().equals(studentId)) {
                count++;
            }
        }
        CampusRecord[] result = new CampusRecord[count];
        int k = 0;
        for (int i = 0; i < itemCount; i++) {
            if (items[i].getOwnerId().equals(studentId)) {
                result[k] = items[i];
                k++;
            }
        }
        return result;
    }

    /**
     * Builds the CampusFind report: LOST/FOUND counts, count per status
     * and the claim success rate (CLAIMED / FOUND).
     * @return the report text
     */
    public String buildReport() {
        int lost = 0;
        int found = 0;
        int claimed = 0;
        int[] statusCounts = new int[LostItem.STATUSES.length];
        for (int i = 0; i < itemCount; i++) {
            if (items[i].isFound()) {
                found++;
                if (items[i].getStatus().equals(LostItem.STATUS_CLAIMED)) {
                    claimed++;
                }
            } else {
                lost++;
            }
            for (int j = 0; j < LostItem.STATUSES.length; j++) {
                if (items[i].getStatus().equals(LostItem.STATUSES[j])) {
                    statusCounts[j]++;
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("CampusFind (Lost and Found) Report\n\n");
        sb.append("Total items: ").append(itemCount).append("\n");
        sb.append("  LOST posts : ").append(lost).append("\n");
        sb.append("  FOUND posts: ").append(found).append("\n\n");
        sb.append("Items by status:\n");
        for (int j = 0; j < LostItem.STATUSES.length; j++) {
            sb.append(String.format("  %-14s %d%n", LostItem.STATUSES[j], statusCounts[j]));
        }
        sb.append("\nClaim success rate (CLAIMED / FOUND): ");
        if (found == 0) {
            sb.append("N/A (no FOUND items)\n");
        } else {
            sb.append(String.format("%d / %d = %.1f%%%n", claimed, found, claimed * 100.0 / found));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ private helpers

    /** Finds the index of an item by ID (case-insensitive); -1 when not found. */
    private int findIndex(String itemId) {
        for (int i = 0; i < itemCount; i++) {
            if (items[i].getId().equalsIgnoreCase(itemId)) {
                return i;
            }
        }
        return -1;
    }

    /** Returns the item with this ID or throws InvalidInputException. */
    private LostItem requireItem(String itemId) throws InvalidInputException {
        String id = Validator.requireText(itemId, "Item ID");
        int index = findIndex(id);
        if (index < 0) {
            throw new InvalidInputException("Item " + id + " does not exist.");
        }
        return items[index];
    }

    /** Returns the item if its status is CLAIM_PENDING, otherwise throws. */
    private LostItem requirePending(String itemId) throws InvalidInputException, InvalidStatusException {
        LostItem item = requireItem(itemId);
        if (!item.getStatus().equals(LostItem.STATUS_CLAIM_PENDING)) {
            throw new InvalidStatusException("Item " + item.getId() + " has no claim waiting for approval (status: "
                    + item.getStatus() + ").");
        }
        return item;
    }

    /** Builds the next ID: highest existing number + 1, e.g. L007. */
    private String nextId() {
        int max = 0;
        for (int i = 0; i < itemCount; i++) {
            int n = FileManager.numberPart(items[i].getId());
            if (n > max) {
                max = n;
            }
        }
        return FileManager.formatId(ID_PREFIX, max + 1, 3);
    }

    /** Adds an item, doubling the array when it is full. */
    private void addItem(LostItem item) {
        if (itemCount == items.length) {
            LostItem[] bigger = new LostItem[items.length * 2];
            for (int i = 0; i < itemCount; i++) {
                bigger[i] = items[i];
            }
            items = bigger;
        }
        items[itemCount] = item;
        itemCount++;
    }

    /** Removes the element at index by shifting the rest to the left. */
    private void removeAt(int index) {
        for (int i = index; i < itemCount - 1; i++) {
            items[i] = items[i + 1];
        }
        items[itemCount - 1] = null;
        itemCount--;
    }

    /** Copies the first count elements into a new array of exactly that length. */
    private static LostItem[] copyOf(LostItem[] source, int count) {
        LostItem[] result = new LostItem[count];
        for (int i = 0; i < count; i++) {
            result[i] = source[i];
        }
        return result;
    }
}
