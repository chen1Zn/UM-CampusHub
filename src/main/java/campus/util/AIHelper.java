package campus.util;

import campus.exception.AIServiceException;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Sends questions to the ILMU chat API (OpenAI-compatible) and returns the answer text.
 * Every AI request in the program goes through {@link #ask(String)}.
 * <p>
 * Only java.net.HttpURLConnection is used. The JSON request is built by string
 * concatenation and the reply is read with indexOf / substring / charAt, so no
 * external library is needed. Every answer is appended to data/ai_log.txt.
 * The API key is never printed or logged.
 */
public class AIHelper {
    /** Chat completion endpoint of ILMU. */
    public static final String API_URL = "https://api.ilmu.ai/v1/chat/completions";
    /** Model used when config.txt has no model= line. */
    public static final String DEFAULT_MODEL = "ilmu-mini-v3.3";
    /** Log file name inside data/. */
    private static final String LOG_FILE = "ai_log.txt";
    /** Placeholder key from config.example.txt, treated as "no key". */
    private static final String PLACEHOLDER_KEY = "sk-your-ilmu-key";
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 60000;

    private final String configPath;
    private String apiKey;
    private String model;
    /** Why the configuration cannot be used, or null when it is fine. */
    private String configProblem;

    /**
     * Creates the helper and reads api_key= and model= from the config file.
     * A missing or broken file does not stop the program: ask() will throw
     * AIServiceException later and every other feature keeps working.
     * @param configPath path of config.txt (relative to the working directory)
     */
    public AIHelper(String configPath) {
        this.configPath = configPath;
        loadConfig();
    }

    /**
     * Reads the config file again. Blank lines and lines starting with # are ignored.
     * Sets configProblem when the file or the key is missing.
     */
    private void loadConfig() {
        apiKey = null;
        model = DEFAULT_MODEL;
        configProblem = null;
        File file = FileManager.inProject(configPath);
        if (!file.exists()) {
            configProblem = file.getName() + " not found - copy config.example.txt to config.txt and add your API key";
            return;
        }
        try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("﻿")) {
                    line = line.substring(1).trim();   // byte order mark written by some editors
                }
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim().toLowerCase();
                String value = line.substring(eq + 1).trim();
                if (key.equals("api_key")) {
                    apiKey = value;
                } else if (key.equals("model") && !value.isEmpty()) {
                    model = value;
                }
            }
        } catch (IOException e) {
            configProblem = "cannot read " + file.getName();
            return;
        }
        if (apiKey == null || apiKey.isEmpty() || apiKey.equals(PLACEHOLDER_KEY)) {
            apiKey = null;
            configProblem = "no api_key in " + file.getName();
        }
    }

    /**
     * Sends one prompt to the AI and returns its answer. The answer is also appended to data/ai_log.txt.
     * The config file is read again first, so fixing config.txt works without a restart.
     * @param prompt the full prompt text
     * @return the answer text
     * @throws AIServiceException when there is no config/key, the network fails or times out,
     *         the server answers with a non-200 code, or the reply cannot be understood
     */
    public String ask(String prompt) throws AIServiceException {
        if (prompt == null || prompt.trim().isEmpty()) {
            throw new AIServiceException("the question is empty");
        }
        loadConfig();
        if (configProblem != null) {
            throw new AIServiceException(configProblem);
        }
        String body = "{\"model\":\"" + escapeJson(model) + "\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}]}";

        HttpURLConnection conn = null;
        String responseText;
        try {
            conn = (HttpURLConnection) URI.create(API_URL).toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            if (code != 200) {
                String hint = "";
                if (code == 401 || code == 403) {
                    hint = " - check api_key in config.txt";
                } else if (code == 404) {
                    hint = " - check model in config.txt";
                } else if (code == 429) {
                    hint = " - too many requests, try again later";
                }
                throw new AIServiceException("the AI server returned HTTP " + code + hint);
            }
            responseText = readAll(conn.getInputStream());
        } catch (SocketTimeoutException e) {
            throw new AIServiceException("the AI server did not answer in time");
        } catch (UnknownHostException e) {
            throw new AIServiceException("cannot reach api.ilmu.ai - check your internet connection");
        } catch (IOException e) {
            throw new AIServiceException("network error: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " - " + e.getMessage()));
        } catch (IllegalArgumentException e) {
            throw new AIServiceException("bad AI server address");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }

        String answer = extractContent(responseText);
        if (answer == null) {
            throw new AIServiceException("could not understand the AI reply");
        }
        answer = removeThinking(answer).trim();
        if (answer.isEmpty()) {
            throw new AIServiceException("the AI returned an empty answer");
        }
        appendLog(prompt, answer);
        return answer;
    }

    /** Reads a whole stream as UTF-8 text. */
    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int n;
            while ((n = br.read(buffer)) != -1) {
                sb.append(buffer, 0, n);
            }
        }
        return sb.toString();
    }

    /**
     * Escapes text so it can be placed inside a JSON string literal:
     * quotes, backslashes, newlines, tabs and other control characters.
     * @param text raw text
     * @return the escaped text (without surrounding quotes)
     */
    static String escapeJson(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                default:
                    if (c < 0x20) {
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
        }
        return sb.toString();
    }

    /**
     * Finds the answer text in an OpenAI-style reply: the "content" string that comes
     * after "message" (choices[0].message.content), with JSON escapes undone.
     * @param json the raw reply body
     * @return the answer, or null when it cannot be found
     */
    static String extractContent(String json) {
        if (json == null) {
            return null;
        }
        int msg = json.indexOf("\"message\"");
        if (msg < 0) {
            return null;
        }
        int key = json.indexOf("\"content\"", msg);
        if (key < 0) {
            return null;
        }
        int i = key + "\"content\"".length();
        i = skipSpaces(json, i);
        if (i >= json.length() || json.charAt(i) != ':') {
            return null;
        }
        i = skipSpaces(json, i + 1);
        if (i >= json.length() || json.charAt(i) != '"') {
            return null;   // e.g. "content": null
        }
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                if (i + 1 >= json.length()) {
                    return null;
                }
                char e = json.charAt(i + 1);
                switch (e) {
                    case 'n':
                        sb.append('\n');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 'b':
                        sb.append('\b');
                        break;
                    case 'f':
                        sb.append('\f');
                        break;
                    case '"':
                        sb.append('"');
                        break;
                    case '\\':
                        sb.append('\\');
                        break;
                    case '/':
                        sb.append('/');
                        break;
                    case 'u':
                        if (i + 6 > json.length()) {
                            return null;
                        }
                        try {
                            sb.append((char) Integer.parseInt(json.substring(i + 2, i + 6), 16));
                        } catch (NumberFormatException ex) {
                            return null;
                        }
                        i += 4;
                        break;
                    default:
                        sb.append(e);
                }
                i += 2;
            } else {
                sb.append(c);
                i++;
            }
        }
        return null;   // the string never ended
    }

    /** @return the first index at or after i that is not a space, tab or line break */
    private static int skipSpaces(String s, int i) {
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\n'
                || s.charAt(i) == '\r' || s.charAt(i) == '\t')) {
            i++;
        }
        return i;
    }

    /** Some reasoning models put "&lt;think&gt;...&lt;/think&gt;" before the answer; keep only the answer. */
    private static String removeThinking(String answer) {
        int end = answer.indexOf("</think>");
        if (answer.trim().startsWith("<think>") && end >= 0) {
            return answer.substring(end + "</think>".length());
        }
        return answer;
    }

    /**
     * Appends one question/answer pair to data/ai_log.txt:
     * "[timestamp] Q: question", "A: answer on one line", blank line.
     * The question is the "Question:" line of the prompt when there is one,
     * otherwise the first line of the prompt, shortened to 200 characters.
     */
    private static void appendLog(String prompt, String answer) {
        File dir = FileManager.inProject(FileManager.DATA_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        try (PrintWriter pw = new PrintWriter(new FileWriter(new File(dir, LOG_FILE), StandardCharsets.UTF_8, true))) {
            pw.println("[" + time + "] Q: " + shortQuestion(prompt));
            pw.println("A: " + oneLine(answer));
            pw.println();
        } catch (IOException e) {
            System.err.println("Warning: could not write data/" + LOG_FILE + ": " + e.getMessage());
        }
    }

    /** @return the question part of a prompt, on one line and at most 200 characters */
    static String shortQuestion(String prompt) {
        String q;
        int pos = prompt.lastIndexOf("Question:");
        if (pos >= 0) {
            q = prompt.substring(pos + "Question:".length());
        } else {
            int nl = prompt.indexOf('\n');
            q = (nl >= 0) ? prompt.substring(0, nl) : prompt;
        }
        q = oneLine(q).trim();
        if (q.length() > 200) {
            q = q.substring(0, 197) + "...";
        }
        return q;
    }

    /** @return the text with every line break replaced by a space */
    private static String oneLine(String text) {
        return text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
    }
}
