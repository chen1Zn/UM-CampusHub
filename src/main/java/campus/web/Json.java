package campus.web;

/**
 * Builds JSON text with plain String methods (no JSON library).
 * Values passed to obj() and arr() must already be JSON text, made with str(), num() or bool().
 */
public final class Json {

    private Json() {
    }

    /**
     * Turns a Java string into a JSON string literal, escaping quotes, backslashes and control characters.
     * @param s the text (null becomes JSON null)
     * @return the quoted JSON string
     */
    public static String str(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                sb.append("\\\"");
            } else if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else if (c < 0x20 || c == '<' || c == '>') {
                // < and > are escaped too, so text can never close a <script> tag
                String hex = Integer.toHexString(c);
                sb.append("\\u");
                for (int k = hex.length(); k < 4; k++) {
                    sb.append('0');
                }
                sb.append(hex);
            } else {
                sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /**
     * @param n a whole number
     * @return the number as JSON text
     */
    public static String num(int n) {
        return String.valueOf(n);
    }

    /**
     * @param d a decimal number
     * @return the number as JSON text, rounded to 3 decimals
     */
    public static String num(double d) {
        return String.valueOf(Math.round(d * 1000) / 1000.0);
    }

    /**
     * @param b a true/false value
     * @return "true" or "false"
     */
    public static String bool(boolean b) {
        return b ? "true" : "false";
    }

    /**
     * Builds a JSON object from name/value pairs.
     * @param pairs name1, value1, name2, value2, ... (values are JSON text)
     * @return the JSON object
     */
    public static String obj(String... pairs) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(str(pairs[i])).append(':').append(pairs[i + 1]);
        }
        return sb.append('}').toString();
    }

    /**
     * Builds a JSON array from the first count values.
     * @param values JSON values
     * @param count how many to use
     * @return the JSON array
     */
    public static String arr(String[] values, int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values[i]);
        }
        return sb.append(']').toString();
    }

    /**
     * @param values JSON values
     * @return the JSON array of all values
     */
    public static String arr(String[] values) {
        return arr(values, values.length);
    }

    /**
     * @param values plain strings
     * @return a JSON array of strings
     */
    public static String strArr(String[] values) {
        String[] parts = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            parts[i] = str(values[i]);
        }
        return arr(parts);
    }

    /**
     * @param values whole numbers
     * @return a JSON array of numbers
     */
    public static String intArr(int[] values) {
        String[] parts = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            parts[i] = num(values[i]);
        }
        return arr(parts);
    }
}
