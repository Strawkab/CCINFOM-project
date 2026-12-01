import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * HazardManager  -  MEMBER 3
 * Hazard reporting: create, search, retrieve, update, assess, confirm / dismiss / resolve,
 * controlled delete, plus Report 3 (Assessed Hazards by Barangay and Severity).
 *
 * Design note: in the redesigned database the assessment lives in table ASSESSMENT
 * (one current row per hazard, assessmentno = "AS" + hazard digits); the hazard row keeps
 * status / closure. Every assessment save also touches the hazard row so its revno protects both.
 */
public class HazardManager {
    private static final String[] TYPES = {"Surface", "Obstruction", "Drainage", "Structural", "Other"};
    private static final String[] SEVERITIES = {"Unassessed", "Low", "Moderate", "High"};
    private static final String[] ASSESSED = {"Low", "Moderate", "High"};
    private static final String[] STATES = {"Reported", "Confirmed", "Resolved", "Dismissed"};

    /** Shared SELECT: hazard + asset + barangay + current assessment. */
    private static final String BASE =
            "SELECT h.hazardno, h.roadno, r.roadname, r.assetype, b.brgycode, b.brgyname, h.reportdt, h.reporter, "
          + "h.haztype, h.details, COALESCE(a.severity, 'Unassessed') AS severity, h.status, "
          + "a.inspdate, a.inspby, a.findings, h.closedt, h.revno "
          + "FROM hazard h JOIN road r ON r.roadno = h.roadno JOIN barangay b ON b.brgycode = r.brgycode "
          + DBTalker.CURRENT_ASSESSMENT_JOIN;

    public void run() {
        boolean back = false;
        while (!back) {
            System.out.println("\n--------- HAZARD MANAGEMENT ---------");
            System.out.println("1. Report a new hazard");
            System.out.println("2. Search / select a hazard (view, edit, assess, confirm, dismiss, resolve, delete)");
            System.out.println("3. Report 3: Assessed Hazards by Barangay and Severity");
            System.out.println("4. Back to main menu");
            int choice = InputHelper.getInt("Enter your choice: ");
            switch (choice) {
                case 1 -> InputHelper.safely(this::createHazard);
                case 2 -> InputHelper.safely(this::searchAndSelect);
                case 3 -> InputHelper.safely(this::report3);
                case 4 -> back = true;
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    // ------------------------------------------------------------------ create

    private void createHazard() throws SQLException {
        System.out.println("\n== Report a new hazard ==");
        String roadno = Pickers.pickAsset(null);
        if (roadno == null) {
            System.out.println("No asset selected. A hazard must be reported against an existing registered asset.");
            return;
        }
        String hazardno = InputHelper.getText("Hazard reference (max 16 chars, office-issued): ", 16);
        if (DBTalker.count("SELECT COUNT(*) FROM hazard WHERE hazardno = ?", hazardno) > 0) {
            System.out.println("That hazard reference already exists. References must be unique.");
            return;
        }
        LocalDate reportdt = InputHelper.getActualDate("Actual report date");
        String reporter = InputHelper.getText("Reporting person/organization (max 100): ", 100, 2);
        String type = InputHelper.chooseEnum("Hazard category", TYPES);
        String details = askDetails(type);

        // severity defaults to Unassessed via the assessment table (no row yet), status 'Reported', revno 1.
        DBTalker.update("INSERT INTO hazard (hazardno, roadno, reportdt, reporter, haztype, details) "
                      + "VALUES (?, ?, ?, ?, ?, ?)", hazardno, roadno, reportdt, reporter, type, details);
        System.out.println("Hazard " + hazardno + " reported at " + roadno
                + " (Unassessed, state Reported, revision 1).");
    }

    private String askDetails(String type) {
        if (type.equals("Other")) {
            System.out.println("Category \"Other\" needs a SPECIFIC explanation of the problem.");
            return InputHelper.getText("Problem description (max 255, at least 15 chars): ", 255, 15);
        }
        return InputHelper.getText("Problem description (max 255): ", 255, 5);
    }

    // ------------------------------------------------------------------ search

    private void searchAndSelect() throws SQLException, DBTalker.RuleException {
        System.out.println("\n== Search hazards (blank / 0 = no restriction) ==");
        String hz = InputHelper.readLine("Hazard reference contains: ");
        String asset = InputHelper.readLine("Asset reference contains: ");
        String brgy = InputHelper.readLine("Barangay (code or name) contains: ");
        String reporter = InputHelper.readLine("Reporter contains: ");
        String type = InputHelper.chooseEnumOrAll("Hazard category", TYPES);
        String sev = InputHelper.chooseEnumOrAll("Current severity", SEVERITIES);
        String state = InputHelper.chooseEnumOrAll("Current state", STATES);
        String basis = InputHelper.chooseEnumOrAll("Date range basis (which date do the range limits apply to?)",
                "Report date", "Assessment date");
        LocalDate from = null;
        LocalDate to = null;
        if (basis != null) {
            from = InputHelper.getOptionalDate("From date (inclusive)");
            to = InputHelper.getOptionalDate("To date (inclusive)");
            if (from != null && to != null && from.isAfter(to)) {
                System.out.println("The start date must not be later than the end date.");
                return;
            }
        }
        DBTalker.Filter f = new DBTalker.Filter();
        if (!hz.isEmpty()) {
            f.and("h.hazardno LIKE ?", InputHelper.like(hz));
        }
        if (!asset.isEmpty()) {
            f.and("h.roadno LIKE ?", InputHelper.like(asset));
        }
        if (!brgy.isEmpty()) {
            f.and("(b.brgycode LIKE ? OR b.brgyname LIKE ?)", InputHelper.like(brgy), InputHelper.like(brgy));
        }
        if (!reporter.isEmpty()) {
            f.and("h.reporter LIKE ?", InputHelper.like(reporter));
        }
        if (type != null) {
            f.and("h.haztype = ?", type);
        }
        if (sev != null) {
            f.and("COALESCE(a.severity, 'Unassessed') = ?", sev);
        }
        if (state != null) {
            f.and("h.status = ?", state);
        }
        if (basis != null) {
            String col = "a.inspdate";
            if (basis.equals("Report date")) {
                col = "h.reportdt";
            }
            if (from != null) {
                f.and(col + " >= ?", from);
            }
            if (to != null) {
                f.and(col + " <= ?", to);
            }
        }
        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT h.hazardno AS reference, h.roadno AS asset, b.brgyname AS barangay, h.reportdt AS reported, "
              + "h.reporter, h.haztype AS category, COALESCE(a.severity, 'Unassessed') AS severity, h.status AS state, "
              + "a.inspdate AS assessed, h.closedt AS closed "
              + "FROM hazard h JOIN road r ON r.roadno = h.roadno JOIN barangay b ON b.brgycode = r.brgycode "
              + DBTalker.CURRENT_ASSESSMENT_JOIN
              + "WHERE 1=1" + f.sql() + " ORDER BY h.reportdt DESC, h.hazardno", f.params());
        if (rows.isEmpty()) {
            System.out.println("No hazards match. This only means no saved hazard report matches - it does not show "
                    + "that no physical problem exists.");
            return;
        }
        InputHelper.printRows(rows);
        if (rows.size() > 1) {
            System.out.println("Several hazards match; they are told apart by reference and asset.");
        }
        String hazardno = InputHelper.pickReference(rows, "reference", "Enter a hazard reference to open it");
        if (hazardno != null) {
            hazardScreen(hazardno);
        }
    }

    // ------------------------------------------------------------------ detail screen

    private void hazardScreen(String hazardno) throws SQLException {
        boolean back = false;
        while (!back) {
            Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
            if (h == null) {
                System.out.println("This hazard no longer exists.");
                return;
            }
            showHazard(h);
            System.out.println("\n1. Edit report details   2. Assess   3. Confirm   4. Dismiss   5. Resolve   6. Delete   7. Back");
            int choice = InputHelper.getInt("Enter your choice: ");
            switch (choice) {
                case 1 -> InputHelper.safely(() -> editHazard(hazardno));
                case 2 -> InputHelper.safely(() -> assess(hazardno));
                case 3 -> InputHelper.safely(() -> confirmHazard(hazardno));
                case 4 -> InputHelper.safely(() -> close(hazardno, "Dismissed"));
                case 5 -> InputHelper.safely(() -> close(hazardno, "Resolved"));
                case 6 -> {
                    final boolean[] deleted = {false};
                    InputHelper.safely(() -> deleted[0] = deleteHazard(hazardno));
                    if (deleted[0]) {
                        return;
                    }
                }
                case 7 -> back = true;
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private void showHazard(Map<String, Object> h) throws SQLException {
        System.out.println("\n===== HAZARD " + h.get("hazardno") + " =====");
        InputHelper.printFields(h, "hazardno", "reportdt", "reporter", "haztype", "details", "status", "closedt", "revno");
        System.out.println("  -- current assessment (not a history) --");
        InputHelper.printFields(h, "severity", "inspdate", "inspby", "findings");
        System.out.println("  -- asset context --");
        InputHelper.printFields(h, "roadno", "roadname", "assetype", "brgycode", "brgyname");
        System.out.println("\nAssignment history:");
        List<Map<String, Object>> wo = DBTalker.query(
                "SELECT w.workno, w.contno, c.contname AS contractor, w.issuedt, w.targetdt, w.status, w.finishdt "
              + "FROM workorder w JOIN contractor c ON c.contno = w.contno WHERE w.hazardno = ? "
              + "ORDER BY w.issuedt DESC, w.workno", h.get("hazardno"));
        if (wo.isEmpty()) {
            System.out.println("  No work orders for this hazard.");
        } else {
            InputHelper.printRows(wo);
        }
    }

    // ------------------------------------------------------------------ edit

    private void editHazard(String hazardno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
        if (h == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        long rev = DBTalker.num(h, "revno");
        System.out.println("\nEditing " + hazardno + " (the reference cannot be changed). Enter = keep current value.");

        String roadno = DBTalker.str(h, "roadno");
        if (InputHelper.confirm("Move this hazard to a different asset (current " + roadno + ")")) {
            String pick = Pickers.pickAsset(null);
            if (pick != null) {
                roadno = pick;
            }
        }
        LocalDate reportdt = DBTalker.date(h, "reportdt");
        String r = InputHelper.readLine("Report date [" + reportdt + "] (YYYY-MM-DD, Enter = keep): ");
        if (!r.isEmpty()) {
            try {
                reportdt = LocalDate.parse(r);
            } catch (java.time.format.DateTimeParseException e) {
                throw new DBTalker.RuleException("Invalid date format. Nothing was saved.");
            }
        }
        String reporter = InputHelper.readLine("Reporter [" + h.get("reporter") + "]: ");
        if (reporter.isEmpty()) {
            reporter = DBTalker.str(h, "reporter");
        } else if (reporter.length() > 100) {
            throw new DBTalker.RuleException("Reporter is too long (max 100).");
        }
        String type = DBTalker.str(h, "haztype");
        if (InputHelper.confirm("Change the category (current " + type + ")")) {
            type = InputHelper.chooseEnum("Hazard category", TYPES);
        }
        String details = InputHelper.readLine("Details [" + h.get("details") + "] (Enter = keep): ");
        if (details.isEmpty()) {
            details = DBTalker.str(h, "details");
        } else if (details.length() > 255) {
            throw new DBTalker.RuleException("Details are too long (max 255).");
        }
        if (type.equals("Other") && details.length() < 15) {
            throw new DBTalker.RuleException("Category \"Other\" requires a specific explanation (at least 15 characters).");
        }
        final String fRoad = roadno;
        final LocalDate fReport = reportdt;
        final String fReporter = reporter;
        final String fType = type;
        final String fDetails = details;

        DBTalker.transaction(tx -> {
            Map<String, Object> cur = DBTalker.queryOne(tx,
                    "SELECT revno, roadno FROM hazard WHERE hazardno = ? FOR UPDATE", hazardno);
            if (cur == null || DBTalker.num(cur, "revno") != rev) {
                throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
            }
            if (fReport.isAfter(LocalDate.now())) {
                throw new DBTalker.RuleException("The report date cannot be in the future.");
            }
            if (!fRoad.equalsIgnoreCase(DBTalker.str(cur, "roadno"))
                    && DBTalker.count(tx, "SELECT COUNT(*) FROM workorder WHERE hazardno = ?", hazardno) > 0) {
                throw new DBTalker.RuleException("This hazard cannot be moved to another asset because work orders depend on it.");
            }
            Map<String, Object> as = DBTalker.queryOne(tx, "SELECT MIN(inspdate) AS firstinsp FROM assessment WHERE hazardno = ?", hazardno);
            LocalDate insp = null;
            if (as != null) {
                insp = DBTalker.date(as, "firstinsp");
            }
            if (insp != null && fReport.isAfter(insp)) {
                throw new DBTalker.RuleException("The report date cannot be later than the assessment date (" + insp + ").");
            }
            DBTalker.updateVersioned(tx,
                    "UPDATE hazard SET roadno = ?, reportdt = ?, reporter = ?, haztype = ?, details = ? "
                  + "WHERE hazardno = ? AND revno = ?", fRoad, fReport, fReporter, fType, fDetails, hazardno, rev);
        });
        System.out.println("Hazard updated.");
    }

    // ------------------------------------------------------------------ assessment

    private void assess(String hazardno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
        if (h == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        String status = DBTalker.str(h, "status");
        if (status.equals("Resolved") || status.equals("Dismissed")) {
            throw new DBTalker.RuleException("Closed hazards (" + status + ") cannot be re-assessed here. "
                    + "A mistaken assessed record needs a controlled correction, and a recurrence is a NEW hazard.");
        }
        long rev = DBTalker.num(h, "revno");
        LocalDate reportdt = DBTalker.date(h, "reportdt");
        System.out.println("\nAssessing " + hazardno + " (reported " + reportdt + "). "
                + "This replaces the current assessment; earlier findings are not kept as history.");
        LocalDate inspdate;
        while (true) {
            inspdate = InputHelper.getActualDate("Actual assessment date");
            if (inspdate.isBefore(reportdt)) {
                System.out.println("An assessment cannot precede the report date (" + reportdt + ").");
            } else {
                break;
            }
        }
        String inspby = InputHelper.getText("Responsible staff member (max 100): ", 100, 2);
        String severity = InputHelper.chooseEnum("Assessed severity (follow the office's assessment guidance)", ASSESSED);
        String findings = InputHelper.getText("Findings (max 255, meaningful): ", 255, 10);
        final LocalDate fDate = inspdate;

        DBTalker.transaction(tx -> {
            Map<String, Object> cur = DBTalker.queryOne(tx,
                    "SELECT revno, status FROM hazard WHERE hazardno = ? FOR UPDATE", hazardno);
            if (cur == null || DBTalker.num(cur, "revno") != rev) {
                throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
            }
            Map<String, Object> first = DBTalker.queryOne(tx,
                    "SELECT MIN(issuedt) AS firstissue FROM workorder WHERE hazardno = ?", hazardno);
            LocalDate firstIssue = null;
            if (first != null) {
                firstIssue = DBTalker.date(first, "firstissue");
            }
            if (firstIssue != null && fDate.isAfter(firstIssue)) {
                throw new DBTalker.RuleException("The assessment date cannot be later than the first work order issue date ("
                        + firstIssue + ").");
            }
            Map<String, Object> existing = DBTalker.queryOne(tx,
                    "SELECT assessmentno FROM assessment WHERE hazardno = ? ORDER BY assessmentno DESC LIMIT 1", hazardno);
            if (existing == null) {
                DBTalker.update(tx, "INSERT INTO assessment (assessmentno, hazardno, severity, inspdate, inspby, findings) "
                        + "VALUES (?, ?, ?, ?, ?, ?)", newAssessmentNo(hazardno), hazardno, severity, fDate, inspby, findings);
            } else {
                DBTalker.update(tx, "UPDATE assessment SET severity = ?, inspdate = ?, inspby = ?, findings = ? "
                        + "WHERE assessmentno = ? AND hazardno = ?",
                        severity, fDate, inspby, findings, DBTalker.str(existing, "assessmentno"), hazardno);
            }
            // Touch the hazard row so its revision number moves (assessment has no revno of its own).
            DBTalker.updateVersioned(tx, "UPDATE hazard SET status = status WHERE hazardno = ? AND revno = ?", hazardno, rev);
        });
        System.out.println("Assessment saved. The hazard stays \"" + status + "\" until you confirm, dismiss or resolve it.");
    }

    private static String newAssessmentNo(String hazardno) {
        String base = hazardno;
        if (hazardno.toUpperCase().startsWith("HZ")) {
            base = hazardno.substring(2);
        }
        String no = "AS" + base;
        if (no.length() > 16) {
            return no.substring(0, 16);
        }
        return no;
    }

    // ------------------------------------------------------------------ confirm / dismiss / resolve

    private void confirmHazard(String hazardno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
        if (h == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        if (!DBTalker.str(h, "status").equals("Reported")) {
            throw new DBTalker.RuleException("Only a hazard in state \"Reported\" can be confirmed (current: "
                    + h.get("status") + ").");
        }
        if (h.get("inspdate") == null || DBTalker.str(h, "severity").equals("Unassessed")) {
            throw new DBTalker.RuleException("Confirmation requires an assessment with a severity other than Unassessed. Assess it first.");
        }
        if (!InputHelper.confirm("Confirm that the office recognizes " + hazardno + " as a problem requiring attention")) {
            return;
        }
        long rev = DBTalker.num(h, "revno");
        DBTalker.transaction(tx -> DBTalker.updateVersioned(tx,
                "UPDATE hazard SET status = 'Confirmed', closedt = NULL WHERE hazardno = ? AND revno = ? AND status = 'Reported'",
                hazardno, rev));
        System.out.println("Hazard confirmed. It is now eligible for a work-order assignment (Member 2's workflow).");
    }

    /** Dismiss or resolve (both close the hazard with an actual closure date). */
    private void close(String hazardno, String target) throws SQLException, DBTalker.RuleException {
        Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
        if (h == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        String status = DBTalker.str(h, "status");
        if (status.equals("Resolved") || status.equals("Dismissed")) {
            throw new DBTalker.RuleException("This hazard is already " + status + ". A recurrence must be a NEW hazard record.");
        }
        if (h.get("inspdate") == null || DBTalker.str(h, "severity").equals("Unassessed")) {
            throw new DBTalker.RuleException(target + " requires a saved assessment. Assess the hazard first.");
        }
        long rev = DBTalker.num(h, "revno");
        LocalDate inspdate = DBTalker.date(h, "inspdate");

        // Show what the open work looks like before the user decides.
        long active = DBTalker.count("SELECT COUNT(*) FROM workorder WHERE hazardno = ? AND status IN ('Assigned','InProgress')", hazardno);
        if (active > 0) {
            throw new DBTalker.RuleException("An active work order (Assigned/InProgress) exists. Complete or cancel it first "
                    + "(Member 2's workflow) before you can " + target.toLowerCase() + " this hazard.");
        }
        Map<String, Object> work = DBTalker.queryOne(
                "SELECT (SELECT MAX(w.finishdt) FROM workorder w WHERE w.hazardno = ?) AS lastfinish, "
              + "(SELECT MAX(l.logdate) FROM worklog l JOIN workorder w2 ON w2.workno = l.workno WHERE w2.hazardno = ?) AS lastlog, "
              + "(SELECT COUNT(*) FROM workorder w3 WHERE w3.hazardno = ? AND w3.status = 'Completed') AS completed",
                hazardno, hazardno, hazardno);
        LocalDate lastWork = latest(DBTalker.date(work, "lastfinish"), DBTalker.date(work, "lastlog"));
        long completed = DBTalker.num(work, "completed");

        String explanation = null;
        if (target.equals("Dismissed")) {
            explanation = InputHelper.getText("Reason for dismissal (added to the findings, max 120): ", 120, 10);
        } else if (completed == 0) {
            System.out.println("No contractor work was completed for this hazard, so the resolution must be explained in the findings.");
            explanation = InputHelper.getText("Explain why it is resolved (added to the findings, max 120): ", 120, 10);
        } else {
            System.out.println("Completed work exists. Verify the problem was actually addressed - completing an order does not resolve a hazard by itself.");
        }
        LocalDate closedt;
        while (true) {
            closedt = InputHelper.getActualDate("Actual closure date");
            if (closedt.isBefore(inspdate)) {
                System.out.println("Closure cannot precede the assessment date (" + inspdate + ").");
            } else if (target.equals("Resolved") && lastWork != null && closedt.isBefore(lastWork)) {
                System.out.println("Resolution cannot precede the relevant recorded work (" + lastWork + ").");
            } else {
                break;
            }
        }
        if (!InputHelper.confirm("Mark " + hazardno + " as " + target + " on " + closedt)) {
            return;
        }
        final String why = explanation;
        final LocalDate fClose = closedt;
        DBTalker.transaction(tx -> {
            Map<String, Object> cur = DBTalker.queryOne(tx, "SELECT revno FROM hazard WHERE hazardno = ? FOR UPDATE", hazardno);
            if (cur == null || DBTalker.num(cur, "revno") != rev) {
                throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
            }
            if (DBTalker.count(tx, "SELECT COUNT(*) FROM workorder WHERE hazardno = ? AND status IN ('Assigned','InProgress')", hazardno) > 0) {
                throw new DBTalker.RuleException("A work order became active just now; it must be completed or cancelled first.");
            }
            if (why != null) {
                Map<String, Object> a = DBTalker.queryOne(tx, "SELECT assessmentno, findings FROM assessment WHERE hazardno = ? "
                        + "ORDER BY assessmentno DESC LIMIT 1", hazardno);
                String merged = DBTalker.str(a, "findings") + " | " + target + ": " + why;
                if (merged.length() > 255) {
                    throw new DBTalker.RuleException("Findings + your explanation exceed 255 characters. Use a shorter explanation.");
                }
                DBTalker.update(tx, "UPDATE assessment SET findings = ? WHERE assessmentno = ? AND hazardno = ?",
                        merged, DBTalker.str(a, "assessmentno"), hazardno);
            }
            DBTalker.updateVersioned(tx, "UPDATE hazard SET status = ?, closedt = ? WHERE hazardno = ? AND revno = ?",
                    target, fClose, hazardno, rev);
        });
        System.out.println("Hazard " + hazardno + " is now " + target + ".");
    }

    private static LocalDate latest(LocalDate a, LocalDate b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        if (a.isAfter(b)) {
            return a;
        }
        return b;
    }

    // ------------------------------------------------------------------ delete

    private boolean deleteHazard(String hazardno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> h = DBTalker.queryOne(BASE + "WHERE h.hazardno = ?", hazardno);
        if (h == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        if (!DBTalker.str(h, "status").equals("Reported") || h.get("inspdate") != null) {
            System.out.println("Only an erroneous, unassessed \"Reported\" hazard can be deleted. Assessed, resolved and "
                    + "dismissed records are retained (use a controlled correction instead).");
            return false;
        }
        if (DBTalker.count("SELECT COUNT(*) FROM workorder WHERE hazardno = ?", hazardno) > 0) {
            System.out.println("Cannot delete: work orders exist for this hazard.");
            return false;
        }
        if (!InputHelper.confirmByTyping("Delete the ERRONEOUS report " + hazardno + " permanently", hazardno)) {
            System.out.println("Deletion cancelled.");
            return false;
        }
        long rev = DBTalker.num(h, "revno");
        DBTalker.transaction(tx -> {
            DBTalker.queryOne(tx, "SELECT hazardno FROM hazard WHERE hazardno = ? FOR UPDATE", hazardno);
            if (DBTalker.count(tx, "SELECT COUNT(*) FROM workorder WHERE hazardno = ?", hazardno) > 0
                    || DBTalker.count(tx, "SELECT COUNT(*) FROM assessment WHERE hazardno = ?", hazardno) > 0) {
                throw new DBTalker.RuleException("The hazard now has work orders or an assessment, so it cannot be deleted.");
            }
            DBTalker.updateVersioned(tx, "DELETE FROM hazard WHERE hazardno = ? AND revno = ? AND status = 'Reported'", hazardno, rev);
        });
        System.out.println("Hazard " + hazardno + " deleted.");
        return true;
    }

    // ------------------------------------------------------------------ report 3

    private void report3() throws SQLException {
        System.out.println("\n== Report 3: Assessed Hazards by Barangay and Severity (Member 3) ==");
        LocalDate start = InputHelper.getDate("Start date (inclusive)");
        LocalDate end = InputHelper.getDate("End date (inclusive)");
        if (start.isAfter(end)) {
            System.out.println("The start date must not be later than the end date.");
            return;
        }
        List<Map<String, Object>> brgys = DBTalker.query("SELECT brgycode, brgyname FROM barangay ORDER BY brgycode");
        System.out.println("Barangays: ");
        InputHelper.printRows(brgys);
        String brgy = InputHelper.readLine("Barangay code filter (blank = all): ");
        String sev = InputHelper.chooseEnumOrAll("Assessed severity", ASSESSED);
        String type = InputHelper.chooseEnumOrAll("Physical asset type", "Roadway", "Bridge");
        int min = InputHelper.getNonNegInt("Minimum assessed-hazard count (applies to each barangay+severity group)");

        DBTalker.Filter f = new DBTalker.Filter();
        f.and("a.severity <> 'Unassessed'");
        f.and("a.inspdate BETWEEN ? AND ?", start, end);
        if (!brgy.isEmpty()) {
            f.and("b.brgycode = ?", brgy);
        }
        if (sev != null) {
            f.and("a.severity = ?", sev);
        }
        if (type != null) {
            f.and("r.assetype = ?", type);
        }
        List<Object> params = new ArrayList<>(f.params());
        params.add(min);

        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT b.brgycode, b.brgyname AS current_name, a.severity, COUNT(*) AS assessed_hazards, "
              + "COUNT(DISTINCT h.roadno) AS distinct_assets, MIN(a.inspdate) AS first_assessed, "
              + "MAX(a.inspdate) AS last_assessed "
              + "FROM hazard h JOIN assessment a ON a.hazardno = h.hazardno "
              + "JOIN road r ON r.roadno = h.roadno JOIN barangay b ON b.brgycode = r.brgycode "
              + "WHERE 1=1" + f.sql()
              + " GROUP BY b.brgycode, b.brgyname, a.severity HAVING COUNT(*) >= ? "
              + "ORDER BY assessed_hazards DESC, b.brgycode, a.severity", params);

        System.out.println("\nREPORT 3: Assessed Hazards by Barangay and Severity   (Responsible member: Nathan)");
        System.out.println("Period (inclusive): " + start + " to " + end + "   Date basis: assessment date");
        String barangayFilter = "All";
        if (!brgy.isEmpty()) {
            barangayFilter = brgy;
        }
        String severityFilter = "All assessed severities";
        if (sev != null) {
            severityFilter = sev;
        }
        String typeFilter = "All";
        if (type != null) {
            typeFilter = type;
        }
        System.out.println("Filters: barangay=" + barangayFilter + ", severity=" + severityFilter
                + ", asset type=" + typeFilter + "   Minimum count per group: " + min);
        System.out.println("Unassessed hazards do not contribute. Counts use CURRENT saved assessments and CURRENT barangay names.\n");
        if (rows.isEmpty()) {
            System.out.println("No qualifying assessments found. This does not mean there are no physical problems.");
        } else {
            InputHelper.printRows(rows);
        }
    }
}
