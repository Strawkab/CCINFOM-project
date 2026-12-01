import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * InputHelper: shared command-line helpers (ONE Scanner for the whole program).
 * Menus that offer a fixed list of choices print "1. Label" but always return the real
 * label (e.g. "Roadway"), never the menu number, as the case requires.
 */
public class InputHelper {
    private static final Scanner SCANNER = new Scanner(System.in);

    @FunctionalInterface
    public interface Action {
        void run() throws Exception;
    }

    // ------------------------------------------------------------------ basic input

    public static String readLine(String prompt) {
        System.out.print(prompt);
        if (!SCANNER.hasNextLine()) {
            System.out.println("\nInput closed. Exiting.");
            System.exit(0);
        }
        return SCANNER.nextLine().trim();
    }

    public static int getInt(String prompt) {
        while (true) {
            try {
                return Integer.parseInt(readLine(prompt));
            } catch (NumberFormatException e) {
                System.out.println("Invalid input. Please enter an integer.");
            }
        }
    }

    public static int getInt(String prompt, int min, int max) {
        while (true) {
            int v = getInt(prompt);
            if (v >= min && v <= max) {
                return v;
            }
            System.out.println("Please enter a number from " + min + " to " + max + ".");
        }
    }

    /** Required text: at least minLen characters (after trimming), at most maxLen. */
    public static String getText(String prompt, int maxLen, int minLen) {
        while (true) {
            String s = readLine(prompt);
            if (s.length() < minLen) {
                System.out.println(minLen <= 1 ? "This field is required."
                        : "This field is required (at least " + minLen + " characters, meaningful text).");
            } else if (s.length() > maxLen) {
                System.out.println("Too long: maximum is " + maxLen + " characters (you typed " + s.length() + ").");
            } else {
                return s;
            }
        }
    }

    public static String getText(String prompt, int maxLen) {
        return getText(prompt, maxLen, 1);
    }

    /** Optional text: blank returns null. */
    public static String getOptionalText(String prompt, int maxLen) {
        while (true) {
            String s = readLine(prompt);
            if (s.isEmpty()) {
                return null;
            }
            if (s.length() > maxLen) {
                System.out.println("Too long: maximum is " + maxLen + " characters.");
            } else {
                return s;
            }
        }
    }

    public static LocalDate getDate(String prompt) {
        while (true) {
            String s = readLine(prompt + " (YYYY-MM-DD): ");
            try {
                return LocalDate.parse(s);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use the format YYYY-MM-DD, e.g. 2025-01-31.");
            }
        }
    }

    /** Blank returns null. */
    public static LocalDate getOptionalDate(String prompt) {
        while (true) {
            String s = readLine(prompt + " (YYYY-MM-DD, blank = none): ");
            if (s.isEmpty()) {
                return null;
            }
            try {
                return LocalDate.parse(s);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use the format YYYY-MM-DD.");
            }
        }
    }

    /** An ACTUAL date (report date, issue date, ...): must not be in the future. */
    public static LocalDate getActualDate(String prompt) {
        while (true) {
            LocalDate d = getDate(prompt);
            if (d.isAfter(LocalDate.now())) {
                System.out.println("Actual dates cannot be in the future (today is " + LocalDate.now() + ").");
            } else {
                return d;
            }
        }
    }

    public static int getPositiveInt(String prompt, int max) {
        while (true) {
            int v = getInt(prompt);
            if (v >= 1 && v <= max) {
                return v;
            }
            System.out.println("Please enter a whole number from 1 to " + max + ".");
        }
    }

    /** Positive decimal with at most 2 decimal places and at most max. */
    public static BigDecimal getPositiveDecimal(String prompt, BigDecimal max) {
        while (true) {
            String s = readLine(prompt);
            try {
                BigDecimal v = new BigDecimal(s);
                if (v.signum() <= 0) {
                    System.out.println("The value must be greater than zero.");
                } else if (v.scale() > 2 && v.stripTrailingZeros().scale() > 2) {
                    System.out.println("Use at most 2 decimal places.");
                } else if (v.compareTo(max) > 0) {
                    System.out.println("The value is too large (maximum " + max + ").");
                } else {
                    return v.setScale(2, java.math.RoundingMode.HALF_UP);
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid number.");
            }
        }
    }

    /** Non-negative whole number; blank returns 0. */
    public static int getNonNegInt(String prompt) {
        while (true) {
            String s = readLine(prompt + " (whole number >= 0, blank = 0): ");
            if (s.isEmpty()) {
                return 0;
            }
            try {
                int v = Integer.parseInt(s);
                if (v >= 0) {
                    return v;
                }
            } catch (NumberFormatException e) {
                // fall through
            }
            System.out.println("Please enter a non-negative whole number.");
        }
    }

    /** Non-negative decimal; blank returns 0. */
    public static BigDecimal getNonNegDecimal(String prompt) {
        while (true) {
            String s = readLine(prompt + " (number >= 0, blank = 0): ");
            if (s.isEmpty()) {
                return BigDecimal.ZERO;
            }
            try {
                BigDecimal v = new BigDecimal(s);
                if (v.signum() >= 0) {
                    return v;
                }
            } catch (NumberFormatException e) {
                // fall through
            }
            System.out.println("Please enter a non-negative number.");
        }
    }


    /** Prompts with the current value; Enter keeps it; "-" clears an OPTIONAL field (returns null). */
    public static String askKeep(String label, String current, int max, boolean optional) {
        while (true) {
            String s = readLine(label + " [" + str(current) + "]: ");
            if (s.isEmpty()) {
                return current;
            }
            if (s.equals("-")) {
                if (optional) {
                    return null;
                }
                System.out.println(label + " is required and cannot be cleared.");
                continue;
            }
            if (s.length() > max) {
                System.out.println("Too long: maximum is " + max + " characters.");
                continue;
            }
            return s;
        }
    }

    /** Prompts with the current date; Enter keeps it. */
    public static LocalDate askKeepDate(String label, LocalDate current) {
        while (true) {
            String s = readLine(label + " [" + current + "] (YYYY-MM-DD, Enter = keep): ");
            if (s.isEmpty()) {
                return current;
            }
            try {
                return LocalDate.parse(s);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use the format YYYY-MM-DD.");
            }
        }
    }

    // ------------------------------------------------------------------ choices

    /** Shows the valid choices as a numbered menu and returns the ACTUAL label chosen. */
    public static String chooseEnum(String label, String... options) {
        System.out.println(label + " - choose one:");
        for (int i = 0; i < options.length; i++) {
            System.out.println("   " + (i + 1) + ". " + options[i]);
        }
        int n = getInt("   Enter number: ", 1, options.length);
        return options[n - 1];
    }

    /** Same, but 0 means "All" (no restriction) and returns null. */
    public static String chooseEnumOrAll(String label, String... options) {
        System.out.println(label + " - choose one:");
        System.out.println("   0. All (no restriction)");
        for (int i = 0; i < options.length; i++) {
            System.out.println("   " + (i + 1) + ". " + options[i]);
        }
        int n = getInt("   Enter number: ", 0, options.length);
        return n == 0 ? null : options[n - 1];
    }

    public static boolean confirm(String prompt) {
        String s = readLine(prompt + " (y/n): ").toLowerCase();
        return s.equals("y") || s.equals("yes");
    }

    /** Strong confirmation for deletions: user must retype the reference. */
    public static boolean confirmByTyping(String action, String reference) {
        System.out.println("CONFIRMATION REQUIRED: " + action);
        String s = readLine("Type the reference \"" + reference + "\" to confirm (anything else cancels): ");
        return s.equalsIgnoreCase(reference);
    }

    // ------------------------------------------------------------------ output

    public static String str(Object v) {
        return v == null ? "-" : v.toString();
    }

    /** "%text%" with LIKE wildcards escaped. */
    public static String like(String s) {
        return "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** Prints rows as a table; the SQL column aliases are used as headers. */
    public static void printRows(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return;
        }
        String[] keys = rows.get(0).keySet().toArray(new String[0]);
        int[] w = new int[keys.length];
        for (int i = 0; i < keys.length; i++) {
            w[i] = keys[i].length();
            for (Map<String, Object> r : rows) {
                w[i] = Math.max(w[i], Math.min(36, str(r.get(keys[i])).length()));
            }
        }
        StringBuilder head = new StringBuilder();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < keys.length; i++) {
            head.append(pad(keys[i], w[i])).append("  ");
            line.append("-".repeat(w[i])).append("  ");
        }
        System.out.println(head);
        System.out.println(line);
        for (Map<String, Object> r : rows) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < keys.length; i++) {
                String s = str(r.get(keys[i]));
                if (s.length() > 36) {
                    s = s.substring(0, 33) + "...";
                }
                sb.append(pad(s, w[i])).append("  ");
            }
            System.out.println(sb);
        }
        System.out.println("(" + rows.size() + " row" + (rows.size() == 1 ? "" : "s") + ")");
    }

    private static String pad(String s, int w) {
        return s.length() >= w ? s : s + " ".repeat(w - s.length());
    }

    /** Prints "key: value" lines for the listed columns. */
    public static void printFields(Map<String, Object> row, String... keys) {
        for (String k : keys) {
            System.out.println(String.format("  %-16s %s", k + ":", str(row.get(k))));
        }
    }

    /**
     * Lets the user pick one of the DISPLAYED rows by its key column (so an invented
     * reference is never accepted). Blank cancels and returns null.
     */
    public static String pickReference(List<Map<String, Object>> rows, String keyCol, String prompt) {
        while (true) {
            String s = readLine(prompt + " (blank = cancel): ");
            if (s.isEmpty()) {
                return null;
            }
            for (Map<String, Object> r : rows) {
                if (str(r.get(keyCol)).equalsIgnoreCase(s)) {
                    return str(r.get(keyCol));
                }
            }
            System.out.println("\"" + s + "\" is not in the list shown. Choose one of the listed references.");
        }
    }

    /** Runs an action and turns errors into friendly messages so the menu keeps running. */
    public static void safely(Action action) {
        try {
            action.run();
        } catch (DBTalker.RuleException e) {
            System.out.println("\n>> NOT SAVED: " + e.getMessage());
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                System.out.println("\n>> NOT SAVED: that reference already exists (" + e.getMessage() + ")");
            } else if (e.getErrorCode() == 1451 || e.getErrorCode() == 1452) {
                System.out.println("\n>> NOT SAVED: related records block this change (" + e.getMessage() + ")");
            } else {
                System.out.println("\n>> DATABASE ERROR [" + e.getErrorCode() + "]: " + e.getMessage());
            }
        } catch (Exception e) {
            System.out.println("\n>> UNEXPECTED ERROR: " + e);
        }
    }
}
