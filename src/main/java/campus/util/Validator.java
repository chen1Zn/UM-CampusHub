package campus.util;

import campus.exception.InvalidInputException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Checks user input and turns bad input into InvalidInputException,
 * so the program never crashes on a typo.
 */
public class Validator {

    /** UM residential colleges (Kolej Kediaman) KK1 to KK13. */
    public static final String[] HOSTELS = {"KK1", "KK2", "KK3", "KK4", "KK5", "KK6", "KK7", "KK8", "KK9",
        "KK10", "KK11", "KK12", "KK13"};
    /** Value used for students who do not live in a residential college. */
    public static final String OFF_CAMPUS = "OFF-CAMPUS";
    /** Number of digits in a UM matric number. */
    public static final int MATRIC_DIGITS = 8;

    /**
     * Requires a matric number of exactly 8 digits.
     * @param value raw input
     * @return the matric number
     * @throws InvalidInputException when it is empty, has other characters or the wrong length
     */
    public static String requireMatric(String value) throws InvalidInputException {
        String v = requireText(value, "Matric number");
        for (int i = 0; i < v.length(); i++) {
            if (v.charAt(i) < '0' || v.charAt(i) > '9') {
                throw new InvalidInputException("Matric number must contain digits only (e.g. 25001234).");
            }
        }
        if (v.length() != MATRIC_DIGITS) {
            throw new InvalidInputException("Matric number must have exactly " + MATRIC_DIGITS + " digits (you typed "
                    + v.length() + ").");
        }
        return v;
    }

    /**
     * Requires a UM residential college, KK1 to KK13. Spaces, letter case and a leading zero are
     * forgiven, so "kk 8", "Kk08" and "KK8" all give "KK8".
     * @param value raw input
     * @param allowOffCampus true to also accept OFF-CAMPUS ("off", "off campus")
     * @return the college code, e.g. "KK8", or "OFF-CAMPUS"
     * @throws InvalidInputException when the value is not a known college
     */
    public static String requireHostel(String value, boolean allowOffCampus) throws InvalidInputException {
        String v = requireText(value, "Residential college").toUpperCase().replace(" ", "").replace("-", "");
        if (allowOffCampus && (v.equals("OFF") || v.equals("OFFCAMPUS"))) {
            return OFF_CAMPUS;
        }
        if (v.startsWith("KK") && v.length() > 2) {
            try {
                int n = Integer.parseInt(v.substring(2));
                if (n >= 1 && n <= HOSTELS.length) {
                    return HOSTELS[n - 1];
                }
            } catch (NumberFormatException e) {
                // falls through to the error below
            }
        }
        throw new InvalidInputException("Residential college must be KK1 to KK13"
                + (allowOffCampus ? ", or OFF-CAMPUS if you live outside campus." : "."));
    }

    /**
     * Requires non-empty text.
     * @param value raw input
     * @param fieldName name shown in the error message
     * @return the cleaned text
     * @throws InvalidInputException when the text is empty
     */
    public static String requireText(String value, String fieldName) throws InvalidInputException {
        String v = FileManager.clean(value);
        if (v.isEmpty()) {
            throw new InvalidInputException("Field " + fieldName + " cannot be empty.");
        }
        return v;
    }

    /**
     * Requires a whole number inside [min, max].
     * @param value raw input
     * @param min smallest allowed value
     * @param max largest allowed value
     * @param fieldName name shown in the error message
     * @return the number
     * @throws InvalidInputException when the input is not a number or out of range
     */
    public static int requireInt(String value, int min, int max, String fieldName) throws InvalidInputException {
        int n;
        try {
            n = Integer.parseInt(FileManager.clean(value));
        } catch (NumberFormatException e) {
            throw new InvalidInputException(fieldName + " must be a whole number.");
        }
        if (n < min || n > max) {
            throw new InvalidInputException(fieldName + " must be between " + min + " and " + max + ".");
        }
        return n;
    }

    /**
     * Requires a real calendar date written as yyyy-MM-dd.
     * @param value raw input
     * @param fieldName name shown in the error message
     * @return the date text in yyyy-MM-dd form
     * @throws InvalidInputException when the date is missing or invalid
     */
    public static String requireDate(String value, String fieldName) throws InvalidInputException {
        String v = requireText(value, fieldName);
        try {
            return LocalDate.parse(v).toString();
        } catch (DateTimeParseException e) {
            throw new InvalidInputException(fieldName + " must be a valid date in the form yyyy-MM-dd.");
        }
    }

    /**
     * Requires one of a fixed set of words (case does not matter).
     * @param value raw input
     * @param options allowed words
     * @param fieldName name shown in the error message
     * @return the matching option, spelled as in options
     * @throws InvalidInputException when the value is not one of the options
     */
    public static String requireOneOf(String value, String[] options, String fieldName) throws InvalidInputException {
        String v = FileManager.clean(value);
        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(v)) {
                return options[i];
            }
        }
        String list = "";
        for (int i = 0; i < options.length; i++) {
            list += (i == 0 ? "" : ", ") + options[i];
        }
        throw new InvalidInputException(fieldName + " must be one of: " + list + ".");
    }
}
