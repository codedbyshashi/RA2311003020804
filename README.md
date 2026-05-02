# EvalCore — Spring Boot Backend

**Author:** Kota Shashidhar Reddy &nbsp;|&nbsp; **Roll No:** RA2311003020804  
**GitHub:** [codedbyshashi](https://github.com/codedbyshashi)

---

## Overview

EvalCore is a Spring Boot backend built for a campus hiring evaluation.  
It focuses on building a clean backend with logging, scheduling, and proper error handling.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Runtime | Java 17 |
| Framework | Spring Boot 3 |
| Build | Maven 3.8+ |
| HTTP Client | Spring `RestTemplate` |
| Async Execution | `ThreadPoolTaskExecutor` (Spring) |
| Logging | SLF4J + custom `TraceLogger` middleware |

---

## Project Structure

```
src/main/java/com/shashi/evalcore/
├── config/
│   ├── AppBeans.java              ← RestTemplate + async executor beans
│   └── ExternalApiConfig.java     ← External API coordinates (base URL, endpoints)
├── middleware/
│   ├── TraceLogger.java           ← Public log(stack, level, pkg, msg) API
│   ├── TokenVault.java            ← Thread-safe auth token cache with 401 recovery
│   └── LogDispatcher.java         ← Async HTTP dispatch with retry + exponential back-off
├── exception/
│   ├── EvalCoreException.java
│   ├── InvalidLogAttributeException.java
│   └── ExternalApiException.java
├── domain/
│   ├── LogPayload.java
│   ├── AuthCredentials.java
│   └── SchedulerResult.java
├── controller/
│   ├── PingController.java        ← GET /test, GET /error
│   └── VehicleSchedulerController.java  ← GET /scheduler/{depotId}
├── service/
│   ├── VehicleSchedulerService.java
│   ├── KnapsackEngine.java        ← Pure 0/1 DP, O(n × W)
│   └── dto/
│       ├── DepotDto.java
│       └── VehicleTaskDto.java
├── repository/
│   └── DepotVehicleRepository.java  ← Mock in-memory data store
├── handler/
│   └── GlobalFaultHandler.java    ← Centralised exception → structured JSON mapping
└── EvalCoreApplication.java
```

---

## Features

- **Asynchronous Logging Middleware** — every request is traced and dispatched to an external Logs API on a dedicated thread pool, without blocking the HTTP response.
- **Token-Based Auth** — `TokenVault` handles credential resolution, bearer token caching, and automatic re-authentication on 401, with double-checked locking for thread safety.
- **0/1 Knapsack Scheduler** — `KnapsackEngine` runs classic bottom-up DP (`O(n × W)`) to select the optimal subset of vehicle tasks that maximise impact within mechanic-hour capacity.
- **Centralised Error Handling** — `GlobalFaultHandler` maps all exceptions to a consistent JSON error envelope with HTTP status codes.
- **Structured Trace Logs** — `TraceLogger` validates every log attribute against strict allow-lists before local echo and async external dispatch.

---

## API Endpoints

### `GET /test`
Health check to verify the server is running.

**Response `200 OK`:**
```json
{
  "status": "UP",
  "message": "EvalCore backend is operational",
  "timestamp": "2024-05-08T10:00:00Z"
}
```

---

### `GET /scheduler/{depotId}`
Runs the 0/1 Knapsack optimiser for the given depot. Valid depot IDs: `D01`, `D02`, `D03`.  
Returns the optimal vehicle subset that maximises impact within the depot's mechanic-hour capacity.

**Example — `GET /scheduler/D01` — Response `200 OK`:**
```json
{
  "depotId": "D01",
  "selectedVehicles": ["V-102", "V-103", "V-105"],
  "totalMechanicHoursUsed": 10,
  "totalImpact": 22,
  "capacityLimit": 12
}
```

**Invalid depot — `GET /scheduler/D99` — Response `404 Not Found`:**
```json
{
  "timestamp": "2024-05-08T10:00:03Z",
  "status": 404,
  "error": "Not Found",
  "detail": "Depot not found: D99",
  "path": "/scheduler/D99"
}
```

---

### `GET /error`
Deliberately triggers a controlled `500` failure to verify that `GlobalFaultHandler` produces a well-formed error envelope.

**Response `500 Internal Server Error`:**
```json
{
  "timestamp": "2024-05-08T10:00:01Z",
  "status": 500,
  "error": "Internal Server Error",
  "detail": "This is a simulated failure — error handling is working correctly.",
  "path": "/error"
}
```

---

## Screenshots

### Health Check — `GET /test`
![Test API](./pics/test.png)

---

### Scheduler Output — `GET /scheduler/D01`
![Scheduler Output](./pics/scheduler.png)

---

### Scheduler Output — `GET /scheduler/D02`
![Scheduler Output 2](./pics/scheduler2.png)

---

### Error Handling — `GET /error`
![Error Handling](./pics/errorHandling.png)

---

### Invalid Depot — `GET /scheduler/D99`
![Invalid Depot](./pics/invalidDepot.png)

---

## Logging Middleware

Every API call passes through the `TraceLogger → LogDispatcher → TokenVault` pipeline.

### How It Works

```
Controller calls:
  tracer.log("backend", "info", "controller", "GET /test received")

TraceLogger:
  1. Validates stack / level / package against strict allow-lists
  2. Echoes to local SLF4J logger (visible in console immediately)
  3. Delegates to LogDispatcher.dispatchAsync() — non-blocking

LogDispatcher (dedicated thread pool):
  TokenVault.acquireToken()
    → If no token cached: resolve credentials → POST /auth → cache token
  POST /logs with Bearer token + UUID requestId + ISO-8601 timestamp
  On failure: retry up to 2× with exponential back-off (300 ms → 600 ms)
  On 401: invalidate token → re-authenticate → retry once
```

### Valid Attribute Values

| Attribute | Allowed Values |
|---|---|
| `stack` | `backend` |
| `level` | `debug`, `info`, `warn`, `error`, `fatal` |
| `package` | `controller`, `service`, `repository`, `handler`, `route`, `db`, `cache`, `domain` |

Any value outside these sets throws `InvalidLogAttributeException` and returns `400 Bad Request`.

### Sample Console Trace

```
[TRACE] stack=backend level=info  package=controller  | GET /scheduler/D01 — received scheduling request
[TRACE] stack=backend level=debug package=repository  | Querying depot record for depotId=D01
[TRACE] stack=backend level=info  package=db          | Depot loaded: name=Northern Hub capacity=12h
[TRACE] stack=backend level=debug package=repository  | Fetching vehicle tasks for depotId=D01
[TRACE] stack=backend level=info  package=service     | Running 0/1 Knapsack DP — tasks=5 capacity=12h
[TRACE] stack=backend level=info  package=service     | Scheduling complete — selected=3 hoursUsed=10/12 impact=22
[LogDispatcher] Log accepted. requestId=a3c1f8b2-... status=200 OK
```

---

## Known Limitations

### External Logging API — Credential Registration

The external Logs API requires a `clientID` and `clientSecret` that are issued **once** via `POST /register`.

- On **first run**, `TokenVault` calls `/register` with the candidate's details and prints the credentials to the console. These must be saved to `application.properties` before the next run.
- If `/register` is called again for the same candidate, the API returns **`409 Conflict`**. This is expected — it means the candidate is already registered. It is not a bug.
- Once valid credentials are added to `application.properties`, the app skips `/register` entirely and goes straight to `/auth` to get a bearer token.
- The async dispatch, retry logic (up to 2× with 300 ms / 600 ms back-off), and 401 token refresh are all implemented correctly.
- **If credentials are missing or the external API is unreachable**, logs will not be sent externally. Local console tracing (`[TRACE]` lines) still works — the internal logging pipeline is functional.

**Add credentials here:**
```properties
candidate.client-id=<your-clientID>
candidate.client-secret=<your-clientSecret>
```

> No credentials or secrets are hardcoded in any Java source file.

---

## How to Run

### Prerequisites
- Java 17+
- Maven 3.8+

### Steps

```bash
# 1. Navigate to the project root
cd RA2311003020804

# 2. Build
mvn clean package -DskipTests

# 3. Run
mvn spring-boot:run
```

The server starts on **`http://localhost:8081`**.

### Quick Smoke Test

```bash
curl http://localhost:8081/test
curl http://localhost:8081/scheduler/D01
curl http://localhost:8081/scheduler/D02
curl http://localhost:8081/scheduler/D03
curl http://localhost:8081/error
curl http://localhost:8081/scheduler/D99
```
