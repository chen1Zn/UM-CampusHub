package campus.model;

import campus.exception.InvalidInputException;

/**
 * A student's own checklist for one ErrandGuide.
 * Stored in errands.txt as: id|ownerId|createdDate|guideId|progress
 * progress is a string of 0/1, one character per step (1 = done), e.g. "100".
 */
public class Errand extends CampusRecord {
    private String guideId;
    private String progress;
    /** Guide title used by getSummary; not saved, filled in by CampusDeskService. */
    private String guideTitle;

    /**
     * Creates an errand with an empty progress string.
     * Kept for compatibility with the T0 skeleton; normal code uses the 5-argument constructor.
     * @param id errand ID such as E001
     * @param ownerId matric number of the student
     * @param createdDate creation date (yyyy-MM-dd)
     */
    public Errand(String id, String ownerId, String createdDate) {
        this(id, ownerId, createdDate, "-", "");
    }

    /**
     * Creates an errand.
     * @param id errand ID such as E001
     * @param ownerId matric number of the student
     * @param createdDate creation date (yyyy-MM-dd)
     * @param guideId the guide this checklist follows
     * @param progress one 0/1 character per step
     */
    public Errand(String id, String ownerId, String createdDate, String guideId, String progress) {
        super(id, ownerId, createdDate);
        this.guideId = guideId;
        this.progress = progress;
        this.guideTitle = guideId;
    }

    /** @return the ID of the guide this checklist follows */
    public String getGuideId() {
        return guideId;
    }

    /** @return the 0/1 progress string */
    public String getProgress() {
        return progress;
    }

    /** @return the guide title shown in the summary */
    public String getGuideTitle() {
        return guideTitle;
    }

    /**
     * Sets the guide title shown by getSummary (not saved to the file).
     * @param guideTitle the title of the guide
     */
    public void setGuideTitle(String guideTitle) {
        this.guideTitle = guideTitle;
    }

    /**
     * Makes the progress string exactly stepCount long, padding with 0 or cutting the end.
     * Used when the guide's number of steps does not match the saved progress.
     * @param stepCount number of steps in the guide
     */
    public void fitProgress(int stepCount) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < stepCount; i++) {
            sb.append(i < progress.length() ? progress.charAt(i) : '0');
        }
        progress = sb.toString();
    }

    /** @return how many steps the checklist has */
    public int getStepCount() {
        return progress.length();
    }

    /** @return how many steps are done */
    public int getDoneCount() {
        int done = 0;
        for (int i = 0; i < progress.length(); i++) {
            if (progress.charAt(i) == '1') {
                done++;
            }
        }
        return done;
    }

    /** @return true when every step is done */
    public boolean isComplete() {
        return progress.length() > 0 && getDoneCount() == progress.length();
    }

    /**
     * @param stepNo step number starting from 1
     * @return true when that step is done
     */
    public boolean isStepDone(int stepNo) {
        return progress.charAt(stepNo - 1) == '1';
    }

    /**
     * Switches one step between not done (0) and done (1).
     * The caller must check that stepNo is between 1 and getStepCount().
     * @param stepNo step number starting from 1
     */
    public void toggleStep(int stepNo) {
        char[] chars = progress.toCharArray();
        chars[stepNo - 1] = (chars[stepNo - 1] == '1') ? '0' : '1';
        progress = new String(chars);
    }

    /** Overrides CampusRecord.getType(). @return "ERRAND" */
    @Override
    public String getType() {
        return "ERRAND";
    }

    /** @return e.g. "Replace matric card: 1/3 steps done" */
    @Override
    public String getSummary() {
        return guideTitle + ": " + getDoneCount() + "/" + getStepCount() + " steps done";
    }

    /** Overrides CampusRecord.toFileLine(). @return one errands.txt line: id|ownerId|createdDate|guideId|progress */
    @Override
    public String toFileLine() {
        return id + "|" + ownerId + "|" + createdDate + "|" + guideId + "|" + progress;
    }

    /**
     * Rebuilds an errand from one line of errands.txt.
     * @param line the text line
     * @return the errand
     * @throws InvalidInputException when the line does not have 5 fields or progress is not made of 0/1
     */
    public static Errand fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 5) {
            throw new InvalidInputException("Bad errand line (need 5 fields): " + line);
        }
        String progress = f[4].trim();
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty() || f[3].trim().isEmpty() || progress.isEmpty()) {
            throw new InvalidInputException("Errand line has an empty field: " + line);
        }
        for (int i = 0; i < progress.length(); i++) {
            char c = progress.charAt(i);
            if (c != '0' && c != '1') {
                throw new InvalidInputException("Errand progress must contain only 0 and 1: " + line);
            }
        }
        return new Errand(f[0].trim(), f[1].trim(), f[2].trim(), f[3].trim(), progress);
    }
}
