package campus.model;

import campus.exception.InvalidInputException;

/**
 * A step-by-step guide for a common campus errand (e.g. replacing a matric card).
 * Stored in guides.txt as: guideId|title|placeId|step1;step2;step3...
 * Students turn a guide into their own checklist by starting an Errand.
 */
public class ErrandGuide {
    private String guideId;
    private String title;
    private String placeId;
    private String[] steps;

    /**
     * Creates a guide.
     * @param guideId two-digit ID such as G01
     * @param title what the errand is
     * @param placeId where the errand is done
     * @param steps the steps in order (at least one)
     */
    public ErrandGuide(String guideId, String title, String placeId, String[] steps) {
        this.guideId = guideId;
        this.title = title;
        this.placeId = placeId;
        this.steps = new String[steps.length];
        for (int i = 0; i < steps.length; i++) {
            this.steps[i] = steps[i];
        }
    }

    /** @return the guide ID, e.g. G01 */
    public String getGuideId() {
        return guideId;
    }

    /** @return the errand title */
    public String getTitle() {
        return title;
    }

    /** @return the ID of the place where the errand is done */
    public String getPlaceId() {
        return placeId;
    }

    /** @return a copy of the steps, in order */
    public String[] getSteps() {
        String[] copy = new String[steps.length];
        for (int i = 0; i < steps.length; i++) {
            copy[i] = steps[i];
        }
        return copy;
    }

    /** @return how many steps the guide has */
    public int getStepCount() {
        return steps.length;
    }

    /**
     * @param stepNo step number starting from 1
     * @return the text of that step
     */
    public String getStep(int stepNo) {
        return steps[stepNo - 1];
    }

    /**
     * Joins the steps with a separator.
     * @param separator text placed between steps, e.g. ";" for the file or "; " for people
     * @return the joined steps
     */
    public String joinSteps(String separator) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.length; i++) {
            if (i > 0) {
                sb.append(separator);
            }
            sb.append(steps[i]);
        }
        return sb.toString();
    }

    /** @return one line for the AI prompt: title: step1; step2; ... */
    public String toPromptLine() {
        return title + ": " + joinSteps("; ");
    }

    /** @return one line of guides.txt */
    public String toFileLine() {
        return guideId + "|" + title + "|" + placeId + "|" + joinSteps(";");
    }

    /**
     * Splits "step1;step2;..." into trimmed, non-empty steps.
     * @param joined steps joined by semicolons
     * @return the steps (length 0 when there are none)
     */
    public static String[] splitSteps(String joined) {
        String[] parts = (joined == null ? "" : joined).split(";", -1);
        String[] temp = new String[parts.length];
        int count = 0;
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i].trim();
            if (!p.isEmpty()) {
                temp[count] = p;
                count++;
            }
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = temp[i];
        }
        return result;
    }

    /**
     * Rebuilds a guide from one line of guides.txt.
     * @param line the text line
     * @return the guide
     * @throws InvalidInputException when the line does not have 4 fields or has no steps
     */
    public static ErrandGuide fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 4) {
            throw new InvalidInputException("Bad guide line (need 4 fields): " + line);
        }
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
            throw new InvalidInputException("Guide ID and title cannot be empty: " + line);
        }
        String[] steps = splitSteps(f[3]);
        if (steps.length == 0) {
            throw new InvalidInputException("Guide has no steps: " + line);
        }
        return new ErrandGuide(f[0].trim(), f[1].trim(), f[2].trim(), steps);
    }

    /** @return "guideId - title" for display in the guides list */
    @Override
    public String toString() {
        return guideId + " - " + title;
    }
}
