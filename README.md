# ParkSpot Parking Lot Management System

A full-stack, dependency-free parking operations dashboard built with Java and vanilla HTML, CSS, and JavaScript.

The Java backend provides a thread-safe parking engine and REST API. It also serves the frontend, so no Node.js or external web server is required. Open the application at **http://localhost:8080**.

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Requirements](#requirements)
- [Getting Started](#getting-started)
- [Running the Application](#running-the-application)
- [Using the Dashboard](#using-the-dashboard)
- [REST API](#rest-api)
- [Parking and Billing Rules](#parking-and-billing-rules)
- [Concurrency and Thread Safety](#concurrency-and-thread-safety)
- [Frontend Behavior](#frontend-behavior)
- [Testing the Workflow](#testing-the-workflow)
- [Troubleshooting](#troubleshooting)
- [Limitations](#limitations)

## Overview

ParkSpot demonstrates a concurrent parking lot management workflow in an operational dashboard.

The system manages 12 numbered parking slots. Users can:

- Register a parked vehicle by license plate and vehicle type.
- View available and occupied slots live.
- Click an occupied slot to prefill the exit form.
- Check a vehicle out and generate a calculated receipt.
- Dispatch four simulated entry requests concurrently.
- Review entry, exit, rejection, and system activity logs.

The backend classifies vehicles with `VehicleType`, calculates fees polymorphically through `Vehicle.calculateFee(...)`, and coordinates entries and exits through separate executor thread pools.

## Features

- 12-slot parking capacity.
- Bike, car, and truck vehicle categories.
- Automatic first-available slot assignment.
- Duplicate-vehicle prevention.
- Parking-full rejection with HTTP `409 Conflict`.
- Vehicle-not-found handling with HTTP `404 Not Found`.
- Base fee plus hourly fee calculation.
- Extra ₹30 truck surcharge.
- Live status polling every two seconds.
- Interactive occupied-slot checkout.
- Concurrent entry simulation.
- Separate entry and exit thread pools.
- Fair reentrant lock for parking state changes.
- Responsive, two-column and mobile-friendly dashboard.
- CORS support for API clients.
- No third-party Java or frontend dependencies.

## Technology Stack

### Backend

- Java 17 or newer.
- `com.sun.net.httpserver.HttpServer`.
- `ExecutorService` thread pools.
- `ReentrantLock`.
- `ConcurrentHashMap`.
- Standard Java JSON construction and parsing helpers.

### Frontend

- HTML5.
- CSS3.
- Vanilla JavaScript.
- Fetch API.
- Poppins and Material Symbols from Google Fonts.

## Project Structure

```text
Java/
├── backend/
│   ├── ParkingLotServer.java
│   └── out/                    # Compiled .class files
├── frontend/
│   ├── index.html              # Dashboard structure
│   ├── styles.css              # Dashboard design and responsive layout
│   └── app.js                  # API calls and live UI updates
└── README.md
```

`ParkingLotServer.java` contains the complete backend implementation, including vehicle classes, parking state, thread pools, REST handlers, CORS handling, and static frontend serving.

## Requirements

- JDK 17 or newer.
- `javac` and `java` available in the terminal PATH.
- A modern web browser.
- Port `8080` available.

Verify Java:

```powershell
java -version
javac -version
```

## Getting Started

Open a PowerShell terminal in the project root:

```powershell
cd C:\Users\HP\Downloads\Java
```

The static frontend paths are resolved relative to this project root. The server must therefore be started from `C:\Users\HP\Downloads\Java`, or from a directory containing both `backend` and `frontend` in the expected layout.

## Running the Application

Compile the Java server:

```powershell
javac -d backend\out backend\ParkingLotServer.java
```

Start the server:

```powershell
java -cp backend\out ParkingLotServer
```

The terminal should display:

```text
ParkSpot Parking Lot Server running at http://localhost:8080
```

Open:

```text
http://localhost:8080
```

Stop the server with `Ctrl+C`.

The Java server serves:

- `/` and `/index.html` as the dashboard.
- `/styles.css` as the stylesheet.
- `/app.js` as the frontend application script.
- `/api/*` REST endpoints.

## Using the Dashboard

### Register a Vehicle

1. Enter a license plate, for example `KA01AB1234`.
2. Select `BIKE`, `CAR`, or `TRUCK`.
3. Submit **Park Vehicle**.
4. The backend assigns the lowest available slot.
5. The dashboard updates the slot grid, occupied count, available count, and logs.

License plates are normalized to uppercase and surrounding whitespace is removed.

### Check Out a Vehicle

Option 1:

1. Click an occupied parking slot.
2. The exit form receives the slot's license plate.
3. Submit **Checkout & Calculate Fee**.

Option 2:

1. Enter the parked license plate manually.
2. Submit **Checkout & Calculate Fee**.

A checkout removes the vehicle, calculates the fee, updates total revenue, frees the slot, and displays a receipt.

### Simulate Concurrent Traffic

Select **Simulate Concurrent Traffic** to send four entry requests at once:

- One car.
- One bike.
- One truck.
- One additional car.

Random license plates are generated for the demo. If available slots are exhausted, the Java backend returns parking-full errors for subsequent requests.

## REST API

### Get Parking Status

```http
GET /api/status
```

Example response:

```json
{
  "capacity": 12,
  "occupied": 1,
  "available": 11,
  "totalRevenue": 75.0,
  "slots": [
    {
      "slotNumber": 1,
      "occupied": true,
      "licensePlate": "KA01AB1234",
      "type": "CAR",
      "entryTime": "15:04:43",
      "estimatedFee": 75.0
    }
  ],
  "logs": [
    "[15:04:43] ENTRY [Entry-Thread-1]: CAR (KA01AB1234) parked at Slot #1"
  ]
}
```

The frontend polls this endpoint every two seconds.

### Park a Vehicle

```http
POST /api/entry
Content-Type: application/json
```

Request body:

```json
{
  "licensePlate": "KA01AB1234",
  "type": "CAR"
}
```

Successful response:

```json
{
  "message": "Vehicle parked successfully",
  "slotNumber": 1,
  "licensePlate": "KA01AB1234",
  "type": "CAR"
}
```

PowerShell example:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/entry" `
  -Method POST `
  -ContentType "application/json" `
  -Body '{"licensePlate":"KA01AB1234","type":"CAR"}'
```

### Check Out a Vehicle

```http
POST /api/exit
Content-Type: application/json
```

Request body:

```json
{
  "licensePlate": "KA01AB1234"
}
```

Response:

```json
{
  "message": "Vehicle exited",
  "licensePlate": "KA01AB1234",
  "type": "CAR",
  "slotNumber": 1,
  "durationSeconds": 11,
  "fee": 75.0
}
```

PowerShell example:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/exit" `
  -Method POST `
  -ContentType "application/json" `
  -Body '{"licensePlate":"KA01AB1234"}'
```

### Status and Error Responses

| Status | Meaning |
| --- | --- |
| `200 OK` | Request completed successfully. |
| `400 Bad Request` | Missing fields, invalid vehicle type, or duplicate vehicle. |
| `404 Not Found` | Vehicle plate is not parked or static resource does not exist. |
| `409 Conflict` | The parking lot is full. |
| `405 Method Not Allowed` | Endpoint received a method other than `POST` or `GET`. |
| `503 Service Unavailable` | Entry or exit request was interrupted. |

## Parking and Billing Rules

Parking duration is measured in seconds for this live demonstration. Every 10 seconds represents one billed hour.

The fee is calculated as:

```text
billed hours = max(1, ceil(duration seconds / 10))
fee = base rate + (billed hours - 1) × hourly rate
```

### Vehicle Rates

| Vehicle | Base Rate | Hourly Rate | Additional Rule |
| --- | ---: | ---: | --- |
| Bike | ₹20 | ₹10/hour | None |
| Car | ₹50 | ₹25/hour | None |
| Truck | ₹100 | ₹50/hour | Plus ₹30 surcharge |

Example calculations:

- Bike after 1-10 seconds: ₹20.
- Car after 11-20 seconds: ₹75.
- Truck after 21-30 seconds: ₹100 + ₹50 + ₹30 = ₹180.

The same polymorphic `calculateFee(long durationSeconds)` contract is used for live estimates and final checkout receipts.

## Concurrency and Thread Safety

The backend uses two fixed executor pools:

- Entry pool: 3 threads.
- Exit pool: 3 threads.

Entries and exits run under separate thread names:

- `Entry-Thread-*`
- `Exit-Thread-*`

A fair `ReentrantLock` protects slot assignment, vehicle lookup, slot release, and revenue updates. This prevents concurrent entry and exit operations from corrupting parking state.

`ConcurrentHashMap` structures track occupied slots and plate-to-slot mappings. Thread identities are included in activity logs for demonstration.

The parking-full exception is checked and is translated to HTTP `409 Conflict` by the entry handler.

## Frontend Behavior

The frontend is responsible for:

- Rendering live capacity and revenue KPIs.
- Building color-coded parking slot tiles.
- Showing occupied vehicle plates and estimated fees.
- Prefilling checkout from an occupied slot.
- Showing success and error toast messages.
- Displaying the latest checkout receipt.
- Rendering the latest 30 thread activity entries.
- Polling `/api/status` every two seconds.
- Dispatching parallel entry requests in the simulation.

The layout is responsive across desktop, tablet, and mobile widths.

## Testing the Workflow

Run the following PowerShell sequence:

1. Compile and start the server.
2. Open `http://localhost:8080`.
3. Enter `KA01AB1234` and choose `CAR`.
4. Submit **Park Vehicle**.
5. Confirm the slot grid shows one occupied slot.
6. Click the occupied slot.
7. Submit **Checkout & Calculate Fee**.
8. Confirm the slot becomes available and the receipt appears.
9. Select **Simulate Concurrent Traffic**.
10. Confirm the logs show multiple entry thread names and at least one parking-full response when capacity is exhausted.

## Troubleshooting

### Port 8080 is already in use

Stop the existing Java process or change the port in `ParkingLotServer.java`:

```java
HttpServer.create(new InetSocketAddress(8080), 0)
```

and update `API_BASE` in `frontend/app.js` if necessary.

### Frontend cannot reach the backend

Confirm the server is running, then open:

```text
http://localhost:8080/api/status
```

Do not open the dashboard directly through `file://` when testing API integration. Use `http://localhost:8080`.

### CSS or JavaScript does not load

Restart the server from the project root that contains:

```text
frontend/index.html
frontend/styles.css
frontend/app.js
```

Then refresh `http://localhost:8080`.

### Vehicle is already parked

The backend rejects duplicate license plates. Check out the existing vehicle before parking it again.

### Parking lot is full

The lot has 12 slots. Check out an occupied vehicle or wait for one of the 12 slots to become available.

## Limitations

- Parking state is stored only in memory and is reset when the server stops.
- No database or authentication system is included.
- Duration is simulated in seconds for presentation purposes.
- Activity logs retain the latest 30 entries.
- The JSON parser is intentionally small and supports the simple API request fields used by this project.
- All static and API traffic runs on localhost in the current configuration.
