import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Pickers: "search, then choose from the list shown" screens that several members' features share.
 * (The case says users must pick existing references from lists, never invent them.)
 */
public class Pickers {

    /** Search assets and pick one. typeFilter = "Roadway", "Bridge" or null for both. Returns roadno or null. */
    public static String pickAsset(String typeFilter) throws SQLException {
        System.out.println("\n-- Select an asset" + (typeFilter == null ? "" : " (" + typeFilter + " only)") + " --");
        String kw = InputHelper.readLine("Search text (reference, name, barangay, landmark; blank = all): ");
        DBTalker.Filter f = new DBTalker.Filter();
        if (!kw.isEmpty()) {
            String p = InputHelper.like(kw);
            f.and("(r.roadno LIKE ? OR r.roadname LIKE ? OR b.brgycode LIKE ? OR b.brgyname LIKE ? OR r.landmark LIKE ?)",
                    p, p, p, p, p);
        }
        if (typeFilter != null) {
            f.and("r.assetype = ?", typeFilter);
        } else {
            String t = InputHelper.chooseEnumOrAll("Asset type", "Roadway", "Bridge");
            if (t != null) {
                f.and("r.assetype = ?", t);
            }
        }
        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT r.roadno AS reference, r.roadname AS name, b.brgyname AS barangay, "
              + "r.landmark, r.assetype AS type FROM road r JOIN barangay b ON b.brgycode = r.brgycode "
              + "WHERE 1=1" + f.sql() + " ORDER BY r.roadname, r.roadno", f.params());
        if (rows.isEmpty()) {
            System.out.println("No assets match. (No match does not mean the asset is free of hazards - "
                    + "it may simply not be registered yet.)");
            return null;
        }
        InputHelper.printRows(rows);
        return InputHelper.pickReference(rows, "reference", "Enter the asset reference to select");
    }

    /** List contractors (optionally only active ones) and pick one. Returns contno or null. */
    public static String pickContractor(boolean activeOnly) throws SQLException {
        System.out.println("\n-- Select a contractor" + (activeOnly ? " (active only)" : "") + " --");
        String kw = InputHelper.readLine("Search text (reference, name, contact; blank = all): ");
        DBTalker.Filter f = new DBTalker.Filter();
        if (!kw.isEmpty()) {
            String p = InputHelper.like(kw);
            f.and("(contno LIKE ? OR contname LIKE ? OR contact LIKE ?)", p, p, p);
        }
        if (activeOnly) {
            f.and("active = 1");
        }
        List<Map<String, Object>> rows = DBTalker.query(
                "SELECT contno AS reference, contname AS name, contact, address, active "
              + "FROM contractor WHERE 1=1" + f.sql() + " ORDER BY contname, contno", f.params());
        if (rows.isEmpty()) {
            System.out.println("No " + (activeOnly ? "active " : "") + "contractors match.");
            return null;
        }
        InputHelper.printRows(rows);
        return InputHelper.pickReference(rows, "reference", "Enter the contractor reference to select");
    }
}
