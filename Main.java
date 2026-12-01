import com.roadhazard.dao.BridgeCheckDAO;
import com.roadhazard.dao.Report2DAO;
import com.roadhazard.dao.RoadDAO;
import com.roadhazard.dao.WorkOrderDAO;
import com.roadhazard.model.BridgeCheck;
import com.roadhazard.model.Report2Filter;
import com.roadhazard.model.Report2Show;
import com.roadhazard.model.Road;
import com.roadhazard.model.WorkOrder;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

public class Main 
{
    private final HazardManager HAZARD_MANAGER = new HazardManager();
    private final Scanner SCANNER = new Scanner(System.in);
    private final RoadDAO roadDAO = new RoadDAO();
    private final WorkOrderDAO workOrderDAO = new WorkOrderDAO();
    private final BridgeCheckDAO bridgeCheckDAO = new BridgeCheckDAO();
    private final Report2DAO report2DAO = new Report2DAO();
    private final ContractorManager CONTRACTOR_MANAGER = new ContractorManager();

    public static void main(String[] args) 
    {
        new Main().run();
    }

    private void run() 
    {
        boolean exit = false;
        int choice;

        while (!exit) 
        {
        System.out.println("\n=================================");
        System.out.println("         ROAD HAZARD APP         ");
        System.out.println("=================================");
        System.out.println("1. Contractor Management");
        System.out.println("2. Road-asset Management");
        System.out.println("3. Hazard Management");
        System.out.println("4. Work-log Management");
        System.out.println("5. Hazard Reports by Road Asset (Report 2)");
        System.out.println("6. Exit");
        System.out.print("Enter your choice: ");
        choice = InputHelper.getInt("Enter your choice: ", 1, 6);

        switch (choice) 
        {
            case 1 -> CONTRACTOR_MANAGER.run();
            case 2 -> roadAssetMenu();
            case 3 -> 
            {
                HAZARD_MANAGER.run();
            }
            case 4 -> 
            {
                WorkLogManagement workLogs =
                new WorkLogManagement();

                workLogs.run();
            }
            case 5 -> report2Menu();
            case 6 -> exit = true;
            default -> System.out.println("Invalid choice. Please try again.");
        }
 
        }
    }

    private void roadAssetMenu() 
    {
        boolean back = false;

        while (!back) 
        {
            System.out.println("\n--- Road-Asset Management ---");
            System.out.println("1. Search Roads");
            System.out.println("2. Add Road");
            System.out.println("3. Add Work Order");
            System.out.println("4. Add Bridge Check");
            System.out.println("5. Search Bridge Checks");
            System.out.println("6. Back");
            int subChoice = InputHelper.getInt("Enter your choice: ");

            switch (subChoice) 
            {
                case 1 -> 
                {
                    System.out.print("Road name keyword (or blank): ");
                    String name = InputHelper.readLine("").trim();
                    String nameFilter = null;
                    
                    if (!name.isEmpty()) 
                        nameFilter = name;
                    
                    List<Road> roads = roadDAO.searchRoads(
                        null, nameFilter, null, null, null
                    );
                    
                    for (Road r : roads) 
                    {
                        System.out.println(r);
                    }
                }

                case 2 -> 
                {
                    System.out.print("Road Number: ");
                    String roadNo = InputHelper.readLine("").trim();
                    System.out.print("Road Name: ");
                    String roadName = InputHelper.readLine("").trim();
                    System.out.print("Barangay Code: ");
                    String brgyCode = InputHelper.readLine("").trim();
                    System.out.print("Barangay Name: ");
                    String brgyName = InputHelper.readLine("").trim();
                    System.out.print("Landmark: ");
                    String landmark = InputHelper.readLine("").trim();
                    System.out.print("Asset Type (Roadway or Bridge): ");
                    Road.assetType type = Road.assetType.valueOf(SCANNER.nextLine().trim());

                    Road road = new Road(roadNo, roadName, brgyCode, brgyName, landmark, type);
                    if (type == Road.assetType.Roadway) 
                    {
                        System.out.print("Surface (Asphalt, Concrete, Gravel): ");
                        road.setSurface(Road.surfaceType.valueOf(SCANNER.nextLine().trim()));
                        int lanes = InputHelper.getInt("Lanes: ");
                        road.setLanes(lanes);
                    } 
                    
                    else 
                    {
                        System.out.print("Span (m): ");
                        road.setSpanm(new BigDecimal(SCANNER.nextLine().trim()));
                        System.out.print("Bridge Material (Composite, Concrete, Steel): ");
                        road.setBridgemt(Road.bridgeMaterial.valueOf(SCANNER.nextLine().trim()));
                    }

                    if (roadDAO.addRoad(road)) 
                        System.out.println("Road added.");
                    
                    else 
                        System.out.println("Failed to add road.");
                }
                case 3 -> 
                {
                    System.out.print("Work No: ");
                    String workNo = InputHelper.readLine("").trim();
                    System.out.print("Hazard No: ");
                    String hazardNo = InputHelper.readLine("").trim();
                    System.out.print("Contractor No: ");
                    String contNo = InputHelper.readLine("").trim();
                    System.out.print("Issue Date (YYYY-MM-DD): ");
                    LocalDate issueDt = LocalDate.parse(InputHelper.readLine("").trim());
                    System.out.print("Target Date (YYYY-MM-DD): ");
                    LocalDate targetDt = LocalDate.parse(InputHelper.readLine("").trim());
                    System.out.print("Scope: ");
                    String scope = InputHelper.readLine("").trim();

                    WorkOrder wo = new WorkOrder(workNo, hazardNo, contNo, issueDt, targetDt, scope);
                    if (workOrderDAO.addWorkOrder(wo)) 
                        System.out.println("Work order added.");
                    
                    else 
                        System.out.println("Failed to add work order.");
                }
                case 4 -> 
                {
                    System.out.print("Check No: ");
                    String checkNo = InputHelper.readLine("").trim();
                    System.out.print("Bridge Road No: ");
                    String roadNo = InputHelper.readLine("").trim();
                    System.out.print("Check Date (YYYY-MM-DD): ");
                    LocalDate checkDt = LocalDate.parse(InputHelper.readLine("").trim());
                    System.out.print("Checked By: ");
                    String checkBy = InputHelper.readLine("").trim();
                    System.out.print("Joint Condition (Concern, NoConcern, Unknown): ");
                    BridgeCheck.ConditionStatus jc = BridgeCheck.ConditionStatus.valueOf(InputHelper.readLine("").trim());
                    System.out.print("Bearing Condition (Concern, NoConcern, Unknown): ");
                    BridgeCheck.ConditionStatus bc = BridgeCheck.ConditionStatus.valueOf(InputHelper.readLine("").trim());
                    System.out.print("Notes: ");
                    String notes = InputHelper.readLine("").trim();

                    BridgeCheck check = new BridgeCheck(checkNo, roadNo, checkDt, checkBy, jc, bc, notes);
                    if (bridgeCheckDAO.addBridgeCheck(check)) 
                        System.out.println("Bridge check added.");
                    
                    else
                        System.out.println("Failed to add bridge check.");
                }
                case 5 -> 
                {
                    System.out.print("Bridge Road Number (or blank): ");
                    String roadNo = InputHelper.readLine("").trim();
                    String roadNoFilter = null;
                    if (!roadNo.isEmpty()) 
                        roadNoFilter = roadNo;
            
                    List<BridgeCheck> checks = bridgeCheckDAO.searchBridgeChecks(
                        null, roadNoFilter, null, null, null, null
                    );

                    for (BridgeCheck check : checks) {
                        System.out.println(check);
                    }
                }
                case 6 -> back = true;

                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private void report2Menu() 
    {
        System.out.println("\n<<< Hazard Reports by Road Asset >>>");
        System.out.print("Start Date (YYYY-MM-DD): ");
        
        LocalDate startDate = LocalDate.parse(SCANNER.nextLine().trim());
        System.out.print("End Date (YYYY-MM-DD): ");
        LocalDate endDate = LocalDate.parse(SCANNER.nextLine().trim());
        int minCount = InputHelper.getInt("Minimum Hazard Count: ");

        System.out.print("Asset Type (Roadway, Bridge, or blank/ALL): ");
        String assetTypeInput = SCANNER.nextLine().trim();
        String optionalAssetType = null;
        if (!assetTypeInput.isEmpty()) 
            optionalAssetType = assetTypeInput;

        System.out.print("Road No (or blank): ");
        
        String roadNoInput = SCANNER.nextLine().trim();
        String optionalRoadNumber = null;
        if (!roadNoInput.isEmpty())
            optionalRoadNumber = roadNoInput;

        Report2Filter filter = new Report2Filter();
        List<Report2Show> rows = filter.getRefinedReport2(
            startDate, endDate, minCount, optionalAssetType, optionalRoadNumber
        );
        
        for (Report2Show row : rows) {
            System.out.println(row);
        }
    }
}
