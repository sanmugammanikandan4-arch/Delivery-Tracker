package deliverytracker;
import java.time.LocalDateTime;
import java.util.*;

// Enums for statuses
enum ParcelStatus {
    CREATED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED, RETURNED
}

enum ShipmentStatus {
    OPEN, IN_TRANSIT, CLOSED
}

// Domain classes

class Customer {
    String customerId;
    String name;
    String address;
    String phone;
    String email;

    public Customer(String customerId, String name, String address, String phone, String email) {
        this.customerId = customerId;
        this.name = name;
        this.address = address;
        this.phone = phone;
        this.email = email;
    }

    @Override
    public String toString() {
        return String.format("Customer[id=%s, name=%s, addr=%s, phone=%s, email=%s]",
            customerId, name, address, phone, email);
    }
}

class Hub {
    String hubId;
    String name;
    String location;

    public Hub(String hubId, String name, String location) {
        this.hubId = hubId;
        this.name = name;
        this.location = location;
    }

    @Override
    public String toString() {
        return String.format("Hub[id=%s, name=%s, location=%s]", hubId, name, location);
    }
}

class ProofOfDelivery {
    String proofId;
    String proofCode;
    LocalDateTime timestamp;

    public ProofOfDelivery(String proofId, String proofCode) {
        this.proofId = proofId;
        this.proofCode = proofCode;
        this.timestamp = LocalDateTime.now();
    }

    @Override
    public String toString() {
        return String.format("POD[id=%s, code=%s, time=%s]", proofId, proofCode, timestamp);
    }
}

class DeliveryAttempt {
    String attemptId;
    Parcel parcel;
    LocalDateTime timestamp;
    boolean success;
    String remarks;
    ProofOfDelivery proof;  // only non-null if success == true

    public DeliveryAttempt(String attemptId, Parcel parcel,
                           boolean success, String remarks,
                           ProofOfDelivery proof) {
        this.attemptId = attemptId;
        this.parcel = parcel;
        this.timestamp = LocalDateTime.now();
        this.success = success;
        this.remarks = remarks;
        this.proof = proof;
    }

    @Override
    public String toString() {
        return String.format("DeliveryAttempt[id=%s, time=%s, success=%s, remarks=%s, proof=%s]",
            attemptId, timestamp, success, remarks,
            (proof != null ? proof.toString() : "none"));
    }
}

class ScanEvent {
    String scanId;
    Parcel parcel;
    Hub hub;
    LocalDateTime timestamp;
    ParcelStatus statusAtScan;

    public ScanEvent(String scanId, Parcel parcel, Hub hub, ParcelStatus statusAtScan) {
        this.scanId = scanId;
        this.parcel = parcel;
        this.hub = hub;
        this.timestamp = LocalDateTime.now();
        this.statusAtScan = statusAtScan;
    }

    @Override
    public String toString() {
        return String.format("ScanEvent[id=%s, time=%s, hub=%s, status=%s]",
            scanId, timestamp, hub.hubId, statusAtScan);
    }
}

class Parcel {
    String parcelId;
    double weight;
    Customer sender;
    Customer recipient;
    List<Hub> route;  // planned route of hubs
    List<ScanEvent> scanHistory = new ArrayList<>();
    List<DeliveryAttempt> deliveryAttempts = new ArrayList<>();
    ProofOfDelivery proof = null;
    ParcelStatus status = ParcelStatus.CREATED;

    public Parcel(String parcelId, double weight,
                  Customer sender, Customer recipient,
                  List<Hub> route) {
        this.parcelId = parcelId;
        this.weight = weight;
        this.sender = sender;
        this.recipient = recipient;
        this.route = route;
    }

    public void addScan(ScanEvent scan) {
        if (status == ParcelStatus.DELIVERED || status == ParcelStatus.RETURNED) {
            throw new IllegalStateException(
                "Cannot scan a parcel already closed (delivered or returned).");
        }
        scanHistory.add(scan);
        // Update status
        this.status = scan.statusAtScan;
    }

    public void recordDeliveryAttempt(DeliveryAttempt attempt) {
        if (status == ParcelStatus.DELIVERED || status == ParcelStatus.RETURNED) {
            throw new IllegalStateException(
                "Cannot attempt delivery on a closed parcel.");
        }
        deliveryAttempts.add(attempt);
        if (attempt.success) {
            status = ParcelStatus.DELIVERED;
            this.proof = attempt.proof;
        }
    }

    public boolean isDelivered() {
        return status == ParcelStatus.DELIVERED;
    }

    public boolean isReturned() {
        return status == ParcelStatus.RETURNED;
    }

    public boolean canBeClosed() {
        return isDelivered() || isReturned();
    }

    @Override
    public String toString() {
        return String.format("Parcel[id=%s, weight=%.2f, status=%s, sender=%s, recipient=%s]",
            parcelId, weight, status,
            sender.customerId, recipient.customerId);
    }

    public void printStatusTimeline() {
        System.out.println("=== Status timeline for parcel " + parcelId + " ===");
        System.out.println(toString());
        System.out.println("Scans:");
        for (ScanEvent se : scanHistory) {
            System.out.println("  " + se);
        }
        System.out.println("Delivery Attempts:");
        for (DeliveryAttempt da : deliveryAttempts) {
            System.out.println("  " + da);
        }
        if (proof != null) {
            System.out.println("Proof of Delivery: " + proof);
        }
        System.out.println("===========================");
    }
}

class Shipment {
    String shipmentId;
    Hub origin;
    Hub destination;
    List<Parcel> parcels = new ArrayList<>();
    ShipmentStatus status = ShipmentStatus.OPEN;

    public Shipment(String shipmentId, Hub origin, Hub destination) {
        this.shipmentId = shipmentId;
        this.origin = origin;
        this.destination = destination;
    }

    public void addParcel(Parcel p) {
        if (status == ShipmentStatus.CLOSED) {
            throw new IllegalStateException("Cannot add parcel to a closed shipment.");
        }
        parcels.add(p);
    }

    public void tryClose() {
        boolean allDone = true;
        for (Parcel p : parcels) {
            if (!p.canBeClosed()) {
                allDone = false;
                break;
            }
        }
        if (allDone) {
            status = ShipmentStatus.CLOSED;
        }
    }

    @Override
    public String toString() {
        return String.format("Shipment[id=%s, origin=%s, dest=%s, status=%s, parcelCount=%d]",
            shipmentId, origin.hubId, destination.hubId, status, parcels.size());
    }

    public void printSummary() {
        System.out.println(toString());
        System.out.println("Parcels in this shipment:");
        for (Parcel p : parcels) {
            System.out.println("  " + p);
        }
    }
}

// The main system manager
class LogisticsSystem {
    Map<String, Customer> customers = new HashMap<>();
    Map<String, Hub> hubs = new HashMap<>();
    Map<String, Shipment> shipments = new HashMap<>();
    Map<String, Parcel> parcels = new HashMap<>();

    public void createCustomer(String id, String name, String addr, String phone, String email) {
        if (customers.containsKey(id)) {
            throw new IllegalArgumentException("Customer ID already exists: " + id);
        }
        Customer c = new Customer(id, name, addr, phone, email);
        customers.put(id, c);
    }

    public void createHub(String id, String name, String location) {
        if (hubs.containsKey(id)) {
            throw new IllegalArgumentException("Hub ID already exists: " + id);
        }
        Hub h = new Hub(id, name, location);
        hubs.put(id, h);
    }

    public void createShipment(String sid, String originHubId, String destHubId) {
        if (shipments.containsKey(sid)) {
            throw new IllegalArgumentException("Shipment ID already exists: " + sid);
        }
        Hub origin = hubs.get(originHubId);
        Hub dest = hubs.get(destHubId);
        if (origin == null || dest == null) {
            throw new IllegalArgumentException("Hub IDs invalid.");
        }
        Shipment s = new Shipment(sid, origin, dest);
        shipments.put(sid, s);
    }

    public void createParcel(String pid, double weight,
                             String senderId, String recipientId,
                             List<String> routeHubIds,
                             String shipmentId) {
        if (parcels.containsKey(pid)) {
            throw new IllegalArgumentException("Parcel ID already exists: " + pid);
        }
        Customer s = customers.get(senderId);
        Customer r = customers.get(recipientId);
        if (s == null || r == null) {
            throw new IllegalArgumentException("Sender or recipient not found.");
        }
        List<Hub> route = new ArrayList<>();
        for (String hId : routeHubIds) {
            Hub hh = hubs.get(hId);
            if (hh == null) {
                throw new IllegalArgumentException("Hub route id not found: " + hId);
            }
            route.add(hh);
        }
        Parcel p = new Parcel(pid, weight, s, r, route);
        parcels.put(pid, p);

        // assign to shipment
        Shipment sh = shipments.get(shipmentId);
        if (sh == null) {
            throw new IllegalArgumentException("Shipment not found: " + shipmentId);
        }
        sh.addParcel(p);
    }

    public void recordScan(String parcelId, String hubId, ParcelStatus newStatus) {
        Parcel p = parcels.get(parcelId);
        Hub h = hubs.get(hubId);
        if (p == null) {
            throw new IllegalArgumentException("Parcel not found: " + parcelId);
        }
        if (h == null) {
            throw new IllegalArgumentException("Hub not found: " + hubId);
        }
        ScanEvent se = new ScanEvent(UUID.randomUUID().toString(), p, h, newStatus);
        p.addScan(se);
    }

    public void recordDeliveryAttempt(String parcelId,
                                      boolean success,
                                      String remarks,
                                      String proofCodeIfSuccess) {
        Parcel p = parcels.get(parcelId);
        if (p == null) {
            throw new IllegalArgumentException("Parcel not found: " + parcelId);
        }
        ProofOfDelivery pod = null;
        if (success) {
            pod = new ProofOfDelivery(UUID.randomUUID().toString(), proofCodeIfSuccess);
        }
        DeliveryAttempt da = new DeliveryAttempt(UUID.randomUUID().toString(), p, success, remarks, pod);
        p.recordDeliveryAttempt(da);

        // Also try to close the containing shipment, if possible
        // find which shipment this parcel belongs to
        for (Shipment sh : shipments.values()) {
            if (sh.parcels.contains(p)) {
                sh.tryClose();
                break;
            }
        }
    }

    public void showParcelStatus(String parcelId) {
        Parcel p = parcels.get(parcelId);
        if (p == null) {
            System.out.println("Parcel not found.");
            return;
        }
        p.printStatusTimeline();

        // also show shipment info
        for (Shipment sh : shipments.values()) {
            if (sh.parcels.contains(p)) {
                System.out.println("Belongs to shipment:");
                sh.printSummary();
                break;
            }
        }
    }

    public void listAllShipments() {
        System.out.println("=== All Shipments ===");
        for (Shipment sh : shipments.values()) {
            System.out.println(sh);
        }
    }

    public void listAllParcels() {
        System.out.println("=== All Parcels ===");
        for (Parcel p : parcels.values()) {
            System.out.println(p);
        }
    }
}


public class LogisticsApp {
    static Scanner scanner = new Scanner(System.in);
    static LogisticsSystem system = new LogisticsSystem();

    public static void main(String[] args) {
        while (true) {
            showMenu();
            String choice = scanner.nextLine().trim();
            try {
                switch (choice) {
                    case "1":
                        cmdCreateCustomer();
                        break;
                    case "2":
                        cmdCreateHub();
                        break;
                    case "3":
                        cmdCreateShipment();
                        break;
                    case "4":
                        cmdCreateParcel();
                        break;
                    case "5":
                        cmdRecordScan();
                        break;
                    case "6":
                        cmdRecordDeliveryAttempt();
                        break;
                    case "7":
                        cmdShowParcelStatus();
                        break;
                    case "8":
                        system.listAllShipments();
                        break;
                    case "9":
                        system.listAllParcels();
                        break;
                    case "0":
                        System.out.println("Exiting. Bye!");
                        return;
                    default:
                        System.out.println("Invalid choice. Try again.");
                }
            } catch (Exception ex) {
                System.err.println("Error: " + ex.getMessage());
            }
        }
    }

    static void showMenu() {
        System.out.println("\n=== Logistics System Menu ===");
        System.out.println("1. Create Customer");
        System.out.println("2. Create Hub");
        System.out.println("3. Create Shipment");
        System.out.println("4. Create Parcel & assign to Shipment");
        System.out.println("5. Record Scan");
        System.out.println("6. Record Delivery Attempt");
        System.out.println("7. Show Parcel Status");
        System.out.println("8. List All Shipments");
        System.out.println("9. List All Parcels");
        System.out.println("0. Exit");
        System.out.print("Enter choice: ");
    }

    static void cmdCreateCustomer() {
        System.out.print("Enter customer ID: ");
        String id = scanner.nextLine().trim();
        System.out.print("Name: ");
        String nm = scanner.nextLine().trim();
        System.out.print("Address: ");
        String addr = scanner.nextLine().trim();
        System.out.print("Phone: ");
        String ph = scanner.nextLine().trim();
        System.out.print("Email: ");
        String em = scanner.nextLine().trim();
        system.createCustomer(id, nm, addr, ph, em);
        System.out.println("Customer created.");
    }

    static void cmdCreateHub() {
        System.out.print("Enter hub ID: ");
        String id = scanner.nextLine().trim();
        System.out.print("Name: ");
        String nm = scanner.nextLine().trim();
        System.out.print("Location: ");
        String loc = scanner.nextLine().trim();
        system.createHub(id, nm, loc);
        System.out.println("Hub created.");
    }

    static void cmdCreateShipment() {
        System.out.print("Enter shipment ID: ");
        String sid = scanner.nextLine().trim();
        System.out.print("Origin hub ID: ");
        String oh = scanner.nextLine().trim();
        System.out.print("Destination hub ID: ");
        String dh = scanner.nextLine().trim();
        system.createShipment(sid, oh, dh);
        System.out.println("Shipment created.");
    }

    static void cmdCreateParcel() {
        System.out.print("Enter parcel ID: ");
        String pid = scanner.nextLine().trim();
        System.out.print("Weight: ");
        double wt = Double.parseDouble(scanner.nextLine().trim());
        System.out.print("Sender customer ID: ");
        String sid = scanner.nextLine().trim();
        System.out.print("Recipient customer ID: ");
        String rid = scanner.nextLine().trim();
        System.out.print("Enter route hub IDs (comma separated): ");
        String routeLine = scanner.nextLine().trim();
        List<String> route = new ArrayList<>();
        if (!routeLine.isEmpty()) {
            String[] parts = routeLine.split(",");
            for (String p : parts) {
                route.add(p.trim());
            }
        }
        System.out.print("Shipment ID to assign: ");
        String shipid = scanner.nextLine().trim();
        system.createParcel(pid, wt, sid, rid, route, shipid);
        System.out.println("Parcel created and assigned.");
    }

    static void cmdRecordScan() {
        System.out.print("Enter parcel ID: ");
        String pid = scanner.nextLine().trim();
        System.out.print("Enter hub ID: ");
        String hid = scanner.nextLine().trim();
        System.out.print("Enter status at scan (CREATED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED, RETURNED): ");
        String st = scanner.nextLine().trim();
        ParcelStatus ps = ParcelStatus.valueOf(st);
        system.recordScan(pid, hid, ps);
        System.out.println("Scan recorded.");
    }

    static void cmdRecordDeliveryAttempt() {
        System.out.print("Enter parcel ID: ");
        String pid = scanner.nextLine().trim();
        System.out.print("Was delivery successful? (yes/no): ");
        String yn = scanner.nextLine().trim().toLowerCase();
        boolean success = yn.equals("yes") || yn.equals("y");
        System.out.print("Remarks: ");
        String rem = scanner.nextLine().trim();
        String proof = null;
        if (success) {
            System.out.print("Enter proof code / signature placeholder: ");
            proof = scanner.nextLine().trim();
        }
        system.recordDeliveryAttempt(pid, success, rem, proof);
        System.out.println("Delivery attempt recorded.");
    }

    static void cmdShowParcelStatus() {
        System.out.print("Enter parcel ID: ");
        String pid = scanner.nextLine().trim();
        system.showParcelStatus(pid);
    }
}