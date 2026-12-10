package campus;

import campus.model.CampusRecord;
import campus.service.AuthService;
import campus.service.CampusDeskService;
import campus.service.CampusFindService;
import campus.service.CampusFixService;
import campus.service.StudySpaceService;
import campus.util.AIHelper;
import campus.util.FileManager;

/**
 * The backend that both user interfaces (Swing GUI and Scanner text menu) talk to.
 * It owns one object of every service and gives access to them.
 */
public class CampusSystem {
    private final AuthService auth;
    private final CampusFindService find;
    private final StudySpaceService study;
    private final CampusFixService fix;
    private final CampusDeskService desk;

    /** Creates every service; the AI helper reads its key from config.txt. */
    public CampusSystem() {
        auth = new AuthService();
        find = new CampusFindService();
        study = new StudySpaceService();
        fix = new CampusFixService();
        desk = new CampusDeskService(new AIHelper("config.txt"));
    }

    /** Loads every data file so the program continues where it stopped. */
    public void loadAll() {
        auth.load();
        find.load();
        study.load();
        fix.load();
        desk.load();
    }

    /** @return the account service */
    public AuthService getAuth() {
        return auth;
    }

    /** @return the CampusFind (lost and found) service */
    public CampusFindService getFind() {
        return find;
    }

    /** @return the StudySpace (room booking) service */
    public StudySpaceService getStudy() {
        return study;
    }

    /** @return the CampusFix (repair ticket) service */
    public CampusFixService getFix() {
        return fix;
    }

    /** @return the CampusDesk (places, routes, guides, AI) service */
    public CampusDeskService getDesk() {
        return desk;
    }

    /**
     * Collects one student's records from all four modules into one array.
     * The array holds LostItem, Booking, RepairTicket and Errand objects
     * as their parent type CampusRecord (polymorphism).
     * @param studentId matric number
     * @return every record of that student
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        CampusRecord[] a = find.getRecordsOf(studentId);
        CampusRecord[] b = study.getRecordsOf(studentId);
        CampusRecord[] c = fix.getRecordsOf(studentId);
        CampusRecord[] d = desk.getRecordsOf(studentId);
        CampusRecord[] all = new CampusRecord[a.length + b.length + c.length + d.length];
        int k = 0;
        for (int i = 0; i < a.length; i++) {
            all[k++] = a[i];
        }
        for (int i = 0; i < b.length; i++) {
            all[k++] = b[i];
        }
        for (int i = 0; i < c.length; i++) {
            all[k++] = c[i];
        }
        for (int i = 0; i < d.length; i++) {
            all[k++] = d[i];
        }
        return all;
    }

    /**
     * Writes one report file per module into reports/.
     * @return the paths written (a failed write is reported as "FAILED: module")
     */
    public String[] exportAllReports() {
        String[] modules = {"campusfind", "studyspace", "campusfix", "campusdesk"};
        String[] contents = {find.buildReport(), study.buildReport(), fix.buildReport(), desk.buildReport()};
        String[] paths = new String[modules.length];
        for (int i = 0; i < modules.length; i++) {
            String p = FileManager.writeReport(modules[i], contents[i]);
            paths[i] = (p == null) ? "FAILED: " + modules[i] : p;
        }
        return paths;
    }
}
