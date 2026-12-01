import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

public class WorkLogManagement {
    private final BiPredicate<String, Integer> closedLogCorrectionAllowed;

    private static final String[] ACTIVITIES = {
        "Preparation", "Repair", "Clearing", "Inspection", "Other"
    };

    public WorkLogManagement() {
        this((workno, sequence) -> false);
    }

    // The surrounding application supplies a trusted authorization check.
    // The ordinary menu constructor does not permit closed-order corrections.
    public WorkLogManagement(BiPredicate<String, Integer> closedLogCorrectionAllowed) {
        this.closedLogCorrectionAllowed = java.util.Objects.requireNonNull(closedLogCorrectionAllowed);
    }

    public void run() {
        boolean back = false;

        while (!back) {
            System.out.println("\n=== WORK-LOG MANAGEMENT ===");
            System.out.println("1. View eligible work orders");
            System.out.println("2. Add work log");
            System.out.println("3. Search and view work logs");
            System.out.println("4. Update work log");
            System.out.println("5. Delete erroneous work log");
            System.out.println("6. Recorded Maintenance Work by Contractor report");
            System.out.println("7. Back to main menu");

            int choice = readInt("Enter your choice: ", 1, 7);

            switch (choice) {
                case 1 -> showEligibleOrders();
                case 2 -> addWorkLog();
                case 3 -> searchWorkLogs();
                case 4 -> updateWorkLog();
                case 5 -> deleteWorkLog();
                case 6 -> showMaintenanceReport();
                case 7 -> back = true;
            }
        }
    }

    public void showEligibleOrders() {
        String sql = """
                SELECT w.workno, c.contname, h.hazardno,
                       h.details, r.roadname, w.issuedt,
                       w.targetdt, w.status
                FROM workorder w
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE w.status IN ('Assigned', 'InProgress')
                ORDER BY w.workno
                """;

        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet results = statement.executeQuery()
        ) {
            boolean found = false;
            System.out.println("\n=== ELIGIBLE WORK ORDERS ===");

            while (results.next()) {
                found = true;
                System.out.println("\nWork order: " + results.getString("workno"));
                System.out.println("Contractor: " + results.getString("contname"));
                System.out.println("Hazard: " + results.getString("hazardno"));
                System.out.println("Problem: " + results.getString("details"));
                System.out.println("Asset: " + results.getString("roadname"));
                System.out.println("Issue date: " + results.getDate("issuedt"));
                System.out.println("Target date: " + results.getDate("targetdt"));
                System.out.println("Status: " + results.getString("status"));
            }

            if (!found) {
                System.out.println("No Assigned or InProgress work orders are available.");
            }
        } catch (SQLException e) {
            System.out.println("Could not load work orders: " + e.getMessage());
        }
    }

    private void addWorkLog() {
        showEligibleOrders();
        String workno = readText("\nWork-order reference (0 to go back): ", 16);

        if (workno.equals("0")) {
            return;
        }

        LocalDate issueDate = loadEligibleOrder(workno);
        if (issueDate == null) {
            return;
        }

        LocalDate logDate = readSessionDate(issueDate);
        showActivities(false);
        String activity = ACTIVITIES[readInt("Activity: ", 1, 5) - 1];
        int workers = readInt("Number of workers: ", 1, 65535);
        BigDecimal hours = readHours();
        String notes = readText("Session notes (explain Other if selected): ", 255);

        System.out.println("\n=== REVIEW WORK SESSION ===");
        System.out.println("Work order: " + workno);
        System.out.println("Session date: " + logDate);
        System.out.println("Activity: " + activity);
        System.out.println("Workers: " + workers);
        System.out.println("Session hours: " + hours);
        System.out.println("Person-hours: " + hours.multiply(BigDecimal.valueOf(workers)));
        System.out.println("Notes: " + notes);
        System.out.println("Record each actual session once. Split entries if staffing changes.");

        String confirmation = readText("Save? (Y/N): ", 1);
        if (!confirmation.equalsIgnoreCase("Y")) {
            System.out.println("Not saved.");
            return;
        }

        saveWorkLog(workno, logDate, activity, workers, hours, notes);
    }

    private LocalDate loadEligibleOrder(String workno) {
        String sql = """
                SELECT w.issuedt, w.status, w.scope,
                       c.contname, h.details, r.roadname, w.targetdt
                FROM workorder w
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE w.workno = ?
                """;

        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)
        ) {
            statement.setString(1, workno);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    System.out.println("Work order not found.");
                    return null;
                }

                String status = result.getString("status");
                if (!isEligible(status)) {
                    System.out.println("This order is " + status + ". New work logs are not allowed.");
                    return null;
                }

                System.out.println("\nSelected order: " + workno);
                System.out.println("Contractor: " + result.getString("contname"));
                System.out.println("Asset: " + result.getString("roadname"));
                System.out.println("Problem: " + result.getString("details"));
                System.out.println("Scope: " + result.getString("scope"));
                System.out.println("Issue date: " + result.getDate("issuedt"));
                System.out.println("Target date: " + result.getDate("targetdt"));
                System.out.println("Status: " + status);
                return result.getDate("issuedt").toLocalDate();
            }
        } catch (SQLException e) {
            System.out.println("Could not load selected order: " + e.getMessage());
            return null;
        }
    }

    private void saveWorkLog(String workno, LocalDate logDate, String activity,
                             int workers, BigDecimal hours, String notes) {
        try (Connection connection = DBTalker.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int lastSequence;
                // All work-log writers must lock the parent before saving.
                String lockSql = """
                        SELECT status, issuedt, finishdt, verifyby, lastlogseq
                        FROM workorder WHERE workno = ? FOR UPDATE
                        """;

                try (PreparedStatement statement = connection.prepareStatement(lockSql)) {
                    statement.setString(1, workno);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("The work order no longer exists.");
                        }
                        if (!isEligible(result.getString("status"))) {
                            throw new SQLException("The order is no longer eligible. Reload it.");
                        }
                        LocalDate issueDate = result.getDate("issuedt").toLocalDate();
                        if (logDate.isBefore(issueDate) || logDate.isAfter(LocalDate.now())) {
                            throw new SQLException("Session date must be on or after issue and cannot be in the future.");
                        }
                        if (result.getDate("finishdt") != null || result.getString("verifyby") != null) {
                            throw new SQLException("The order has unexpected completion information. Have it corrected first.");
                        }
                        lastSequence = result.getInt("lastlogseq");
                    }
                }

                // The persistent counter survives deletion of any/all logs.
                int nextSequence = lastSequence + 1;
                if (nextSequence > 65535) {
                    throw new SQLException("No more sequence numbers fit this order.");
                }

                String insertSql = """
                        INSERT INTO worklog
                            (workno, logseq, logdate, activity, workers, hours, notes)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
                    statement.setString(1, workno);
                    statement.setInt(2, nextSequence);
                    statement.setDate(3, java.sql.Date.valueOf(logDate));
                    statement.setString(4, activity);
                    statement.setInt(5, workers);
                    statement.setBigDecimal(6, hours);
                    statement.setString(7, notes);
                    statement.executeUpdate();
                }

                // The existing database trigger increments revno.
                String updateSql = """
                        UPDATE workorder
                        SET lastlogseq = ?, status = 'InProgress'
                        WHERE workno = ? AND lastlogseq = ?
                        """;
                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setInt(1, nextSequence);
                    statement.setString(2, workno);
                    statement.setInt(3, lastSequence);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Sequence allocation changed. Reload the order.");
                    }
                }

                connection.commit();
                System.out.println("Saved work log: " + workno + " / " + nextSequence);
            } catch (SQLException e) {
                connection.rollback();
                System.out.println("Work log was not saved: " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Database operation failed: " + e.getMessage());
        }
    }

    private void searchWorkLogs() {
        System.out.println("\n=== SEARCH WORK LOGS ===");
        System.out.println("Press Enter to leave a filter unrestricted.");
        System.out.println("For reference filters, enter ? to list existing records.");
        System.out.println("All supplied filters must match the same session.");

        String workno = readOptionalReference("Work-order reference", 16, """
                SELECT w.workno AS ref,
                       CONCAT(c.contname, ' | ', r.roadname, ' | ', w.status) AS description
                FROM workorder w
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                ORDER BY w.workno
                """);
        Integer sequence = readOptionalSequence();
        String contno = readOptionalReference("Contractor reference", 12, """
                SELECT contno AS ref, contname AS description
                FROM contractor ORDER BY contno
                """);
        String roadno = readOptionalReference("Asset reference", 12, """
                SELECT roadno AS ref,
                       CONCAT(roadname, ' | ', assetype) AS description
                FROM road ORDER BY roadno
                """);

        showActivities(true);
        int activityChoice = readInt("Activity: ", 0, 5);
        String activity = activityChoice == 0 ? "" : ACTIVITIES[activityChoice - 1];

        LocalDate startDate;
        LocalDate endDate;
        while (true) {
            startDate = readOptionalDate("Session date from (YYYY-MM-DD, Enter = no lower bound): ");
            endDate = readOptionalDate("Session date through (YYYY-MM-DD, Enter = no upper bound): ");
            if (startDate == null || endDate == null || !startDate.isAfter(endDate)) {
                break;
            }
            System.out.println("Start date cannot be after end date. Enter the dates again.");
        }

        StringBuilder sql = new StringBuilder("""
                SELECT l.workno, l.logseq, l.logdate, l.activity,
                       c.contno, c.contname, r.roadno, r.roadname
                FROM worklog l
                JOIN workorder w ON l.workno = w.workno
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        addFilter(sql, parameters, "l.workno = ?", workno.isEmpty() ? null : workno);
        addFilter(sql, parameters, "l.logseq = ?", sequence);
        addFilter(sql, parameters, "c.contno = ?", contno.isEmpty() ? null : contno);
        addFilter(sql, parameters, "r.roadno = ?", roadno.isEmpty() ? null : roadno);
        addFilter(sql, parameters, "l.activity = ?", activity.isEmpty() ? null : activity);
        addFilter(sql, parameters, "l.logdate >= ?",
                startDate == null ? null : java.sql.Date.valueOf(startDate));
        addFilter(sql, parameters, "l.logdate <= ?",
                endDate == null ? null : java.sql.Date.valueOf(endDate));
        sql.append(" ORDER BY l.logdate DESC, l.workno, l.logseq");

        List<WorkLogKey> matches = new ArrayList<>();
        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql.toString())
        ) {
            for (int i = 0; i < parameters.size(); i++) {
                statement.setObject(i + 1, parameters.get(i));
            }
            try (ResultSet results = statement.executeQuery()) {
                System.out.println("\n=== MATCHING SESSIONS ===");
                while (results.next()) {
                    matches.add(new WorkLogKey(results.getString("workno"), results.getInt("logseq")));
                    System.out.printf("%d. %s / %d | %s | %s%n",
                            matches.size(), results.getString("workno"), results.getInt("logseq"),
                            results.getDate("logdate"), results.getString("activity"));
                    System.out.println("   Contractor: " + results.getString("contno")
                            + " - " + results.getString("contname"));
                    System.out.println("   Asset: " + results.getString("roadno")
                            + " - " + results.getString("roadname"));
                }
            }
        } catch (SQLException e) {
            System.out.println("Could not search work logs: " + e.getMessage());
            return;
        }

        if (matches.isEmpty()) {
            System.out.println("No saved work logs match these filters.");
            return;
        }

        // The row number selects a result; it is not the saved log sequence.
        while (true) {
            int selection = readInt("\nSelect a result number (0 to go back): ", 0, matches.size());
            if (selection == 0) {
                return;
            }
            WorkLogKey selected = matches.get(selection - 1);
            showWorkLogDetails(selected.workno, selected.sequence);
        }
    }

    private void showWorkLogDetails(String workno, int sequence) {
        String sql = """
                SELECT l.workno, l.logseq, l.logdate, l.activity,
                       l.workers, l.hours, l.notes, l.revno,
                       w.status AS orderstatus, w.issuedt, w.targetdt, w.scope,
                       c.contno, c.contname, h.hazardno, h.details,
                       r.roadno, r.roadname
                FROM worklog l
                JOIN workorder w ON l.workno = w.workno
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE l.workno = ? AND l.logseq = ?
                """;
        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)
        ) {
            statement.setString(1, workno);
            statement.setInt(2, sequence);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    System.out.println("This session is no longer available. Search again for current results.");
                    return;
                }
                BigDecimal hours = result.getBigDecimal("hours");
                int workers = result.getInt("workers");

                System.out.println("\n=== SAVED WORK LOG ===");
                System.out.println("Work order: " + result.getString("workno"));
                System.out.println("Sequence: " + result.getInt("logseq"));
                System.out.println("Session date: " + result.getDate("logdate"));
                System.out.println("Activity: " + result.getString("activity"));
                System.out.println("Workers: " + workers);
                System.out.println("Session hours: " + hours);
                System.out.println("Person-hours: " + hours.multiply(BigDecimal.valueOf(workers)));
                System.out.println("Notes: " + result.getString("notes"));
                System.out.println("Log revision: " + result.getInt("revno"));
                System.out.println("\nAssignment details:");
                System.out.println("Status: " + result.getString("orderstatus"));
                System.out.println("Issue date: " + result.getDate("issuedt"));
                System.out.println("Target date: " + result.getDate("targetdt"));
                System.out.println("Scope: " + result.getString("scope"));
                System.out.println("Contractor: " + result.getString("contno")
                        + " - " + result.getString("contname"));
                System.out.println("Hazard: " + result.getString("hazardno"));
                System.out.println("Problem: " + result.getString("details"));
                System.out.println("Asset: " + result.getString("roadno")
                        + " - " + result.getString("roadname"));
            }
        } catch (SQLException e) {
            System.out.println("Could not load the selected session: " + e.getMessage());
        }
    }

    private void updateWorkLog() {
        System.out.println("\n=== UPDATE WORK LOG ===");
        System.out.println("Use Search and view work logs to find a session's order and sequence.");
        String workno = readText("Work-order reference (0 to go back): ", 16);
        if (workno.equals("0")) {
            return;
        }
        int sequence = readInt("Log sequence: ", 1, 65535);
        EditableLog loaded = loadLogForEdit(workno, sequence);
        if (loaded == null) {
            return;
        }
        if (!canCorrectLog(loaded.status, workno, sequence)) {
            System.out.println("This order is " + loaded.status
                    + ". Corrections require authorization from the surrounding application.");
            return;
        }

        System.out.println("\nEditing: " + workno + " / " + sequence);
        System.out.println("Order status: " + loaded.status);
        System.out.println("Loaded log revision: " + loaded.revision);
        System.out.println("Work-order reference and sequence cannot be changed.");
        System.out.println("Press Enter at a field to keep its saved value.");
        LocalDate logDate = readEditedDate(loaded);
        showActivities(false);
        System.out.println("0. Keep saved activity");
        System.out.println("Saved activity: " + loaded.activity);
        int activityChoice = readInt("Activity: ", 0, 5);
        String activity = activityChoice == 0 ? loaded.activity : ACTIVITIES[activityChoice - 1];
        int workers = readEditedWorkers(loaded.workers);
        BigDecimal hours = readEditedHours(loaded.hours);
        String notes = readEditedNotes(loaded.notes);

        if (logDate.equals(loaded.logDate) && activity.equals(loaded.activity)
                && workers == loaded.workers && hours.compareTo(loaded.hours) == 0
                && notes.equals(loaded.notes)) {
            System.out.println("No values changed. Nothing was saved.");
            return;
        }

        System.out.println("\n=== REVIEW CORRECTION ===");
        System.out.println("Work log: " + workno + " / " + sequence);
        System.out.println("Session date: " + loaded.logDate + " -> " + logDate);
        System.out.println("Activity: " + loaded.activity + " -> " + activity);
        System.out.println("Workers: " + loaded.workers + " -> " + workers);
        System.out.println("Session hours: " + loaded.hours + " -> " + hours);
        System.out.println("Person-hours: " + hours.multiply(BigDecimal.valueOf(workers)));
        System.out.println("Notes: " + notes);
        if (!readConfirmation("Save correction? (Y/N): ")) {
            System.out.println("Not saved.");
            return;
        }
        saveLogCorrection(loaded, logDate, activity, workers, hours, notes);
    }

    private EditableLog loadLogForEdit(String workno, int sequence) {
        String sql = """
                SELECT l.logdate, l.activity, l.workers, l.hours, l.notes,
                       l.revno AS logrevision, w.revno AS orderrevision,
                       w.status, w.issuedt, w.finishdt, h.closedt
                FROM worklog l
                JOIN workorder w ON l.workno = w.workno
                JOIN hazard h ON w.hazardno = h.hazardno
                WHERE l.workno = ? AND l.logseq = ?
                """;
        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)
        ) {
            statement.setString(1, workno);
            statement.setInt(2, sequence);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    System.out.println("Work log not found.");
                    return null;
                }
                return new EditableLog(workno, sequence, result);
            }
        } catch (SQLException e) {
            System.out.println("Could not load work log for editing: " + e.getMessage());
            return null;
        }
    }

    private void saveLogCorrection(EditableLog loaded, LocalDate logDate, String activity,
                                    int workers, BigDecimal hours, String notes) {
        try (Connection connection = DBTalker.getConnection()) {
            connection.setAutoCommit(false);
            try {
                // Coordinate with assignment completion/cancellation and log saves.
                String parentSql = """
                        SELECT status, issuedt, finishdt, verifyby, hazardno, revno
                        FROM workorder WHERE workno = ? FOR UPDATE
                        """;
                String hazardno;
                LocalDate issueDate;
                LocalDate finishDate;
                try (PreparedStatement statement = connection.prepareStatement(parentSql)) {
                    statement.setString(1, loaded.workno);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("The work order no longer exists. Reload the record.");
                        }
                        if (result.getLong("revno") != loaded.orderRevision) {
                            throw new SQLException("The assignment changed while you were editing. Reload the record.");
                        }
                        String status = result.getString("status");
                        if (!canCorrectLog(status, loaded.workno, loaded.sequence)) {
                            throw new SQLException("The current order state requires authorized correction. Reload the record.");
                        }
                        issueDate = result.getDate("issuedt").toLocalDate();
                        finishDate = nullableDate(result, "finishdt");
                        String verifier = result.getString("verifyby");
                        if (status.equals("Completed") && (finishDate == null
                                || verifier == null || verifier.isBlank())) {
                            throw new SQLException("Completed order has incomplete verification. Correct the assignment first.");
                        }
                        if (!status.equals("Completed") && (finishDate != null || verifier != null)) {
                            throw new SQLException("The order has inconsistent completion information. Correct the assignment first.");
                        }
                        hazardno = result.getString("hazardno");
                    }
                }

                LocalDate closureDate;
                String hazardSql = "SELECT closedt FROM hazard WHERE hazardno = ? FOR UPDATE";
                try (PreparedStatement statement = connection.prepareStatement(hazardSql)) {
                    statement.setString(1, hazardno);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("The related hazard no longer exists.");
                        }
                        closureDate = nullableDate(result, "closedt");
                    }
                }

                String dateError = correctionDateError(logDate, issueDate, finishDate, closureDate);
                if (dateError != null) {
                    throw new SQLException(dateError);
                }

                // Identifiers are only WHERE conditions, never editable columns.
                // The existing trigger increments revno on a successful update.
                String updateSql = """
                        UPDATE worklog
                        SET logdate = ?, activity = ?, workers = ?, hours = ?, notes = ?
                        WHERE workno = ? AND logseq = ? AND revno = ?
                        """;
                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setDate(1, java.sql.Date.valueOf(logDate));
                    statement.setString(2, activity);
                    statement.setInt(3, workers);
                    statement.setBigDecimal(4, hours);
                    statement.setString(5, notes);
                    statement.setString(6, loaded.workno);
                    statement.setInt(7, loaded.sequence);
                    statement.setLong(8, loaded.revision);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("The log changed or was removed while you were editing. Reload it; your edit was not saved.");
                    }
                }
                connection.commit();
                System.out.println("Updated work log: " + loaded.workno + " / " + loaded.sequence);
                System.out.println("Use Search and view work logs to see its current revision.");
            } catch (SQLException e) {
                connection.rollback();
                System.out.println("Correction was not saved: " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Database operation failed: " + e.getMessage());
        }
    }

    private void deleteWorkLog() {
        System.out.println("\n=== DELETE ERRONEOUS WORK LOG ===");
        System.out.println("Only erroneous entries may be deleted. Preserve records of valid work.");
        System.out.println("Use Search and view work logs to find the order reference and sequence.");
        String workno = readText("Work-order reference (0 to go back): ", 16);
        if (workno.equals("0")) {
            return;
        }
        int sequence = readInt("Log sequence: ", 1, 65535);
        EditableLog loaded = loadLogForEdit(workno, sequence);
        if (loaded == null) {
            return;
        }
        if (!canCorrectLog(loaded.status, workno, sequence)) {
            System.out.println("This order is " + loaded.status
                    + ". Deletion requires authorization from the surrounding application.");
            return;
        }

        System.out.println("\nSelected work log: " + workno + " / " + sequence);
        System.out.println("Order status: " + loaded.status);
        System.out.println("Session date: " + loaded.logDate);
        System.out.println("Activity: " + loaded.activity);
        System.out.println("Workers: " + loaded.workers);
        System.out.println("Session hours: " + loaded.hours);
        System.out.println("Notes: " + loaded.notes);
        System.out.println("Loaded log revision: " + loaded.revision);
        System.out.println("If this is the final log of an InProgress order, the order returns to Assigned.");
        if (!readConfirmation("Confirm this is an erroneous entry and delete it? (Y/N): ")) {
            System.out.println("Not deleted.");
            return;
        }
        saveLogDeletion(loaded);
    }

    private void saveLogDeletion(EditableLog loaded) {
        try (Connection connection = DBTalker.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String status;
                int lastSequence;
                // Use the same parent-first lock order as creation and correction.
                String parentSql = """
                        SELECT status, finishdt, verifyby, revno, lastlogseq
                        FROM workorder WHERE workno = ? FOR UPDATE
                        """;
                try (PreparedStatement statement = connection.prepareStatement(parentSql)) {
                    statement.setString(1, loaded.workno);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("The assignment no longer exists. Reload the record.");
                        }
                        if (result.getLong("revno") != loaded.orderRevision) {
                            throw new SQLException("The assignment changed while you were reviewing. Reload the record.");
                        }
                        status = result.getString("status");
                        if (!canCorrectLog(status, loaded.workno, loaded.sequence)) {
                            throw new SQLException("The current order state requires authorized deletion. Reload the record.");
                        }
                        LocalDate finishDate = nullableDate(result, "finishdt");
                        String verifier = result.getString("verifyby");
                        if (status.equals("Completed") && (finishDate == null
                                || verifier == null || verifier.isBlank())) {
                            throw new SQLException("Completed order has incomplete verification. Correct the assignment first.");
                        }
                        if (!status.equals("Completed") && (finishDate != null || verifier != null)) {
                            throw new SQLException("The assignment has completion information. Correct it before deleting a log.");
                        }
                        lastSequence = result.getInt("lastlogseq");
                    }
                }

                String deleteSql = """
                        DELETE FROM worklog
                        WHERE workno = ? AND logseq = ? AND revno = ?
                        """;
                try (PreparedStatement statement = connection.prepareStatement(deleteSql)) {
                    statement.setString(1, loaded.workno);
                    statement.setInt(2, loaded.sequence);
                    statement.setLong(3, loaded.revision);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("The log changed or was already removed. Reload it; nothing was deleted.");
                    }
                }

                long remaining;
                String countSql = "SELECT COUNT(*) AS remaining FROM worklog WHERE workno = ?";
                try (PreparedStatement statement = connection.prepareStatement(countSql)) {
                    statement.setString(1, loaded.workno);
                    try (ResultSet result = statement.executeQuery()) {
                        result.next();
                        remaining = result.getLong("remaining");
                    }
                }
                if (status.equals("Completed") && remaining == 0) {
                    throw new SQLException("The final log of a Completed order must remain as completion evidence. Use an authorized correction instead.");
                }

                String newStatus = status.equals("InProgress") && remaining == 0
                        ? "Assigned" : status;
                // Preserve the counter even if an old external writer inserted
                // a higher sequence without advancing it. Never decrease it.
                int preservedSequence = Math.max(lastSequence, loaded.sequence);
                String updateSql = """
                        UPDATE workorder SET status = ?, lastlogseq = ?
                        WHERE workno = ? AND revno = ?
                        """;
                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setString(1, newStatus);
                    statement.setInt(2, preservedSequence);
                    statement.setString(3, loaded.workno);
                    statement.setLong(4, loaded.orderRevision);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("The assignment changed. Reload it; the deletion was rolled back.");
                    }
                }
                connection.commit();
                System.out.println("Deleted erroneous work log: " + loaded.workno + " / " + loaded.sequence);
                if (!newStatus.equals(status)) {
                    System.out.println("No work logs remain. The assignment returned to Assigned.");
                }
                System.out.println("Its sequence number remains reserved and will not be reused.");
            } catch (SQLException e) {
                connection.rollback();
                System.out.println("Deletion was not saved: " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Database operation failed: " + e.getMessage());
        }
    }

    private boolean canCorrectLog(String status, String workno, int sequence) {
        if (isEligible(status)) {
            return true;
        }
        return (status.equals("Completed") || status.equals("Cancelled"))
                && closedLogCorrectionAllowed.test(workno, sequence);
    }

    private static class EditableLog {
        final String workno;
        final int sequence;
        final LocalDate logDate;
        final String activity;
        final int workers;
        final BigDecimal hours;
        final String notes;
        final long revision;
        final long orderRevision;
        final String status;
        final LocalDate issueDate;
        final LocalDate finishDate;
        final LocalDate closureDate;

        EditableLog(String workno, int sequence, ResultSet result) throws SQLException {
            this.workno = workno;
            this.sequence = sequence;
            logDate = result.getDate("logdate").toLocalDate();
            activity = result.getString("activity");
            workers = result.getInt("workers");
            hours = result.getBigDecimal("hours");
            notes = result.getString("notes");
            revision = result.getLong("logrevision");
            orderRevision = result.getLong("orderrevision");
            status = result.getString("status");
            issueDate = result.getDate("issuedt").toLocalDate();
            finishDate = nullableDate(result, "finishdt");
            closureDate = nullableDate(result, "closedt");
        }
    }

    private static LocalDate nullableDate(ResultSet result, String column) throws SQLException {
        java.sql.Date date = result.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    private String correctionDateError(LocalDate date, LocalDate issueDate,
                                        LocalDate finishDate, LocalDate closureDate) {
        if (date.isBefore(issueDate)) {
            return "Session date cannot precede the assignment's issue date.";
        }
        if (date.isAfter(LocalDate.now())) {
            return "Session date cannot be in the future.";
        }
        if (finishDate != null && date.isAfter(finishDate)) {
            return "Session date cannot follow verified assignment completion.";
        }
        if (closureDate != null && date.isAfter(closureDate)) {
            return "Session date cannot follow the hazard's closure date.";
        }
        return null;
    }

    private LocalDate readEditedDate(EditableLog loaded) {
        while (true) {
            System.out.print("Session date [" + loaded.logDate + "]: ");
            String input = InputHelper.readLine("");
            try {
                LocalDate value = input.isEmpty() ? loaded.logDate : LocalDate.parse(input);
                String error = correctionDateError(value, loaded.issueDate,
                        loaded.finishDate, loaded.closureDate);
                if (error == null) {
                    return value;
                }
                System.out.println(error);
            } catch (DateTimeParseException e) {
                System.out.println("Enter a valid date in YYYY-MM-DD format, or Enter to keep the saved date.");
            }
        }
    }

    private int readEditedWorkers(int saved) {
        while (true) {
            System.out.print("Workers [" + saved + "]: ");
            String input = InputHelper.readLine("");
            if (input.isEmpty()) {
                return saved;
            }
            try {
                int value = Integer.parseInt(input);
                if (value >= 1 && value <= 65535) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // Re-prompt with the valid range.
            }
            System.out.println("Enter a whole number from 1 to 65535, or Enter to keep the saved count.");
        }
    }

    private BigDecimal readEditedHours(BigDecimal saved) {
        while (true) {
            System.out.print("Session hours [" + saved + "]: ");
            String input = InputHelper.readLine("");
            if (input.isEmpty()) {
                return saved;
            }
            try {
                BigDecimal value = new BigDecimal(input);
                if (value.signum() > 0 && value.compareTo(new BigDecimal("999999.99")) <= 0) {
                    return value.setScale(2, java.math.RoundingMode.UNNECESSARY);
                }
            } catch (NumberFormatException | ArithmeticException e) {
                // Reject invalid precision instead of rounding the correction.
            }
            System.out.println("Enter positive hours with at most two decimal places, or Enter to keep the saved duration.");
        }
    }

    private String readEditedNotes(String saved) {
        System.out.println("Saved notes: " + saved);
        while (true) {
            System.out.print("New notes (explain Other if selected; Enter = keep): ");
            String input = InputHelper.readLine("");
            if (input.isEmpty()) {
                return saved;
            }
            if (input.length() <= 255) {
                return input;
            }
            System.out.println("Enter at most 255 characters.");
        }
    }

    private boolean readConfirmation(String prompt) {
        while (true) {
            String value = readText(prompt, 1);
            if (value.equalsIgnoreCase("Y")) {
                return true;
            }
            if (value.equalsIgnoreCase("N")) {
                return false;
            }
            System.out.println("Choose Y or N.");
        }
    }

    private void showMaintenanceReport() {
        System.out.println("\n=== REPORT 4: RECORDED MAINTENANCE WORK BY CONTRACTOR ===");
        LocalDate startDate;
        LocalDate endDate;
        while (true) {
            startDate = readRequiredReportDate("Start session date (YYYY-MM-DD): ");
            endDate = readRequiredReportDate("End session date (YYYY-MM-DD): ");
            if (!startDate.isAfter(endDate)) {
                break;
            }
            System.out.println("Start date cannot be after end date. Enter the dates again.");
        }

        String contno = readOptionalReference("Contractor reference", 12, """
                SELECT contno AS ref, contname AS description
                FROM contractor ORDER BY contno
                """);
        System.out.println("\nPhysical asset type:");
        System.out.println("0. All asset types");
        System.out.println("1. Roadway");
        System.out.println("2. Bridge");
        int typeChoice = readInt("Asset type: ", 0, 2);
        String assetType = "";
        if (typeChoice == 1) {
            assetType = "Roadway";
        } else if (typeChoice == 2) {
            assetType = "Bridge";
        }

        showActivities(true);
        int activityChoice = readInt("Activity: ", 0, 5);
        String activity = activityChoice == 0 ? "" : ACTIVITIES[activityChoice - 1];
        BigDecimal minimumPersonHours = readMinimumPersonHours();

        // Each worklog participates once. Independent bridge checks and
        // assessments must not be joined here: they would multiply sessions.
        StringBuilder sql = new StringBuilder("""
                SELECT c.contno, c.contname,
                       COUNT(*) AS log_count,
                       COUNT(DISTINCT l.workno) AS order_count,
                       COUNT(DISTINCT r.roadno) AS asset_count,
                       SUM(l.hours) AS session_hours,
                       SUM(l.workers * l.hours) AS person_hours
                FROM worklog l
                JOIN workorder w ON l.workno = w.workno
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE l.logdate >= ? AND l.logdate <= ?
                """);
        List<Object> parameters = new ArrayList<>();
        parameters.add(java.sql.Date.valueOf(startDate));
        parameters.add(java.sql.Date.valueOf(endDate));
        addFilter(sql, parameters, "c.contno = ?", contno.isEmpty() ? null : contno);
        addFilter(sql, parameters, "r.assetype = ?", assetType.isEmpty() ? null : assetType);
        addFilter(sql, parameters, "l.activity = ?", activity.isEmpty() ? null : activity);
        sql.append("""
                 GROUP BY c.contno, c.contname
                 HAVING SUM(l.workers * l.hours) >= ?
                 ORDER BY person_hours DESC, c.contno
                """);
        parameters.add(minimumPersonHours);

        System.out.println("\n=== RECORDED MAINTENANCE WORK BY CONTRACTOR ===");
        System.out.println("Responsible member: Member 4");
        System.out.println("Dates: " + startDate + " through " + endDate + " (both included)");
        System.out.println("Date basis: actual work-session date");
        System.out.println("Contractor filter: " + (contno.isEmpty() ? "All contractors" : contno));
        System.out.println("Asset-type filter: " + (assetType.isEmpty() ? "All asset types" : assetType));
        System.out.println("Activity filter: " + (activity.isEmpty() ? "All activities" : activity));
        System.out.println("Minimum total person-hours: " + minimumPersonHours.toPlainString());

        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql.toString())
        ) {
            for (int i = 0; i < parameters.size(); i++) {
                statement.setObject(i + 1, parameters.get(i));
            }
            int groups = 0;
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    groups++;
                    System.out.println("\nContractor: " + results.getString("contno")
                            + " - " + results.getString("contname"));
                    System.out.println("Work-log count: " + results.getLong("log_count"));
                    System.out.println("Distinct work-order count: " + results.getLong("order_count"));
                    System.out.println("Distinct asset count: " + results.getLong("asset_count"));
                    System.out.println("Total session hours: "
                            + results.getBigDecimal("session_hours").toPlainString());
                    System.out.println("Total person-hours: "
                            + results.getBigDecimal("person_hours").toPlainString());
                }
            }
            if (groups == 0) {
                System.out.println("\nNo contractors have qualifying work logs meeting these filters and threshold.");
            }
            System.out.println("\nTotals measure recorded work activity; they are not payment or productivity scores.");
            System.out.println("Current contractor names are shown. Independent bridge checks are excluded.");
        } catch (SQLException e) {
            System.out.println("Could not generate the maintenance report: " + e.getMessage());
        }
    }

    private LocalDate readRequiredReportDate(String prompt) {
        while (true) {
            LocalDate value = readOptionalDate(prompt);
            if (value != null) {
                return value;
            }
            System.out.println("A date is required for this report.");
        }
    }

    private BigDecimal readMinimumPersonHours() {
        return InputHelper.getNonNegDecimal("Minimum total person-hours");
    }

    private static class WorkLogKey {
        final String workno;
        final int sequence;

        WorkLogKey(String workno, int sequence) {
            this.workno = workno;
            this.sequence = sequence;
        }
    }

    private void addFilter(StringBuilder sql, List<Object> parameters,
                           String condition, Object value) {
        if (value != null) {
            sql.append(" AND ").append(condition);
            parameters.add(value);
        }
    }

    private String readOptionalReference(String label, int maxLength, String listingSql) {
        while (true) {
            System.out.print(label + " (Enter = all, ? = list): ");
            String value = InputHelper.readLine("");
            if (value.equals("?")) {
                listReferences(listingSql);
            } else if (value.length() <= maxLength) {
                return value;
            } else {
                System.out.println("Enter at most " + maxLength + " characters.");
            }
        }
    }

    private void listReferences(String sql) {
        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet results = statement.executeQuery()
        ) {
            boolean found = false;
            while (results.next()) {
                found = true;
                System.out.println(results.getString("ref") + " | " + results.getString("description"));
            }
            if (!found) {
                System.out.println("No registered references are available.");
            }
        } catch (SQLException e) {
            System.out.println("Could not list references: " + e.getMessage());
        }
    }

    private Integer readOptionalSequence() {
        while (true) {
            System.out.print("Log sequence (Enter = all): ");
            String input = InputHelper.readLine("");
            if (input.isEmpty()) {
                return null;
            }
            try {
                int value = Integer.parseInt(input);
                if (value >= 1 && value <= 65535) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // Re-prompt with the permitted range.
            }
            System.out.println("Enter a whole number from 1 to 65535, or leave blank.");
        }
    }

    private LocalDate readOptionalDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = InputHelper.readLine("");
            if (input.isEmpty()) {
                return null;
            }
            try {
                return LocalDate.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Enter a valid date in YYYY-MM-DD format, or leave blank.");
            }
        }
    }

    private void showActivities(boolean allowAll) {
        System.out.println("\nChoose the main activity:");
        if (allowAll) {
            System.out.println("0. All activities");
        }
        for (int i = 0; i < ACTIVITIES.length; i++) {
            System.out.println((i + 1) + ". " + ACTIVITIES[i]);
        }
    }

    private boolean isEligible(String status) {
        return status.equals("Assigned") || status.equals("InProgress");
    }

    private String readText(String prompt, int maxLength) {
        return InputHelper.getText(prompt, maxLength);
    }

    private int readInt(String prompt, int minimum, int maximum) {
        return InputHelper.getInt(prompt, minimum, maximum);
    }

    private BigDecimal readHours() {
        return InputHelper.getPositiveDecimal(
                "Session hours (example: 2.50): ", new BigDecimal("999999.99"));
    }

    private LocalDate readSessionDate(LocalDate issueDate) {
        while (true) {
            System.out.print("Session date (YYYY-MM-DD): ");
            try {
                LocalDate value = LocalDate.parse(InputHelper.readLine(""));
                if (!value.isBefore(issueDate) && !value.isAfter(LocalDate.now())) {
                    return value;
                }
            } catch (DateTimeParseException e) {
                // Re-prompt with the required date format.
            }
            System.out.println("Enter a valid date from " + issueDate + " through today.");
        }
    }
}
