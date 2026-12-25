// Idempotent MongoDB bootstrap for every service database.
//
// Run once the replica set is initiated (see infra/docker-compose.yml, service "mongo-init"):
//   mongosh --host mongo:27017 --quiet /scripts/init-schema.js
//
// Safe to re-run: collections are created or updated with collMod, and createIndex is a no-op
// when the same index already exists. Index names must match the @Indexed/@CompoundIndex names in
// the Java code (for example "processedAt_ttl" and "status_createdAt").

const STRICT = { validationLevel: "strict", validationAction: "error" };

// Creates the collection if missing, otherwise updates its validator, then creates its indexes.
function ensureCollection(dbName, name, validator, indexes) {
  const database = db.getSiblingDB(dbName);
  const exists = database.getCollectionInfos({ name: name }).length > 0;
  if (exists) {
    database.runCommand({ collMod: name, validator: validator, ...STRICT });
  } else {
    database.createCollection(name, { validator: validator, ...STRICT });
  }
  const coll = database.getCollection(name);
  (indexes || []).forEach((idx) => coll.createIndex(idx.keys, { name: idx.name, ...(idx.options || {}) }));
  print(`ok  ${dbName}.${name}`);
}

// Shorthand for $jsonSchema validators.
const schema = (required, properties) => ({
  $jsonSchema: { bsonType: "object", required: required, properties: properties },
});

const ID_STRING = { bsonType: "string" };
const TIMESTAMP = { bsonType: "date" };
const MONEY = { bsonType: ["int", "long"], minimum: 0 };
const STATUS = (values) => ({ bsonType: "string", enum: values });

// Outbox and idempotency collections, identical in every service database.
function ensureCommonCollections(dbName) {
  ensureCollection(dbName, "outbox",
    schema(["topic", "messageKey", "eventType", "payload", "status", "createdAt"], {
      topic: ID_STRING,
      messageKey: ID_STRING,
      eventType: ID_STRING,
      payload: ID_STRING,
      status: STATUS(["PENDING", "SENT", "FAILED"]),
      attempts: { bsonType: ["int", "long"], minimum: 0 },
      createdAt: TIMESTAMP,
      sentAt: TIMESTAMP,
    }),
    [{ name: "status_createdAt", keys: { status: 1, createdAt: 1 } }]);

  ensureCollection(dbName, "processed_events",
    schema(["_id", "processedAt"], { processedAt: TIMESTAMP }),
    [{ name: "processedAt_ttl", keys: { processedAt: 1 }, options: { expireAfterSeconds: 2592000 } }]);
}

// ---------------------------------------------------------------- auth_db
ensureCollection("auth_db", "users",
  schema(["email", "passwordHash", "roles", "enabled"], {
    email: ID_STRING,
    passwordHash: ID_STRING,
    roles: { bsonType: "array", minItems: 1, items: STATUS(["ADMIN", "MANAGER", "HOUSEKEEPING_STAFF", "MAINTENANCE_STAFF", "RESIDENT"]) },
    enabled: { bsonType: "bool" },
  }),
  [{ name: "email_unique", keys: { email: 1 }, options: { unique: true } }]);
ensureCollection("auth_db", "refresh_tokens",
  schema(["userId", "tokenHash", "expiresAt", "revoked"], {
    userId: ID_STRING,
    tokenHash: ID_STRING,
    expiresAt: TIMESTAMP,
    revoked: { bsonType: "bool" },
  }),
  [
    { name: "userId", keys: { userId: 1 } },
    { name: "tokenHash_unique", keys: { tokenHash: 1 }, options: { unique: true } },
    { name: "expiresAt_ttl", keys: { expiresAt: 1 }, options: { expireAfterSeconds: 0 } },
  ]);
ensureCommonCollections("auth_db");

// ---------------------------------------------------------------- room_db
ensureCollection("room_db", "rooms",
  schema(["code", "name", "floor", "type", "capacity", "active"], {
    code: ID_STRING,
    name: ID_STRING,
    floor: { bsonType: ["int", "long"] },
    type: STATUS(["SINGLE", "DOUBLE", "DORM"]),
    capacity: { bsonType: ["int", "long"], minimum: 1 },
    active: { bsonType: "bool" },
  }),
  [{ name: "code_unique", keys: { code: 1 }, options: { unique: true } }]);

ensureCollection("room_db", "beds",
  schema(["roomId", "bedNumber", "status"], {
    roomId: ID_STRING,
    bedNumber: ID_STRING,
    status: STATUS(["AVAILABLE", "OCCUPIED", "MAINTENANCE"]),
    currentResidentId: ID_STRING,
  }),
  [
    { name: "room_bed_unique", keys: { roomId: 1, bedNumber: 1 }, options: { unique: true } },
    { name: "status_room", keys: { status: 1, roomId: 1 } },
    {
      // One resident can hold at most one bed.
      name: "resident_one_bed",
      keys: { currentResidentId: 1 },
      options: { unique: true, partialFilterExpression: { currentResidentId: { $exists: true, $type: "string" } } },
    },
  ]);

ensureCollection("room_db", "bed_allocations",
  schema(["bedId", "residentId", "status", "allocatedAt"], {
    bedId: ID_STRING,
    residentId: ID_STRING,
    status: STATUS(["ACTIVE", "RELEASED"]),
    allocatedAt: TIMESTAMP,
    releasedAt: TIMESTAMP,
  }),
  [
    {
      // Database-level guarantee: a bed can have at most one ACTIVE allocation.
      name: "bed_one_active",
      keys: { bedId: 1 },
      options: { unique: true, partialFilterExpression: { status: "ACTIVE" } },
    },
    { name: "resident_history", keys: { residentId: 1, allocatedAt: -1 } },
  ]);
ensureCommonCollections("room_db");

// ---------------------------------------------------------------- resident_db
ensureCollection("resident_db", "residents",
  schema(["firstName", "lastName", "phone", "status"], {
    firstName: ID_STRING,
    lastName: ID_STRING,
    phone: ID_STRING,
    email: ID_STRING,
    status: STATUS(["REGISTERED", "ASSIGNED", "CHECKED_IN", "CHECKED_OUT"]),
    roomId: ID_STRING,
    bedId: ID_STRING,
    userId: ID_STRING,
  }),
  [
    { name: "status", keys: { status: 1 } },
    { name: "room", keys: { roomId: 1 } },
    { name: "userId_unique", keys: { userId: 1 }, options: { unique: true, sparse: true } },
  ]);
ensureCollection("resident_db", "resident_history",
  schema(["residentId", "event", "at"], { residentId: ID_STRING, event: ID_STRING, at: TIMESTAMP }),
  [{ name: "resident_timeline", keys: { residentId: 1, at: -1 } }]);
ensureCollection("resident_db", "saga_instances",
  schema(["type", "residentId", "step", "status"], {
    type: STATUS(["ASSIGN_AND_CHECK_IN", "CHECK_OUT"]),
    residentId: ID_STRING,
    step: ID_STRING,
    status: STATUS(["RUNNING", "COMPLETED", "COMPENSATED", "FAILED"]),
  }),
  [{ name: "status_updated", keys: { status: 1, updatedAt: 1 } }]);
ensureCommonCollections("resident_db");

// ---------------------------------------------------------------- attendance_db
ensureCollection("attendance_db", "attendance",
  schema(["residentId", "date", "status"], {
    residentId: ID_STRING,
    date: { bsonType: "string", pattern: "^\\d{4}-\\d{2}-\\d{2}$" },
    status: STATUS(["PRESENT", "ABSENT", "LEAVE"]),
    markedBy: ID_STRING,
  }),
  [
    { name: "resident_day_unique", keys: { residentId: 1, date: 1 }, options: { unique: true } },
    { name: "date_status", keys: { date: 1, status: 1 } },
  ]);
ensureCommonCollections("attendance_db");

// ---------------------------------------------------------------- payment_db
ensureCollection("payment_db", "rent_invoices",
  schema(["residentId", "billingMonth", "amountDueMinor", "amountPaidMinor", "balanceMinor", "status"], {
    residentId: ID_STRING,
    billingMonth: { bsonType: "string", pattern: "^\\d{4}-\\d{2}$" },
    amountDueMinor: MONEY,
    amountPaidMinor: MONEY,
    balanceMinor: { bsonType: ["int", "long"] },
    dueDate: TIMESTAMP,
    status: STATUS(["PENDING", "PARTIAL", "PAID", "OVERDUE"]),
  }),
  [
    // Duplicate rent prevention: one invoice per resident per billing month.
    { name: "resident_month_unique", keys: { residentId: 1, billingMonth: 1 }, options: { unique: true } },
    { name: "status_due", keys: { status: 1, dueDate: 1 } },
  ]);
ensureCollection("payment_db", "payments",
  schema(["invoiceId", "residentId", "amountMinor", "method", "receiptNo", "idempotencyKey", "receivedAt"], {
    invoiceId: ID_STRING,
    residentId: ID_STRING,
    amountMinor: { bsonType: ["int", "long"], exclusiveMinimum: 0 },
    method: STATUS(["CASH", "UPI", "CARD", "BANK_TRANSFER", "CHEQUE"]),
    receiptNo: ID_STRING,
    idempotencyKey: ID_STRING,
    receivedAt: TIMESTAMP,
  }),
  [
    { name: "idempotency_unique", keys: { idempotencyKey: 1 }, options: { unique: true } },
    { name: "receipt_unique", keys: { receiptNo: 1 }, options: { unique: true } },
    { name: "invoice_payments", keys: { invoiceId: 1, receivedAt: 1 } },
  ]);
// One rent plan per resident: the monthly rent and the stay window used for proration.
ensureCollection("payment_db", "rent_plans",
  schema(["residentId", "monthlyRentMinor"], {
    residentId: ID_STRING,
    monthlyRentMinor: MONEY,
    startDate: { bsonType: "string", pattern: "^\\d{4}-\\d{2}-\\d{2}$" },
    endDate: { bsonType: "string", pattern: "^\\d{4}-\\d{2}-\\d{2}$" },
  }),
  [{ name: "resident_unique", keys: { residentId: 1 }, options: { unique: true } }]);
ensureCommonCollections("payment_db");

// ---------------------------------------------------------------- housekeeping_db
ensureCollection("housekeeping_db", "cleaning_tasks",
  schema(["roomId", "status", "priority"], {
    roomId: ID_STRING,
    roomCode: ID_STRING,
    assignedStaffId: ID_STRING,
    status: STATUS(["OPEN", "IN_PROGRESS", "COMPLETED", "CANCELLED"]),
    priority: STATUS(["LOW", "MEDIUM", "HIGH", "URGENT"]),
    scheduledFor: TIMESTAMP,
  }),
  [
    { name: "status_scheduled", keys: { status: 1, scheduledFor: 1 } },
    { name: "staff_status", keys: { assignedStaffId: 1, status: 1 } },
    // One active cleaning task per room. activeRoomKey is set only while the task is OPEN or IN_PROGRESS,
    // and is removed when it finishes, so a sparse unique index enforces "one active task per room".
    { name: "active_room_unique", keys: { activeRoomKey: 1 }, options: { unique: true, sparse: true } },
  ]);
ensureCommonCollections("housekeeping_db");

// ---------------------------------------------------------------- workorder_db
ensureCollection("workorder_db", "work_orders",
  schema(["ticketNo", "residentId", "category", "priority", "title", "status"], {
    ticketNo: ID_STRING,
    residentId: ID_STRING,
    roomId: ID_STRING,
    category: STATUS(["ELECTRICAL", "PLUMBING", "AC", "INTERNET", "FURNITURE"]),
    priority: STATUS(["LOW", "MEDIUM", "HIGH", "URGENT"]),
    title: ID_STRING,
    status: STATUS(["OPEN", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CLOSED", "CANCELLED"]),
    technicianId: ID_STRING,
  }),
  [
    { name: "ticket_unique", keys: { ticketNo: 1 }, options: { unique: true } },
    { name: "status_priority", keys: { status: 1, priority: 1 } },
    { name: "technician_status", keys: { technicianId: 1, status: 1 } },
    { name: "resident", keys: { residentId: 1 } },
  ]);
ensureCommonCollections("workorder_db");

// ---------------------------------------------------------------- staff_db
ensureCollection("staff_db", "staff",
  schema(["userId", "employeeCode", "name", "role", "active"], {
    userId: ID_STRING,
    employeeCode: ID_STRING,
    name: ID_STRING,
    role: STATUS(["ADMIN", "MANAGER", "HOUSEKEEPING_STAFF", "MAINTENANCE_STAFF"]),
    active: { bsonType: "bool" },
  }),
  [
    { name: "user_unique", keys: { userId: 1 }, options: { unique: true } },
    { name: "employeeCode_unique", keys: { employeeCode: 1 }, options: { unique: true } },
  ]);
ensureCollection("staff_db", "staff_assignments",
  schema(["staffId", "type", "refId", "assignedAt"], {
    staffId: ID_STRING,
    type: STATUS(["HOUSEKEEPING_TASK", "WORK_ORDER"]),
    refId: ID_STRING,
    assignedAt: TIMESTAMP,
    unassignedAt: TIMESTAMP,
  }),
  [{ name: "staff_history", keys: { staffId: 1, assignedAt: -1 } }]);
ensureCommonCollections("staff_db");

// ---------------------------------------------------------------- notification_db
ensureCollection("notification_db", "notifications",
  schema(["eventId", "recipient", "template", "status", "attempts"], {
    eventId: ID_STRING,
    recipient: ID_STRING,
    template: ID_STRING,
    status: STATUS(["SENT", "FAILED"]),
    attempts: { bsonType: ["int", "long"], minimum: 0 },
  }),
  [
    { name: "event_unique", keys: { eventId: 1, template: 1 }, options: { unique: true } },
    { name: "status_sent", keys: { status: 1, sentAt: -1 } },
  ]);
ensureCommonCollections("notification_db");

print("Schema bootstrap complete.");
