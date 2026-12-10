package campus.web;

import com.sun.net.httpserver.HttpExchange;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * One HTTP request from the web page: its method, the action name and the form fields.
 * Fields come from the query string (GET) and the url-encoded body (POST) and are kept
 * in two plain arrays with a counter.
 */
public class Request {

    /** Largest body accepted (64 KB is far more than any form needs). */
    private static final int MAX_BODY = 64 * 1024;

    private final String method;
    private final String path;
    private final String cookieHeader;
    private String[] names = new String[8];
    private String[] values = new String[8];
    private int count = 0;

    /**
     * Reads the method, path, cookie header, query string and body of an exchange.
     * @param ex the exchange from the JDK HttpServer
     * @throws IOException when the body cannot be read
     * @throws ApiException when the body is too large
     */
    public Request(HttpExchange ex) throws IOException, ApiException {
        method = ex.getRequestMethod().toUpperCase();
        path = ex.getRequestURI().getPath();
        cookieHeader = ex.getRequestHeaders().getFirst("Cookie");
        parseForm(ex.getRequestURI().getRawQuery());
        if (method.equals("POST")) {
            parseForm(readBody(ex.getRequestBody()));
        }
    }

    /** @return "GET" or "POST" */
    public String getMethod() {
        return method;
    }

    /** @return the address path, e.g. /api/find/items */
    public String getPath() {
        return path;
    }

    /**
     * @param name field name
     * @return the field value (trimmed), or "" when the field was not sent
     */
    public String get(String name) {
        for (int i = 0; i < count; i++) {
            if (names[i].equals(name)) {
                return values[i].trim();
            }
        }
        return "";
    }

    /**
     * @param name field name
     * @return the field value exactly as typed (not trimmed), or "" when missing; used for passwords
     */
    public String getRaw(String name) {
        for (int i = 0; i < count; i++) {
            if (names[i].equals(name)) {
                return values[i];
            }
        }
        return "";
    }

    /**
     * Reads one cookie value from the Cookie header, e.g. "sid".
     * @param name cookie name
     * @return the value, or "" when there is no such cookie
     */
    public String getCookie(String name) {
        if (cookieHeader == null) {
            return "";
        }
        String[] parts = cookieHeader.split(";");
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i].trim();
            int eq = p.indexOf('=');
            if (eq > 0 && p.substring(0, eq).equals(name)) {
                return p.substring(eq + 1);
            }
        }
        return "";
    }

    /** Splits "a=1&b=2" into fields and adds them. */
    private void parseForm(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String[] pairs = text.split("&");
        for (int i = 0; i < pairs.length; i++) {
            if (pairs[i].isEmpty()) {
                continue;
            }
            int eq = pairs[i].indexOf('=');
            String n = (eq < 0) ? pairs[i] : pairs[i].substring(0, eq);
            String v = (eq < 0) ? "" : pairs[i].substring(eq + 1);
            add(decode(n), decode(v));
        }
    }

    /** Adds one field, growing the arrays by copying when they are full. */
    private void add(String name, String value) {
        if (count == names.length) {
            String[] n2 = new String[names.length * 2];
            String[] v2 = new String[values.length * 2];
            for (int i = 0; i < count; i++) {
                n2[i] = names[i];
                v2[i] = values[i];
            }
            names = n2;
            values = v2;
        }
        names[count] = name;
        values[count] = value;
        count++;
    }

    /** Decodes %xx and + in a form value; a badly encoded value is kept as it is. */
    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    /** Reads the whole body as UTF-8 text, refusing bodies larger than MAX_BODY. */
    private static String readBody(InputStream in) throws IOException, ApiException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BODY) {
                throw new ApiException(413, "The request is too large.");
            }
        }
        return out.toString(StandardCharsets.UTF_8);
    }
}
