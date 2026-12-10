package campus.util;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * Shared helper for reading and writing the plain-text data files,
 * building IDs and writing report files. Every data file lives in data/,
 * every report in reports/.
 */
public class FileManager {
    /** Folder that holds every data file. */
    public static final String DATA_DIR = "data";
    /** Folder that holds exported reports. */
    public static final String REPORT_DIR = "reports";
    /** A file every copy of the project has; used to recognise the project folder. */
    private static final String MARKER = "data" + File.separator + "users.txt";
    /** The project folder (the one with data/, web/ and config.txt), found once at start-up. */
    private static File projectDir = null;

    /**
     * Returns the project folder. Normally this is the working folder. When the program is started
     * one folder too high (for example the folder created by unzipping a download, with the project
     * one level inside it), the project folder inside it is used instead and a note is printed.
     * When no data folder can be found anywhere, a clear warning is printed once.
     * @return the project folder
     */
    public static File getProjectDir() {
        if (projectDir != null) {
            return projectDir;
        }
        File here = new File(System.getProperty("user.dir"));
        if (new File(here, MARKER).isFile()) {
            projectDir = here;
            return projectDir;
        }
        File[] children = here.listFiles();
        if (children != null) {
            for (int i = 0; i < children.length; i++) {
                if (children[i].isDirectory() && new File(children[i], MARKER).isFile()) {
                    projectDir = children[i];
                    System.out.println("Note: the program was started in " + here.getAbsolutePath());
                    System.out.println("      Using the project folder " + projectDir.getAbsolutePath() + " instead.");
                    return projectDir;
                }
            }
        }
        projectDir = here;
        System.out.println("WARNING: no data folder (data/users.txt) was found in " + here.getAbsolutePath() + ".");
        System.out.println("         All lists will be empty. Run the program from the project folder");
        System.out.println("         (the folder with pom.xml), or set it as the Working directory in the IDE.");
        return projectDir;
    }

    /**
     * @param relativePath a path inside the project folder, e.g. "config.txt" or "web"
     * @return that file or folder inside the project folder
     */
    public static File inProject(String relativePath) {
        return new File(getProjectDir(), relativePath);
    }

    /**
     * Reads every useful line of data/&lt;fileName&gt;.
     * Blank lines and lines starting with # are skipped.
     * @param fileName file name inside data/
     * @return the lines, exactly as many as were read; length 0 when the file does not exist
     */
    public static String[] readLines(String fileName) {
        File file = new File(inProject(DATA_DIR), fileName);
        String[] lines = new String[50];
        int count = 0;
        if (!file.exists()) {
            return new String[0];
        }
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (count == lines.length) {
                    String[] bigger = new String[lines.length * 2];
                    for (int i = 0; i < count; i++) {
                        bigger[i] = lines[i];
                    }
                    lines = bigger;
                }
                lines[count] = line;
                count++;
            }
        } catch (IOException e) {
            System.err.println("Warning: could not read " + file.getPath() + ": " + e.getMessage());
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = lines[i];
        }
        return result;
    }

    /**
     * Rewrites data/&lt;fileName&gt; with the first count lines.
     * @param fileName file name inside data/
     * @param lines lines to write
     * @param count how many of the lines to write
     * @return true when the file was written
     */
    public static boolean writeLines(String fileName, String[] lines, int count) {
        File dir = inProject(DATA_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File file = new File(dir, fileName);
        try (PrintWriter pw = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            for (int i = 0; i < count; i++) {
                pw.println(lines[i]);
            }
            return true;
        } catch (IOException e) {
            System.err.println("Error: could not save " + file.getPath() + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Makes user text safe to store: trims it, replaces | with / and line breaks with spaces.
     * @param text raw text, may be null
     * @return cleaned text ("" for null)
     */
    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        return text.trim().replace("|", "/").replace("\r", " ").replace("\n", " ");
    }

    /**
     * Builds an ID from a prefix and a number padded with zeros.
     * Example: formatId("L", 7, 3) returns "L007"; formatId("R", 3, 2) returns "R03".
     * @param prefix letter prefix
     * @param number running number
     * @param digits how many digits to pad to
     * @return the ID
     */
    public static String formatId(String prefix, int number, int digits) {
        String n = String.valueOf(number);
        while (n.length() < digits) {
            n = "0" + n;
        }
        return prefix + n;
    }

    /**
     * Reads the number part of an ID, e.g. "L007" gives 7.
     * @param id the ID
     * @return the number, or 0 when it cannot be read
     */
    public static int numberPart(String id) {
        if (id == null) {
            return 0;
        }
        String digits = "";
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c >= '0' && c <= '9') {
                digits += c;
            }
        }
        if (digits.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Writes a report to reports/report_&lt;module&gt;_&lt;today&gt;.txt.
     * @param module module name in lower case, e.g. "campusfix"
     * @param content the report text
     * @return the path written, or null when writing failed
     */
    public static String writeReport(String module, String content) {
        File dir = inProject(REPORT_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File file = new File(dir, "report_" + module + "_" + today() + ".txt");
        try (PrintWriter pw = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            pw.println("UM Campus Service Platform - " + module + " report");
            pw.println("Generated on " + today());
            pw.println("----------------------------------------");
            pw.println(content);
            return REPORT_DIR + "/" + file.getName();
        } catch (IOException e) {
            System.err.println("Error: could not write report " + file.getPath() + ": " + e.getMessage());
            return null;
        }
    }

    /** @return today's date as yyyy-MM-dd */
    public static String today() {
        return LocalDate.now().toString();
    }
}
