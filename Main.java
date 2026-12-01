import java.util.Scanner;

public class Main {
    private final Scanner SCANNER = new Scanner(System.in);
    private final HazardManager HAZARD_MANAGER = new HazardManager();
    
    public static void main(String[] args) {
        new Main().run();
    }

    private void run() {
        boolean exit = false;
        int choice;

        while (!exit) {
        System.out.println("\n=================================");
        System.out.println("         ROAD HAZARD APP         ");
        System.out.println("=================================");
        System.out.println("1. Contractor Management");
        System.out.println("2. Road-asset Management");
        System.out.println("3. Hazard Management");
        System.out.println("4. Work-log Management");
        System.out.println("5. Exit");
        System.out.print("Enter your choice: ");
        choice = getUserInt();

        switch (choice) {
            case 1 -> {
                // Contractor Management
            }
            case 2 -> {
                // Road-asset Management
            }
            case 3 -> {
                hazardMenu();
            }
            case 4 -> {
                WorkLogManagement workLogs =
                new WorkLogManagement(SCANNER);

                workLogs.run();
            }
            case 5 -> exit = true;
            default -> System.out.println("Invalid choice. Please try again.");
        }
 
        }
    }
    
    private int getUserInt() {
        try {
            return Integer.parseInt(this.SCANNER.nextLine().trim());
        } catch (NumberFormatException e) {
            System.out.println("Invalid input. Please enter an integer.");
            return getUserInt();
        }
    }
    
    private void hazardMenu() {

    }
}