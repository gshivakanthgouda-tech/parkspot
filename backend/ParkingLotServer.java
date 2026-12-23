import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

enum VehicleType {
    BIKE(20.0, 10.0),
    CAR(50.0, 25.0),
    TRUCK(100.0, 50.0);

    private final double baseRate;
    private final double hourlyRate;

    VehicleType(double baseRate, double hourlyRate) {
        this.baseRate = baseRate;
        this.hourlyRate = hourlyRate;
    }

    public double getBaseRate() { return baseRate; }
    public double getHourlyRate() { return hourlyRate; }
}

class ParkingFullException extends Exception {
    public ParkingFullException(String message) { super(message); }
}

abstract class Vehicle {
    private final String licensePlate;
    private final VehicleType type;
    private final Instant entryTime;
    private int slotNumber;

    protected Vehicle(String licensePlate, VehicleType type) {
        this.licensePlate = licensePlate.toUpperCase(Locale.ROOT).trim();
        this.type = type;
        this.entryTime = Instant.now();
    }

    public String getLicensePlate() { return licensePlate; }
    public VehicleType getType() { return type; }
    public Instant getEntryTime() { return entryTime; }
    public int getSlotNumber() { return slotNumber; }
    public void setSlotNumber(int slotNumber) { this.slotNumber = slotNumber; }

    public abstract double calculateFee(long durationSeconds);
}

class Bike extends Vehicle {
    public Bike(String licensePlate) { super(licensePlate, VehicleType.BIKE); }

    @Override
    public double calculateFee(long durationSeconds) {
        long hours = Math.max(1, (long) Math.ceil(durationSeconds / 10.0));
        return getType().getBaseRate() + (hours - 1) * getType().getHourlyRate();
    }
}

class Car extends Vehicle {
    public Car(String licensePlate) { super(licensePlate, VehicleType.CAR); }

    @Override
    public double calculateFee(long durationSeconds) {
        long hours = Math.max(1, (long) Math.ceil(durationSeconds / 10.0));
        return getType().getBaseRate() + (hours - 1) * getType().getHourlyRate();
    }
}

class Truck extends Vehicle {
    public Truck(String licensePlate) { super(licensePlate, VehicleType.TRUCK); }

    @Override
    public double calculateFee(long durationSeconds) {
        long hours = Math.max(1, (long) Math.ceil(durationSeconds / 10.0));
        return getType().getBaseRate() + (hours - 1) * getType().getHourlyRate() + 30.0;
    }
}

class ParkingLot {
    private final int capacity;
    private final Map<Integer, Vehicle> slots = new ConcurrentHashMap<>();
    private final Map<String, Integer> plateToSlot = new ConcurrentHashMap<>();
    private final Deque<String> activityLogs = new ArrayDeque<>();
    private final ReentrantLock lock = new ReentrantLock(true);
    private double totalRevenue;

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    public ParkingLot(int capacity) {
        this.capacity = capacity;
        log("System initialized with " + capacity + " parking slots.");
    }

    private void log(String message) {
        String entry = "[" + TIME_FMT.format(Instant.now()) + "] " + message;
        activityLogs.addFirst(entry);
        while (activityLogs.size() > 30) activityLogs.removeLast();
        System.out.println(entry);
    }

    public Vehicle parkVehicle(Vehicle vehicle) throws ParkingFullException {
        lock.lock();
        try {
            if (plateToSlot.containsKey(vehicle.getLicensePlate())) {
                throw new IllegalArgumentException("Vehicle " + vehicle.getLicensePlate() + " is already parked.");
            }
            if (slots.size() >= capacity) {
                log("ENTRY DENIED [" + Thread.currentThread().getName() + "]: Parking Full for " + vehicle.getLicensePlate());
                throw new ParkingFullException("Parking lot is full! All " + capacity + " slots are occupied.");
            }

            int assignedSlot = -1;
            for (int i = 1; i <= capacity; i++) {
                if (!slots.containsKey(i)) {
                    assignedSlot = i;
                    break;
                }
            }

            vehicle.setSlotNumber(assignedSlot);
            slots.put(assignedSlot, vehicle);
            plateToSlot.put(vehicle.getLicensePlate(), assignedSlot);
            log("ENTRY [" + Thread.currentThread().getName() + "]: " + vehicle.getType()
                    + " (" + vehicle.getLicensePlate() + ") parked at Slot #" + assignedSlot);
            return vehicle;
        } finally {
            lock.unlock();
        }
    }

    public Map<String, Object> exitVehicle(String licensePlate) {
        lock.lock();
        try {
            String plate = licensePlate.toUpperCase(Locale.ROOT).trim();
            Integer slot = plateToSlot.get(plate);
            if (slot == null) throw new NoSuchElementException("Vehicle " + plate + " not found in parking lot.");

            Vehicle vehicle = slots.remove(slot);
            plateToSlot.remove(plate);
            long durationSeconds = Math.max(1, Duration.between(vehicle.getEntryTime(), Instant.now()).getSeconds());
            double fee = vehicle.calculateFee(durationSeconds);
            totalRevenue += fee;

            log("EXIT [" + Thread.currentThread().getName() + "]: " + vehicle.getType()
                    + " (" + plate + ") exited Slot #" + slot
                    + " | Duration: " + durationSeconds + "s | Fee: ₹" + fee);

            Map<String, Object> receipt = new LinkedHashMap<>();
            receipt.put("licensePlate", plate);
            receipt.put("type", vehicle.getType().name());
            receipt.put("slotNumber", slot);
            receipt.put("durationSeconds", durationSeconds);
            receipt.put("fee", fee);
            return receipt;
        } finally {
            lock.unlock();
        }
    }

    public String toJsonStatus() {
        lock.lock();
        try {
            StringBuilder sb = new StringBuilder("{");
            sb.append("\"capacity\":").append(capacity).append(',');
            sb.append("\"occupied\":").append(slots.size()).append(',');
            sb.append("\"available\":").append(capacity - slots.size()).append(',');
            sb.append("\"totalRevenue\":").append(totalRevenue).append(',');
            sb.append("\"slots\":[");

            for (int i = 1; i <= capacity; i++) {
                if (i > 1) sb.append(',');
                Vehicle vehicle = slots.get(i);
                if (vehicle == null) {
                    sb.append("{\"slotNumber\":").append(i).append(",\"occupied\":false}");
                } else {
                    long seconds = Math.max(1, Duration.between(vehicle.getEntryTime(), Instant.now()).getSeconds());
                    sb.append("{\"slotNumber\":").append(i)
                            .append(",\"occupied\":true")
                            .append(",\"licensePlate\":\"").append(escapeJson(vehicle.getLicensePlate())).append("\"")
                            .append(",\"type\":\"").append(vehicle.getType().name()).append("\"")
                            .append(",\"entryTime\":\"").append(TIME_FMT.format(vehicle.getEntryTime())).append("\"")
                            .append(",\"estimatedFee\":").append(vehicle.calculateFee(seconds)).append('}');
                }
            }

            sb.append("],\"logs\":[");
            int index = 0;
            for (String log : activityLogs) {
                if (index++ > 0) sb.append(',');
                sb.append('"').append(escapeJson(log)).append('"');
            }
            sb.append("]}");
            return sb.toString();
        } finally {
            lock.unlock();
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}

public class ParkingLotServer {
    private static final ParkingLot parkingLot = new ParkingLot(12);
    private static final AtomicInteger threadSequence = new AtomicInteger(1);

    private static final ExecutorService entryExecutor = Executors.newFixedThreadPool(3, task -> {
        Thread thread = new Thread(task, "Entry-Thread-" + threadSequence.getAndIncrement());
        return thread;
    });

    private static final ExecutorService exitExecutor = Executors.newFixedThreadPool(3, task -> {
        Thread thread = new Thread(task, "Exit-Thread-" + threadSequence.getAndIncrement());
        return thread;
    });

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/api/status", ParkingLotServer::handleStatus);
        server.createContext("/api/entry", ParkingLotServer::handleEntry);
        server.createContext("/api/exit", ParkingLotServer::handleExit);
        server.createContext("/", ParkingLotServer::handleStaticFile);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("ParkSpot Parking Lot Server running at http://localhost:8080");
    }

    private static void handleStatus(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) return;
        sendJson(exchange, 200, parkingLot.toJsonStatus());
    }

    private static void handleEntry(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) return;
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        String body = readBody(exchange);
        String plate = extractJsonField(body, "licensePlate");
        String typeText = extractJsonField(body, "type");
        if (plate == null || plate.isBlank() || typeText == null) {
            sendJson(exchange, 400, "{\"error\":\"License plate and vehicle type are required.\"}");
            return;
        }

        try {
            VehicleType type = VehicleType.valueOf(typeText.toUpperCase(Locale.ROOT));
            Vehicle vehicle = switch (type) {
                case BIKE -> new Bike(plate);
                case CAR -> new Car(plate);
                case TRUCK -> new Truck(plate);
            };

            Future<Vehicle> future = entryExecutor.submit(() -> parkingLot.parkVehicle(vehicle));
            Vehicle parked = future.get();
            String response = String.format(Locale.ROOT,
                    "{\"message\":\"Vehicle parked successfully\",\"slotNumber\":%d,\"licensePlate\":\"%s\",\"type\":\"%s\"}",
                    parked.getSlotNumber(), parked.getLicensePlate(), parked.getType().name());
            sendJson(exchange, 200, response);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof ParkingFullException) {
                sendJson(exchange, 409, "{\"error\":\"" + escapeJson(cause.getMessage()) + "\"}");
            } else {
                String message = cause == null ? "Unable to park vehicle." : cause.getMessage();
                sendJson(exchange, 400, "{\"error\":\"" + escapeJson(message) + "\"}");
            }
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, "{\"error\":\"" + escapeJson(exception.getMessage()) + "\"}");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            sendJson(exchange, 503, "{\"error\":\"Entry request was interrupted.\"}");
        }
    }

    private static void handleExit(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) return;
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        String plate = extractJsonField(readBody(exchange), "licensePlate");
        if (plate == null || plate.isBlank()) {
            sendJson(exchange, 400, "{\"error\":\"License plate is required.\"}");
            return;
        }

        try {
            Future<Map<String, Object>> future = exitExecutor.submit(() -> parkingLot.exitVehicle(plate));
            Map<String, Object> receipt = future.get();
            String response = String.format(Locale.ROOT,
                    "{\"message\":\"Vehicle exited\",\"licensePlate\":\"%s\",\"type\":\"%s\",\"slotNumber\":%d,\"durationSeconds\":%d,\"fee\":%.2f}",
                    receipt.get("licensePlate"), receipt.get("type"), receipt.get("slotNumber"),
                    receipt.get("durationSeconds"), receipt.get("fee"));
            sendJson(exchange, 200, response);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            String message = cause == null ? "Vehicle was not found." : cause.getMessage();
            sendJson(exchange, 404, "{\"error\":\"" + escapeJson(message) + "\"}");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            sendJson(exchange, 503, "{\"error\":\"Exit request was interrupted.\"}");
        }
    }

    private static void handleStaticFile(HttpExchange exchange) throws IOException {
        String requestPath = exchange.getRequestURI().getPath();
        if (requestPath.equals("/")) requestPath = "/index.html";

        String fileName;
        if (requestPath.equals("/index.html") || requestPath.equals("/styles.css") || requestPath.equals("/app.js")) {
            fileName = requestPath.substring(1);
        } else {
            sendText(exchange, 404, "Not Found", "text/plain; charset=UTF-8");
            return;
        }

        java.nio.file.Path file = java.nio.file.Path.of("frontend", fileName).toAbsolutePath().normalize();
        if (!java.nio.file.Files.isRegularFile(file)) {
            sendText(exchange, 404, "Not Found", "text/plain; charset=UTF-8");
            return;
        }

        String contentType = switch (fileName) {
            case "styles.css" -> "text/css; charset=UTF-8";
            case "app.js" -> "application/javascript; charset=UTF-8";
            default -> "text/html; charset=UTF-8";
        };
        byte[] bytes = java.nio.file.Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String text, String contentType) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static boolean handleCors(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String extractJsonField(String json, String key) {
        int keyIndex = json.indexOf("\"" + key + "\"");
        if (keyIndex < 0) return null;
        int colon = json.indexOf(':', keyIndex);
        int firstQuote = json.indexOf('"', colon + 1);
        int secondQuote = json.indexOf('"', firstQuote + 1);
        if (colon < 0 || firstQuote < 0 || secondQuote < 0) return null;
        return json.substring(firstQuote + 1, secondQuote);
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
