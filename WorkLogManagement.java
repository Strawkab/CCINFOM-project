import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

public class WorkLogManagement {
    private final Scanner scanner;

    private static final String[] ACTIVITIES = {
        "Preparation", "Repair", "Clearing", "Inspection", "Other"
    };

    public WorkLogManagement(Scanner scanner) {
        this.scanner = scanner;
    }

    public void run() {
        boolean back = false;

        while (!back) {
            System.out.println("\n=== WORK-LOG MANAGEMENT ===");
            System.out.println("1. View eligible work orders");
            System.out.println("2. Add work log");
            System.out.println("3. Back to main menu");

            int choice = readInt("Enter your choice: ", 1, 3);

            switch (choice) {
                case 1 -> showEligibleOrders();
                case 2 -> addWorkLog();
                case 3 -> back = true;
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
            PreparedStatement statement =
                    connection.prepareStatement(sql);
            ResultSet results = statement.executeQuery()
        ) {
            boolean found = false;

            System.out.println("\n=== ELIGIBLE WORK ORDERS ===");

            while (results.next()) {
                found = true;

                System.out.println(
                        "\nWork order: " + results.getString("workno"));
                System.out.println(
                        "Contractor: " + results.getString("contname"));
                System.out.println(
                        "Hazard: " + results.getString("hazardno"));
                System.out.println(
                        "Problem: " + results.getString("details"));
                System.out.println(
                        "Asset: " + results.getString("roadname"));
                System.out.println(
                        "Issue date: " + results.getDate("issuedt"));
                System.out.println(
                        "Target date: " + results.getDate("targetdt"));
                System.out.println(
                        "Status: " + results.getString("status"));
            }

            if (!found) {
                System.out.println(
                        "No Assigned or InProgress work orders are available.");
            }

        } catch (SQLException e) {
            System.out.println(
                    "Could not load work orders: " + e.getMessage());
        }
    }

    private void addWorkLog() {
        showEligibleOrders();

        String workno = readText(
                "\nWork-order reference (0 to go back): ", 16);

        if (workno.equals("0")) {
            return;
        }

        // Check the selected order before asking for session details.
        LocalDate issueDate = loadEligibleOrder(workno);

        if (issueDate == null) {
            return;
        }

        LocalDate logDate = readSessionDate(issueDate);

        System.out.println("\nChoose the main activity:");

        for (int i = 0; i < ACTIVITIES.length; i++) {
            System.out.println((i + 1) + ". " + ACTIVITIES[i]);
        }

        int activityChoice = readInt("Activity: ", 1, 5);
        String activity = ACTIVITIES[activityChoice - 1];

        int workers = readInt("Number of workers: ", 1, 65535);
        BigDecimal hours = readHours();

        String notes = readText(
                "Session notes (explain Other if selected): ", 255);

        System.out.println("\n=== REVIEW WORK SESSION ===");
        System.out.println("Work order: " + workno);
        System.out.println("Session date: " + logDate);
        System.out.println("Activity: " + activity);
        System.out.println("Workers: " + workers);
        System.out.println("Session hours: " + hours);
        System.out.println(
                "Person-hours: " +
                hours.multiply(BigDecimal.valueOf(workers)));
        System.out.println("Notes: " + notes);

        System.out.println(
                "Record each actual session once. Split entries if staffing changes.");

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
                       c.contname, h.details, r.roadname,
                       w.targetdt
                FROM workorder w
                JOIN contractor c ON w.contno = c.contno
                JOIN hazard h ON w.hazardno = h.hazardno
                JOIN road r ON h.roadno = r.roadno
                WHERE w.workno = ?
                """;

        try (
            Connection connection = DBTalker.getConnection();
            PreparedStatement statement =
                    connection.prepareStatement(sql)
        ) {
            statement.setString(1, workno);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    System.out.println("Work order not found.");
                    return null;
                }

                String status = result.getString("status");

                if (!isEligible(status)) {
                    System.out.println(
                            "This order is " + status +
                            ". New work logs are not allowed.");
                    return null;
                }

                System.out.println("\nSelected order: " + workno);
                System.out.println(
                        "Contractor: " + result.getString("contname"));
                System.out.println(
                        "Asset: " + result.getString("roadname"));
                System.out.println(
                        "Problem: " + result.getString("details"));
                System.out.println(
                        "Scope: " + result.getString("scope"));
                System.out.println(
                        "Issue date: " + result.getDate("issuedt"));
                System.out.println(
                        "Target date: " + result.getDate("targetdt"));
                System.out.println("Status: " + status);

                return result.getDate("issuedt").toLocalDate();
            }

        } catch (SQLException e) {
            System.out.println(
                    "Could not load selected order: " + e.getMessage());
            return null;
        }
    }

    private void saveWorkLog(
            String workno, LocalDate logDate, String activity,
            int workers, BigDecimal hours, String notes) {

        try (Connection connection = DBTalker.getConnection()) {
            connection.setAutoCommit(false);

            try {
                // Lock the parent order while checking and saving.
                String lockSql = """
                        SELECT status, issuedt, finishdt, verifyby
                        FROM workorder
                        WHERE workno = ?
                        FOR UPDATE
                        """;

                try (
                    PreparedStatement statement =
                            connection.prepareStatement(lockSql)
                ) {
                    statement.setString(1, workno);

                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException(
                                    "The work order no longer exists.");
                        }

                        if (!isEligible(result.getString("status"))) {
                            throw new SQLException(
                                    "The order is no longer eligible. Reload it.");
                        }

                        LocalDate currentIssueDate =
                                result.getDate("issuedt").toLocalDate();

                        if (logDate.isBefore(currentIssueDate)
                                || logDate.isAfter(LocalDate.now())) {
                            throw new SQLException(
                                    "Session date must be on or after issue " +
                                    "and cannot be in the future.");
                        }

                        if (result.getDate("finishdt") != null
                                || result.getString("verifyby") != null) {
                            throw new SQLException(
                                    "The order has unexpected completion " +
                                    "information. Have it corrected first.");
                        }
                    }
                }

                int nextSequence;

                String sequenceSql = """
                        SELECT COALESCE(MAX(logseq), 0) + 1 AS nextseq
                        FROM worklog
                        WHERE workno = ?
                        """;

                try (
                    PreparedStatement statement =
                            connection.prepareStatement(sequenceSql)
                ) {
                    statement.setString(1, workno);

                    try (ResultSet result = statement.executeQuery()) {
                        result.next();
                        nextSequence = result.getInt("nextseq");
                    }
                }

                if (nextSequence > 65535) {
                    throw new SQLException(
                            "No more sequence numbers fit this order.");
                }

                String insertSql = """
                        INSERT INTO worklog
                            (workno, logseq, logdate, activity,
                             workers, hours, notes)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """;

                try (
                    PreparedStatement statement =
                            connection.prepareStatement(insertSql)
                ) {
                    statement.setString(1, workno);
                    statement.setInt(2, nextSequence);
                    statement.setDate(3, java.sql.Date.valueOf(logDate));
                    statement.setString(4, activity);
                    statement.setInt(5, workers);
                    statement.setBigDecimal(6, hours);
                    statement.setString(7, notes);
                    statement.executeUpdate();
                }

                // The database trigger increments the order's revision.
                String updateSql = """
                        UPDATE workorder
                        SET status = 'InProgress'
                        WHERE workno = ? AND status = 'Assigned'
                        """;

                try (
                    PreparedStatement statement =
                            connection.prepareStatement(updateSql)
                ) {
                    statement.setString(1, workno);
                    statement.executeUpdate();
                }

                connection.commit();

                System.out.println(
                        "Saved work log: " + workno + " / " + nextSequence);

            } catch (SQLException e) {
                connection.rollback();
                System.out.println(
                        "Work log was not saved: " + e.getMessage());
            }

        } catch (SQLException e) {
            System.out.println(
                    "Database operation failed: " + e.getMessage());
        }
    }

    private boolean isEligible(String status) {
        return status.equals("Assigned")
                || status.equals("InProgress");
    }

    private String readText(String prompt, int maxLength) {
        while (true) {
            System.out.print(prompt);
            String value = scanner.nextLine().trim();

            if (!value.isEmpty() && value.length() <= maxLength) {
                return value;
            }

            System.out.println(
                    "Enter 1 to " + maxLength + " characters.");
        }
    }

    private int readInt(String prompt, int minimum, int maximum) {
        while (true) {
            System.out.print(prompt);

            try {
                int value = Integer.parseInt(scanner.nextLine().trim());

                if (value >= minimum && value <= maximum) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // Show the same guidance for invalid numbers.
            }

            System.out.println(
                    "Enter a whole number from " +
                    minimum + " to " + maximum + ".");
        }
    }

    private BigDecimal readHours() {
        while (true) {
            System.out.print("Session hours (example: 2.50): ");

            try {
                BigDecimal value =
                        new BigDecimal(scanner.nextLine().trim());

                if (value.compareTo(BigDecimal.ZERO) > 0
                        && value.compareTo(
                                new BigDecimal("999999.99")) <= 0) {

                    // Reject values requiring rounding for DECIMAL(8,2).
                    return value.setScale(
                            2, java.math.RoundingMode.UNNECESSARY);
                }
            } catch (NumberFormatException | ArithmeticException e) {
                // Ask again without saving a rounded or invalid value.
            }

            System.out.println(
                    "Enter positive hours with at most two decimal places.");
        }
    }

    private LocalDate readSessionDate(LocalDate issueDate) {
        while (true) {
            System.out.print("Session date (YYYY-MM-DD): ");

            try {
                LocalDate value =
                        LocalDate.parse(scanner.nextLine().trim());

                if (!value.isBefore(issueDate)
                        && !value.isAfter(LocalDate.now())) {
                    return value;
                }
            } catch (DateTimeParseException e) {
                // Ask again using the required date format.
            }

            System.out.println(
                    "Enter a valid date from " +
                    issueDate + " through today.");
        }
    }
}