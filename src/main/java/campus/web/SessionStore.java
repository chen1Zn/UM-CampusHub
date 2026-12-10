package campus.web;

import campus.model.User;
import java.security.SecureRandom;

/**
 * Remembers who is logged in on which browser. Each login gets a random token that the browser
 * keeps in a cookie. Tokens and users are kept in two parallel arrays with a counter.
 * Sessions live only in memory: restarting the program logs everyone out.
 */
public class SessionStore {

    private final SecureRandom random = new SecureRandom();
    private String[] tokens = new String[8];
    private User[] users = new User[8];
    private int count = 0;

    /**
     * Starts a session for a user.
     * @param user the logged-in user
     * @return the new token (32 hex characters)
     */
    public synchronized String create(User user) {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            sb.append(String.format("%02x", bytes[i] & 0xff));
        }
        String token = sb.toString();
        if (count == tokens.length) {
            String[] t2 = new String[tokens.length * 2];
            User[] u2 = new User[users.length * 2];
            for (int i = 0; i < count; i++) {
                t2[i] = tokens[i];
                u2[i] = users[i];
            }
            tokens = t2;
            users = u2;
        }
        tokens[count] = token;
        users[count] = user;
        count++;
        return token;
    }

    /**
     * @param token a token from a cookie
     * @return the user of that session, or null when the token is unknown
     */
    public synchronized User find(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            if (tokens[i].equals(token)) {
                return users[i];
            }
        }
        return null;
    }

    /**
     * Ends a session (logout). Unknown tokens are ignored.
     * @param token the token to remove
     */
    public synchronized void remove(String token) {
        for (int i = 0; i < count; i++) {
            if (tokens[i].equals(token)) {
                for (int k = i; k < count - 1; k++) {
                    tokens[k] = tokens[k + 1];
                    users[k] = users[k + 1];
                }
                count--;
                tokens[count] = null;
                users[count] = null;
                return;
            }
        }
    }
}
