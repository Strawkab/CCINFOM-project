import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ContractorManager
 * Contractor registration: create, search, retrieve, update, activate/deactivate,
 * controlled delete, plus Report 1 (Contractor Assignment Participation).
 */
public class ContractorManager {

    public void run() {
        boolean back = false;
        while (!back) {
            System.out.println("\n--------- CONTRACTOR MANAGEMENT ---------");
            System.out.println("1. Register a new contractor");
            System.out.println("2. Search / select a contractor (view, edit, activate/deactivate, delete)");
            System.out.println("3. Report 1: Contractor Assignment Participation");
            System.out.println("4. Back to main menu");
            int choice = InputHelper.getInt("Enter your choice: ");
            switch (choice) {
                case 1 -> InputHelper.safely(this::createContractor);
                case 2 -> InputHelper.safely(this::searchAndSelect);
                case 3 -> InputHelper.safely(this::report1);
                case 4 -> back = true;
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    // create

    private void createContractor() throws SQLException, DBTalker.RuleException {
        System.out.println("\n== Register new contractor ==");
        System.out.println("(Tip: use option 2 first if you want to search for an existing registration.)");

        String contno = InputHelper.getText("Contractor reference (max 12 chars, issued by the LGU register): ", 12);
        if (DBTalker.count("SELECT COUNT(*) FROM contractor WHERE contno = ?", contno) > 0) {
            System.out.println("That contractor reference is already registered. References must be unique.");
            return;
        }
        String name = InputHelper.getText("Registered business name (max 120): ", 120, 2);

        // Similar names prompt a review, never an automatic rejection.
        List<Map<String, Object>> similar = DBTalker.query(
                "SELECT contno AS reference, contname AS name, contact, address, active FROM contractor "
              + "WHERE contname LIKE ? OR ? LIKE CONCAT('%', contname, '%') ORDER BY contname, contno",
                InputHelper.like(name), name);
        if (!similar.isEmpty()) {
            System.out.println("\nThese existing registrations have a SIMILAR name. Please review them:");
            InputHelper.printRows(similar);
            System.out.println("Shared contact details do not prove two registrations are the same contractor.");
            if (!InputHelper.confirm("Is this a genuinely different contractor? Continue registering")) {
                System.out.println("Registration cancelled.");
                return;
            }
        }

        String contact = InputHelper.getText("Designated contact person (max 100): ", 100, 2);
        String address = InputHelper.getText("Business address (max 180): ", 180, 5);
        String mobile = InputHelper.getOptionalText("Mobile number (optional, max 24, blank = none): ", 24);
        String email = InputHelper.getOptionalText("Email (optional, max 120, blank = none): ", 120);
        LocalDate regdate = InputHelper.getActualDate("Actual registration date");

        // active defaults to 1 and revno to 1 in the table definition.
        DBTalker.update("INSERT INTO contractor (contno, contname, contact, mobile, email, address, regdate) "
                      + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                contno, name, contact, mobile, email, address, regdate);
        System.out.println("\nContractor " + contno + " registered (active, revision 1).");
    }

    // search/select

    private void searchAndSelect() throws SQLException, DBTalker.RuleException {
        System.out.println("\n== Search contractors ==");
        String kw = InputHelper.readLine(
                "Search text (reference, name, contact, address, mobile or email; blank = all): ");
        String act = InputHelper.chooseEnumOrAll("Activation (1 = new assignments allowed, 0 = blocked)", "1", "0");

        DBTalker.Filter f = new DBTalker.Filter();
        if (!kw.isEmpty()) {
            String p = InputHelper.like(kw);
            f.and("(contno LIKE ? OR contname LIKE ? OR contact LIKE ? OR address LIKE ? "
                + "OR mobile LIKE ? OR email LIKE ?)", p, p, p, p, p, p);
        }
        if (act != null) {
            f.and("active = ?", Integer.parseInt(act));
        }
        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT contno AS reference, contname AS name, contact, mobile, email, address, "
              + "regdate, active FROM contractor WHERE 1=1" + f.sql() + " ORDER BY contname, contno", f.params());
        if (rows.isEmpty()) {
            System.out.println("No contractors match your search. Try fewer words or set activation to All.");
            return;
        }
        InputHelper.printRows(rows);
        String contno = InputHelper.pickReference(rows, "reference", "Enter a reference to open it");
        if (contno != null) {
            contractorScreen(contno);
        }
    }

    private void contractorScreen(String contno) throws SQLException, DBTalker.RuleException {
        boolean back = false;
        while (!back) {
            Map<String, Object> c = DBTalker.queryOne("SELECT * FROM contractor WHERE contno = ?", contno);
            if (c == null) {
                System.out.println("This contractor no longer exists.");
                return;
            }
            showContractor(c);
            boolean isActive = DBTalker.num(c, "active") == 1;
            System.out.println("\n1. Edit details");
            System.out.println("2. " + (isActive ? "Deactivate (block new assignments)" : "Reactivate (allow new assignments)"));
            System.out.println("3. Delete (only erroneous registrations with no work orders)");
            System.out.println("4. Back");
            int choice = InputHelper.getInt("Enter your choice: ");
            switch (choice) {
                case 1 -> InputHelper.safely(() -> editContractor(contno));
                case 2 -> InputHelper.safely(() -> toggleActive(contno));
                case 3 -> {
                    final boolean[] deleted = {false};
                    InputHelper.safely(() -> deleted[0] = deleteContractor(contno));
                    if (deleted[0]) {
                        return;
                    }
                }
                case 4 -> back = true;
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private void showContractor(Map<String, Object> c) throws SQLException {
        System.out.println("\n===== CONTRACTOR " + c.get("contno") + " =====");
        InputHelper.printFields(c, "contno", "contname", "contact", "mobile", "email", "address",
                "regdate", "active", "revno");
        System.out.println("\nAssignment history (all work orders, newest first):");
        List<Map<String, Object>> hist = DBTalker.query(
                "SELECT w.workno, w.hazardno, h.roadno AS asset, r.roadname AS asset_name, w.issuedt, "
              + "w.targetdt, w.status, w.finishdt FROM workorder w "
              + "JOIN hazard h ON h.hazardno = w.hazardno JOIN road r ON r.roadno = h.roadno "
              + "WHERE w.contno = ? ORDER BY w.issuedt DESC, w.workno", c.get("contno"));
        if (hist.isEmpty()) {
            System.out.println("  No work orders have been assigned to this contractor.");
        } else {
            InputHelper.printRows(hist);
        }
    }

    // edit

    private void editContractor(String contno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> c = DBTalker.queryOne("SELECT * FROM contractor WHERE contno = ?", contno);
        if (c == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        long loadedRev = DBTalker.num(c, "revno");
        System.out.println("\nEditing " + contno + " (the reference cannot be changed).");
        System.out.println("Press Enter to keep the current value. For optional fields type - to clear.");

        String name = InputHelper.askKeep("Business name", DBTalker.str(c, "contname"), 120, false);
        String contact = InputHelper.askKeep("Contact person", DBTalker.str(c, "contact"), 100, false);
        String address = InputHelper.askKeep("Address", DBTalker.str(c, "address"), 180, false);
        String mobile = InputHelper.askKeep("Mobile", DBTalker.str(c, "mobile"), 24, true);
        String email = InputHelper.askKeep("Email", DBTalker.str(c, "email"), 120, true);
        LocalDate regdate = InputHelper.askKeepDate("Registration date", DBTalker.date(c, "regdate"));
        final LocalDate newReg = regdate;

        DBTalker.transaction(tx -> {
            // Lock the row, then re-validate against the CURRENT database state.
            Map<String, Object> locked = DBTalker.queryOne(tx,
                    "SELECT revno FROM contractor WHERE contno = ? FOR UPDATE", contno);
            if (locked == null || DBTalker.num(locked, "revno") != loadedRev) {
                throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
            }
            if (newReg.isAfter(LocalDate.now())) {
                throw new DBTalker.RuleException("The registration date cannot be in the future.");
            }
            Map<String, Object> first = DBTalker.queryOne(tx,
                    "SELECT MIN(issuedt) AS firstissue FROM workorder WHERE contno = ?", contno);
            LocalDate firstIssue = first == null ? null : DBTalker.date(first, "firstissue");
            if (firstIssue != null && newReg.isAfter(firstIssue)) {
                throw new DBTalker.RuleException("The registration date cannot be later than the earliest work order "
                        + "issue date (" + firstIssue + ") of this contractor.");
            }
            DBTalker.updateVersioned(tx,
                    "UPDATE contractor SET contname = ?, contact = ?, mobile = ?, email = ?, address = ?, "
                  + "regdate = ? WHERE contno = ? AND revno = ?",
                    name, contact, mobile, email, address, newReg, contno, loadedRev);
        });
        System.out.println("Contractor updated. (Earlier work orders still point to this same contractor reference.)");
    }

    private void toggleActive(String contno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> c = DBTalker.queryOne("SELECT active, revno FROM contractor WHERE contno = ?", contno);
        if (c == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        int now = (int) DBTalker.num(c, "active");
        int next = now == 1 ? 0 : 1;
        if (next == 0) {
            System.out.println("Deactivating blocks NEW assignments only. Existing work orders are NOT cancelled.");
        }
        if (!InputHelper.confirm("Set activation of " + contno + " from " + now + " to " + next)) {
            System.out.println("Cancelled.");
            return;
        }
        DBTalker.transaction(tx -> DBTalker.updateVersioned(tx,
                "UPDATE contractor SET active = ? WHERE contno = ? AND revno = ?",
                next, contno, DBTalker.num(c, "revno")));
        System.out.println("Activation is now " + next + ".");
    }

    // delete

    /** Returns true if the contractor was deleted. */
    private boolean deleteContractor(String contno) throws SQLException, DBTalker.RuleException {
        Map<String, Object> c = DBTalker.queryOne("SELECT revno FROM contractor WHERE contno = ?", contno);
        if (c == null) {
            throw new DBTalker.RuleException(DBTalker.STALE_MESSAGE);
        }
        long orders = DBTalker.count("SELECT COUNT(*) FROM workorder WHERE contno = ?", contno);
        if (orders > 0) {
            System.out.println("Cannot delete: this contractor has " + orders + " work order(s). "
                    + "Referenced contractors stay in the register (you may deactivate instead).");
            return false;
        }
        if (!InputHelper.confirmByTyping("Delete the ERRONEOUS registration " + contno + " permanently", contno)) {
            System.out.println("Deletion cancelled.");
            return false;
        }
        final long rev = DBTalker.num(c, "revno");
        DBTalker.transaction(tx -> {
            DBTalker.queryOne(tx, "SELECT contno FROM contractor WHERE contno = ? FOR UPDATE", contno);
            if (DBTalker.count(tx, "SELECT COUNT(*) FROM workorder WHERE contno = ?", contno) > 0) {
                throw new DBTalker.RuleException("A work order was just assigned to this contractor; it cannot be deleted.");
            }
            DBTalker.updateVersioned(tx, "DELETE FROM contractor WHERE contno = ? AND revno = ?", contno, rev);
        });
        System.out.println("Contractor " + contno + " deleted.");
        return true;
    }

    // report 1

    private void report1() throws SQLException {
        System.out.println("\n== Report 1: Contractor Assignment Participation (Member 1) ==");
        LocalDate start = InputHelper.getDate("Start date (inclusive)");
        LocalDate end = InputHelper.getDate("End date (inclusive)");
        if (start.isAfter(end)) {
            System.out.println("The start date must not be later than the end date.");
            return;
        }
        String ref = InputHelper.readLine("Contractor reference filter (blank = all): ");
        String name = InputHelper.readLine("Contractor name search (blank = all): ");
        String act = InputHelper.chooseEnumOrAll("Activation (1 = active, 0 = inactive)", "1", "0");
        int min = InputHelper.getNonNegInt("Minimum assignment count");

        // ON-clause params first, then WHERE, then HAVING (order matters for the ? placeholders).
        List<Object> params = new ArrayList<>();
        params.add(start);
        params.add(end);
        DBTalker.Filter f = new DBTalker.Filter();
        f.and("c.regdate <= ?", end);
        if (!ref.isEmpty()) {
            f.and("c.contno = ?", ref);
        }
        if (!name.isEmpty()) {
            f.and("c.contname LIKE ?", InputHelper.like(name));
        }
        if (act != null) {
            f.and("c.active = ?", Integer.parseInt(act));
        }
        params.addAll(f.params());
        params.add(min);

        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT c.contno AS contractor_ref, c.contname AS current_name, c.active AS activation, "
              + "COUNT(w.workno) AS assignments, COUNT(DISTINCT h.roadno) AS distinct_assets "
              + "FROM contractor c "
              + "LEFT JOIN workorder w ON w.contno = c.contno AND w.issuedt BETWEEN ? AND ? "
              + "LEFT JOIN hazard h ON h.hazardno = w.hazardno "
              + "WHERE 1=1" + f.sql()
              + " GROUP BY c.contno, c.contname, c.active "
              + "HAVING COUNT(w.workno) >= ? "
              + "ORDER BY assignments DESC, c.contno", params);

        System.out.println("\nREPORT 1: Contractor Assignment Participation   (Responsible member: Member 1)");
        System.out.println("Period (inclusive): " + start + " to " + end + "   Date basis: work-order issue date");
        System.out.println("Filters: contractor ref=" + (ref.isEmpty() ? "All" : ref)
                + ", name=" + (name.isEmpty() ? "All" : "\"" + name + "\"")
                + ", activation=" + (act == null ? "All" : act)
                + "   Minimum assignments: " + min);
        System.out.println("All order states count (including Cancelled); this measures assignment activity, "
                + "not completed repairs.");
        System.out.println("Names/activation are CURRENT values, not reconstructed as of the period end.\n");
        if (rows.isEmpty()) {
            System.out.println("No contractors match these conditions. A result of zero does not prove a contractor "
                    + "never worked outside the selected dates.");
        } else {
            InputHelper.printRows(rows);
        }
    }
}
