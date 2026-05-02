# EvalCore Backend

**Author:** Kota Shashidhar Reddy  
**Roll No:** RA2311003020804  
**GitHub:** [codedbyshashi](https://github.com/codedbyshashi)

---

## Overview

EvalCore is a production-grade Spring Boot backend built for a campus hiring evaluation.  
It features a fully asynchronous structured logging middleware, a 0/1 Knapsack vehicle scheduling optimiser, and clean layered architecture.

---

## Project Structure

```
src/main/java/com/shashi/evalcore/
├── config/
│   ├── AppBeans.java             ← RestTemplate + async executor beans
│   └── ExternalApiConfig.java    ← All external API coordinates
├── middleware/
│   ├── TraceLogger.java          ← Public log(stack, level, pkg, msg) API
│   ├── TokenVault.java           ← Auth token cache (thread-safe)
│   └── LogDispatcher.java        ← Async HTTP dispatch with retry + back-off
├── exception/
│   ├── EvalCoreException.java
│   ├── InvalidLogAttributeException.java
│   └── ExternalApiException.java
├── domain/
│   ├── LogPayload.java
│   ├── AuthCredentials.java
│   └── SchedulerResult.java
├── controller/
│   ├── PingController.java       ← /test, /error, /db-check
│   └── VehicleSchedulerController.java  ← /scheduler/{depotId}
├── service/
│   ├── VehicleSchedulerService.java
│   ├── KnapsackEngine.java       ← Pure 0/1 DP, O(n×W)
│   └── dto/
│       ├── DepotDto.java
│       └── VehicleTaskDto.java
├── repository/
│   └── DepotVehicleRepository.java  ← Mock data store
├── handler/
│   └── GlobalFaultHandler.java   ← Centralised exception → JSON mapping
└── EvalCoreApplication.java
```

---

## Setup & Running

### Prerequisites
- Java 17+
- Maven 3.8+

### Steps

```bash
# 1. Clone / navigate to project root
cd RA2311003020804

# 2. Build
mvn clean package -DskipTests

# 3. Run
mvn spring-boot:run
```

The server starts on **http://localhost:8080**

---

## How Logging Works

Every API request passes through `TraceLogger`, which:

1. **Validates** the `stack`, `level`, and `package` against strict allow-lists
2. **Echoes** to the local SLF4J logger (visible in console immediately)
3. **Delegates** to `LogDispatcher` which runs on a dedicated `log-dispatch-*` thread pool
4. **Dispatches** the payload to the external Logs API with:
   - A unique UUID `requestId`
   - An ISO-8601 `timestamp`
   - Bearer auth token (from `TokenVault` cache)
   - Up to **2 retries** with exponential back-off (300ms → 600ms)
   - Automatic token re-fetch on 401

```
Controller calls:
  tracer.log("backend", "info", "controller", "GET /test received")

TraceLogger validates → logs locally → calls LogDispatcher.dispatchAsync()

LogDispatcher (async thread):
  TokenVault.acquireToken() → POST /logs with Bearer token
  On failure: retry (up to 2×) with 300ms/600ms back-off
  On 401: invalidate token → re-authenticate → retry once
```

### Valid Attribute Values

| Attribute | Allowed Values |
|-----------|---------------|
| `stack`   | `backend` |
| `level`   | `debug`, `info`, `warn`, `error`, `fatal` |
| `package` | `controller`, `service`, `repository`, `handler`, `route`, `db`, `cache`, `domain` |

---

## API Reference

### GET /test
Health check.
```json
{
  "status": "UP",
  "message": "EvalCore backend is operational",
  "timestamp": "2024-05-08T10:00:00Z"
}
```

---

### GET /error
Simulates a controlled 500 failure to verify error handling.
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

### GET /db-check
Simulates a database connectivity probe.
```json
{
  "dbStatus": "CONNECTED",
  "pingMs": 80,
  "timestamp": "2024-05-08T10:00:02Z"
}
```

---

### GET /scheduler/{depotId}
Runs the 0/1 Knapsack optimiser for a depot. Valid IDs: `D01`, `D02`, `D03`.

**Example: GET /scheduler/D01**
```json
{
  "depotId": "D01",
  "selectedVehicles": ["V-102", "V-103", "V-105"],
  "totalMechanicHoursUsed": 10,
  "totalImpact": 22,
  "capacityLimit": 12
}
```

---

## Sample Console Logs

```
[INFO ] [TRACE] stack=backend level=info package=controller | GET /scheduler/D01 — received scheduling request
[INFO ] [TRACE] stack=backend level=debug package=route | Routing depotId=D01 to VehicleSchedulerService
[INFO ] [TRACE] stack=backend level=info package=service | Starting vehicle scheduling for depotId=D01
[INFO ] [TRACE] stack=backend level=debug package=repository | Querying depot record for depotId=D01
[INFO ] [TRACE] stack=backend level=info package=db | Depot loaded: name=Northern Hub capacity=12h
[INFO ] [TRACE] stack=backend level=debug package=repository | Fetching vehicle tasks for depotId=D01
[INFO ] [TRACE] stack=backend level=info package=service | Loaded 5 candidate tasks for depot=Northern Hub
[INFO ] [TRACE] stack=backend level=info package=service | Running 0/1 Knapsack DP — tasks=5 capacity=12h
[INFO ] [TRACE] stack=backend level=info package=service | Scheduling complete for depotId=D01 | selected=3 tasks | hoursUsed=10/12 | totalImpact=22
[INFO ] [TRACE] stack=backend level=info package=controller | GET /scheduler/D01 — returning 3 scheduled tasks | impact=22 | hoursUsed=10/12
[INFO ] [LogDispatcher] Log accepted. requestId=a3c1f8b2-... status=200 OK
```

---

## Screenshots Instructions

Use any REST client (curl, Postman, Insomnia, Bruno):

1. **Healthy response:**
   ```
   curl -X GET http://localhost:8080/test
   ```
   Screenshot: response body + `200 OK` status + response time in ms.

2. **Error simulation:**
   ```
   curl -X GET http://localhost:8080/error
   ```
   Screenshot: `500` status + JSON error envelope.

3. **Scheduler optimisation:**
   ```
   curl -X GET http://localhost:8080/scheduler/D01
   curl -X GET http://localhost:8080/scheduler/D02
   curl -X GET http://localhost:8080/scheduler/D03
   ```
   Screenshot: selected vehicles + impact scores + response time.

4. **Invalid depot (404):**
   ```
   curl -X GET http://localhost:8080/scheduler/D99
   ```
   Screenshot: `404` error envelope from `GlobalFaultHandler`.

5. **Console log panel** showing `[TRACE]` entries for each request.

---

## Configuration

All externally-configurable values live in `src/main/resources/application.yml`:

```yaml
eval.api.base-url: http://20.244.56.144/evaluation-service
candidate.email: kk8445@srmist.edu.in
candidate.roll-no: RA2311003020804
logging-dispatch.core-pool-size: 2
```

No tokens, secrets, or credentials are hardcoded anywhere in Java source.
