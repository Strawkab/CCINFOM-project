public class Main {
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
        choice = InputHelper.getInt("Enter your choice: ");

        switch (choice) {
            case 1 -> {
                // Contractor Management
            }
            case 2 -> {
                // Road-asset Management
            }
            case 3 -> {
                HAZARD_MANAGER.run();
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
}