package campus.service;

/** Direct shuttle trips from the UM-WOW 2024 pre-arrival route diagram, page 16. */
public final class ShuttleGuide {
    private ShuttleGuide() { }

    public static final String SOURCE = "https://hep.um.edu.my/SPECIAL%20ACTIVITIES/UM-WOW/UMWOW%202024/"
            + "Pre-Arrival%20Briefing%20Slides%20%28Full%20Time%20Students%29.pptx.pdf#page=16";
    private static final String CENTRAL = "UM Central";
    private static final String KINABALU = "Kinabalu / Tun Ahmad Zaidi";
    private static final String KURSHIAH = "Kurshiah / Bestari / Za'ba";
    private static final String ISLAMIC = "Academy of Islamic Studies";
    private static final String ENGINEERING = "Faculty of Engineering";
    private static final String SCIENCE = "Faculty of Science";
    private static final String ASASI = "Pusat Asasi Sains";
    private static final String[] LINES = {"AB", "BA", "C", "E"};
    private static final String[][] STOPS = {
        {CENTRAL, KURSHIAH, KINABALU, ISLAMIC, "Ungku Aziz", "Raja Dr Nazrin Shah",
            "Tunku Abdul Rahman", ENGINEERING, CENTRAL},
        {CENTRAL, ASASI, "Dayasari", ISLAMIC, KINABALU, "Academy of Malay Studies", KURSHIAH, SCIENCE},
        {CENTRAL, ASASI, "KTM Angkasapuri", "Pantai Permai", "Bangsar South", ENGINEERING, CENTRAL},
        {CENTRAL, "Tun Syed Zahiruddin", SCIENCE}
    };

    /** Maps nearby landmarks to boarding points (UM college handbook and UESS 2024 facilities guide). */
    private static String stop(String place) {
        String name = place == null ? "" : place.trim();
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "fsktm", "kk8", "kolej kediaman kinabalu", "kolej kediaman kinabalu (kk8)",
                    "faculty of computer science and information technology", "kinabalu" -> KINABALU;
            case "student health clinic", "um clinic", "um clinic (student health clinic)",
                    "klinik kesihatan pelajar", "um sentral" -> CENTRAL;
            default -> name;
        };
    }

    /** Picks the direct published trip with the fewest intervening stops in the listed direction. */
    public static String directions(String from, String to) {
        String board = stop(from), exit = stop(to);
        String result = "No direct trip found in the saved AB, BA, C and E routes. Try named stops "
                + "such as UM Central or FSKTM, or check other options in Google Maps.";
        int best = Integer.MAX_VALUE;
        for (int line = 0; line < STOPS.length; line++) {
            String[] stops = STOPS[line];
            for (int i = 0; i < stops.length; i++) {
                if (!stops[i].equalsIgnoreCase(board)) continue;
                if (board.equalsIgnoreCase(exit)) return "Both places use the " + stops[i]
                        + " stop. Walk between them.";
                for (int j = i + 1; j < stops.length && j - i < best; j++) {
                    if (stops[j].equalsIgnoreCase(exit)) {
                        best = j - i;
                        result = "Take UM shuttle " + LINES[line] + ". Board at " + stops[i]
                                + " towards " + stops[i + 1] + ". Get off at " + stops[j] + ".";
                        if (!stops[j].equalsIgnoreCase(to.trim())) result += " Continue on foot to " + to.trim() + ".";
                        break;
                    }
                }
            }
        }
        return result;
    }

    /** Supplies the same ordered route data and landmark mapping to the assistant. */
    static String reference() {
        StringBuilder text = new StringBuilder("UM-WOW 2024 shuttle guide (historical, no live arrivals):\n");
        for (int i = 0; i < LINES.length; i++) {
            text.append(LINES[i]).append(": ").append(String.join(" -> ", STOPS[i])).append('\n');
        }
        return text + "FSKTM and KK8 use the Kinabalu / Tun Ahmad Zaidi stop. For UM Clinic "
                + "(Student Health Clinic), walk from UM Central. Follow stop order; do not reverse lines. "
                + "Give the route code, boarding and exit stops when known. For other coverage or live service "
                + "say what is unknown. Route source: " + SOURCE + "\n";
    }
}
