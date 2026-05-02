# Notification System Design

> **Author:** Kota Shashidhar Reddy | Roll: RA2311003020804  
> **Project:** EvalCore Backend — Campus Placement Notification System

---

## Stage 1 — REST API Layer

### Architecture Overview (Text Diagram)

```
Client (Mobile / Web)
        │
        ▼
  ┌─────────────────┐
  │   API Gateway   │  ← rate limiting, auth header validation
  └────────┬────────┘
           │
     ┌─────▼──────┐
     │ Controllers │  ← request validation, response shaping
     └─────┬──────┘
           │
     ┌─────▼──────┐
     │  Services   │  ← business rules, orchestration
     └─────┬──────┘
           │
     ┌─────▼──────┐
     │ Repository  │  ← DB abstraction, query execution
     └─────┬──────┘
           │
     ┌─────▼──────┐
     │ PostgreSQL  │
     └────────────┘
```

### API Endpoints

#### POST /notifications
Creates a new placement notification.

**Request:**
```json
{
  "type": "PLACEMENT",
  "title": "Google On-Campus Drive — 2024 Batch",
  "body": "Registration opens at 9 AM IST on 10 May 2024.",
  "targetBatch": 2024,
  "scheduledAt": "2024-05-10T03:30:00Z"
}
```

**Response (201 Created):**
```json
{
  "notificationId": "ntf-8a3f2c91",
  "type": "PLACEMENT",
  "status": "QUEUED",
  "createdAt": "2024-05-08T10:00:00Z"
}
```

---

#### GET /notifications?page=0&size=20&type=PLACEMENT
Retrieves paginated notifications filtered by type.

**Response (200 OK):**
```json
{
  "page": 0,
  "size": 20,
  "totalElements": 143,
  "notifications": [
    {
      "notificationId": "ntf-8a3f2c91",
      "type": "PLACEMENT",
      "title": "Google On-Campus Drive",
      "readStatus": false,
      "createdAt": "2024-05-08T10:00:00Z"
    }
  ]
}
```

---

#### PATCH /notifications/{id}/read
Marks a notification as read.

**Response (200 OK):**
```json
{
  "notificationId": "ntf-8a3f2c91",
  "readStatus": true,
  "updatedAt": "2024-05-08T11:00:00Z"
}
```

---

## Stage 2 — PostgreSQL Schema

### Table: `notifications`

```sql
CREATE TABLE notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type            VARCHAR(20)  NOT NULL,   -- PLACEMENT | RESULT | EVENT
    title           VARCHAR(200) NOT NULL,
    body            TEXT         NOT NULL,
    target_batch    INT,                      -- NULL means all batches
    is_read         BOOLEAN      NOT NULL DEFAULT FALSE,
    scheduled_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
```

### Table: `notification_recipients`

```sql
CREATE TABLE notification_recipients (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id UUID         NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    student_roll    VARCHAR(20)  NOT NULL,
    delivered_at    TIMESTAMPTZ,
    read_at         TIMESTAMPTZ
);
```

### Scaling Issues at This Stage

| Issue | Root Cause | Impact |
|-------|-----------|--------|
| Full-table scans on `type` | No index on `type` column | Slow queries as rows grow |
| N+1 recipient lookups | Fetching recipients per notification in a loop | O(n) extra round-trips |
| Lock contention | Bulk `is_read` updates lock many rows simultaneously | Throughput degradation |
| No soft deletes | Hard deletes make audit trails impossible | Data loss risk |

---

## Stage 3 — Query Optimisation & Indexing

### The Slow Query Problem

**Without an index, this query scans every row:**

```sql
-- Slow: sequential scan on 500k rows
SELECT * FROM notifications
WHERE type = 'PLACEMENT'
  AND created_at >= NOW() - INTERVAL '7 days'
ORDER BY created_at DESC;
```

**EXPLAIN output (before index):**
```
Seq Scan on notifications  (cost=0.00..18420.00 rows=500000)
  Filter: ((type = 'PLACEMENT') AND (created_at >= (now() - '7 days'::interval)))
Planning time: 0.8 ms   Execution time: 1240 ms
```

### Composite Index Addition

```sql
-- Composite index: filters type first (high selectivity), then prunes by date
CREATE INDEX idx_notifications_type_created
    ON notifications (type, created_at DESC);
```

**EXPLAIN output (after index):**
```
Index Scan using idx_notifications_type_created on notifications
  Index Cond: ((type = 'PLACEMENT') AND (created_at >= (now() - '7 days'::interval)))
Planning time: 0.4 ms   Execution time: 3 ms
```

**Improvement: ~413× faster.**

### Query — Last 7 Days Placement Notifications

```sql
-- Fetch paginated placement notifications from the last 7 days
SELECT
    id,
    title,
    body,
    is_read,
    scheduled_at,
    created_at
FROM notifications
WHERE type       = 'PLACEMENT'
  AND created_at >= NOW() - INTERVAL '7 days'
ORDER BY created_at DESC
LIMIT  20
OFFSET 0;
```

---

## Stage 4 — Caching, Pagination & Real-Time Delivery

### Redis Caching Strategy

```
Request → Check Redis cache (TTL: 5 min)
               │
       ┌───────┴────────┐
    HIT│                │MISS
       ▼                ▼
  Return cached     Query PostgreSQL
  response          └─→ Store in Redis
                    └─→ Return response
```

**Cache key pattern:** `notif:list:{type}:page:{page}:size:{size}`

**Invalidation trigger:** Any write (INSERT/UPDATE) to `notifications` publishes a Redis Pub/Sub message that invalidates matching keys.

**Trade-offs:**

| Benefit | Cost |
|---------|------|
| Sub-ms read latency for hot lists | Stale data window up to TTL |
| Offloads DB from repeated queries | Extra memory per cached set |
| Horizontal scale with Redis Cluster | Cache stampede on cold start |

### Pagination Design

- **Cursor-based** (preferred for real-time feeds) using `created_at + id` as the cursor:
  ```
  GET /notifications?after=2024-05-08T10:00:00Z_ntf-8a3f2c91&size=20
  ```
- **Offset-based** supported for admin dashboards where total count matters.

### WebSocket — Real-Time Push

```
Student Browser  ←──── WebSocket (STOMP/SockJS) ────── Spring Boot
                                                              │
                                                    Notification Service
                                                              │
                                            ┌─────────────── ┘
                                        Kafka Consumer
                                   (subscribes to topic: campus.notifications)
```

**Flow:**
1. Admin creates notification → published to Kafka topic
2. Kafka consumer processes and persists to PostgreSQL
3. Consumer broadcasts to WebSocket topic `/topic/notifications/{batchYear}`
4. Connected students receive the push instantly without polling

---

## Stage 5 — Async Queue Processing with Kafka

### The Problem with Synchronous Loops

```java
// ❌ Anti-pattern: sends 5000 emails in a blocking loop
for (Student student : allStudents) {
    emailService.send(student.getEmail(), notification);  // blocks per student
}
// Total time ≈ 5000 × 200ms = ~16 minutes — completely unusable
```

### Kafka-Based Solution

```
Admin API ──POST──► Notification Service
                          │
                    Publish to Kafka
                    topic: campus.notifications
                          │
               ┌──────────┴──────────────┐
          Consumer Group A          Consumer Group B
         (Email Dispatcher)        (Push Notification)
               │                         │
          Sends emails              Sends FCM push
          (async, parallel)         (async, parallel)
```

**Retry Mechanism:**
```
Delivery attempt 1 → fails
       │
       ▼ (wait 1s)
Delivery attempt 2 → fails
       │
       ▼ (wait 4s)
Delivery attempt 3 → fails
       │
       ▼
Dead Letter Topic: campus.notifications.dlq
  → Manual review / re-queue after fix
```

**Kafka configuration:**
```yaml
kafka:
  bootstrap-servers: localhost:9092
  producer:
    topic: campus.notifications
    acks: all           # wait for all replicas to confirm
    retries: 3
  consumer:
    group-id: notification-dispatcher
    auto-offset-reset: earliest
    max-poll-records: 50
```

---

## Stage 6 — Priority Inbox with Max-Heap

### Priority Definition

| Type | Priority Value |
|------|---------------|
| PLACEMENT | 3 (highest) |
| RESULT    | 2 |
| EVENT     | 1 (lowest)  |

### Max-Heap Approach

```java
// Comparator: higher priority wins; within same priority, newer timestamp wins
Comparator<Notification> priorityComparator = Comparator
    .comparingInt(Notification::getPriorityValue).reversed()
    .thenComparing(Notification::getCreatedAt, Comparator.reverseOrder());

PriorityQueue<Notification> priorityInbox =
    new PriorityQueue<>(priorityComparator);
```

**Example inbox order given mixed notifications:**

```
Input (insertion order):
  EVENT   "Alumni Talk"        created: 10:00
  RESULT  "Semester 5 Results" created: 09:00
  PLACEMENT "Infosys Drive"    created: 08:00
  PLACEMENT "Google Drive"     created: 11:00

Output (heap-sorted for display):
  1. PLACEMENT "Google Drive"     — priority=3, newest
  2. PLACEMENT "Infosys Drive"    — priority=3, older
  3. RESULT    "Semester 5"       — priority=2
  4. EVENT     "Alumni Talk"      — priority=1
```

**SQL equivalent for server-side priority sorting:**

```sql
SELECT *,
    CASE type
        WHEN 'PLACEMENT' THEN 3
        WHEN 'RESULT'    THEN 2
        WHEN 'EVENT'     THEN 1
        ELSE 0
    END AS priority_rank
FROM notifications
WHERE student_roll = $1
ORDER BY priority_rank DESC, created_at DESC
LIMIT 20;
```

---

## Why Middleware Logging?

The logging system is implemented as middleware (not scattered `System.out.println` calls) for these reasons:

1. **Single Responsibility** — business logic never owns I/O concerns.
2. **Uniformity** — every log entry has the same schema (requestId, timestamp, stack, level, package).
3. **Observability** — structured logs feed directly into log aggregation systems (ELK, Datadog) without parsing.
4. **Async Isolation** — the `@Async` dispatch pool ensures that a slow external Logs API never degrades API response times.
5. **Retry Safety** — transient failures are handled transparently; the business layer is completely unaware.

---

## Scalability Considerations

| Layer | Strategy |
|-------|----------|
| API tier | Horizontal pod scaling behind a load balancer |
| Database | Read replicas for queries; primary only for writes |
| Cache | Redis Cluster with consistent hashing |
| Messaging | Kafka partitions by `batchYear` for parallel consumption |
| Logging | Async dispatch pool — log volume never impacts API latency |
| Priority inbox | Max-heap computed client-side or via SQL `CASE WHEN` for DB-side sorting |
