# CreditOps Notifications and Database Demonstration

## 1. What the notification implementation does

CreditOps currently has no dedicated business-notifications API endpoint. The Android client therefore derives notifications from authoritative server records that already exist:

- Field Officer loan-status changes from `GET /loans`.
- Branch Manager new pending loan applications from `GET /loans?status=applied`.
- Field Officer daily collection reminders from `GET /collections/due-schedule`.

The app stores each generated notification in the device SQLite database and can show the same item in two places:

1. The in-app Notifications screen.
2. The Android notification tray.

A unique `event_key` prevents the same server event from being inserted more than once.

Background synchronization uses WorkManager every 30 minutes when a network connection is available. Opening the Notifications screen and tapping Refresh performs an immediate synchronization. Periodic work is intentionally inexact because Android battery optimisation controls its actual execution time.

This implementation is not Firebase push. True immediate push while the application is fully closed still requires the backend to send an FCM message using the device's registered push token.

## 2. Main notification code to demonstrate

Open these files in Android Studio or VS Code:

```powershell
code app/src/main/java/com/marcolminc/creditopsv2/NotificationStore.kt
code app/src/main/java/com/marcolminc/creditopsv2/NotificationSyncWorker.kt
code app/src/main/java/com/marcolminc/creditopsv2/NotificationsScreen.kt
code app/src/main/java/com/marcolminc/creditopsv2/MainActivity.kt
code app/src/main/java/com/marcolminc/creditopsv2/CommonUI.kt
code app/src/main/AndroidManifest.xml
```

### `NotificationStore.kt`

Demonstrate:

- `CreditOpsLocalDatabase`, which creates the SQLite tables.
- `NotificationRepository`, which inserts, reads and marks notifications as read.
- `NotificationTray`, which creates Android notification channels and posts tray notifications.
- `NotificationOpenRequest`, which opens the in-app notification centre when a tray notification is tapped.

### `NotificationSyncWorker.kt`

Demonstrate:

- `NotificationSyncWorker`, the background task.
- `NotificationWorkScheduler`, which schedules a unique 30-minute periodic worker and an immediate worker.
- `NotificationSyncEngine`, which compares the current server state with the last state stored in SQLite.
- Role-specific event generation for Field Officers and Branch Managers.

### `NotificationsScreen.kt`

Demonstrate:

- All and Unread tabs.
- Mark-all-read action.
- Immediate refresh.
- Permission guidance.
- Navigation from a notification to Loans, Approvals or Collections.

### `MainActivity.kt` and `CommonUI.kt`

Demonstrate:

- Android 13+ permission request.
- Scheduling notification work after login.
- Bell unread badge.
- Opening the Notifications screen.
- Handling a tray notification tap.

### `AndroidManifest.xml`

Show this permission:

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

## 3. How to demonstrate a real notification

### Branch Manager: new loan application

1. Sign in as the Branch Manager once and open Notifications.
2. Tap Refresh. This establishes the initial pending-loan snapshot without flooding the inbox with old records.
3. On another phone, sign in as a Field Officer and submit a new loan.
4. Return to the Branch Manager phone.
5. Open Notifications and tap Refresh, or wait for the WorkManager background cycle.
6. Confirm that:
   - the tray shows **New loan application**;
   - the bell badge increases;
   - the same notification appears in the in-app list;
   - tapping it opens Branch Approvals.

### Field Officer: loan decision

1. Sign in as the Field Officer and tap Refresh once to seed current loan statuses.
2. On the Branch Manager phone, approve or reject one of that officer's applications.
3. On the Field Officer phone, tap Refresh.
4. Confirm the tray and in-app message:
   - **Loan approved**, or
   - **Loan needs amendment** with the rejection reason.

### Field Officer: collection reminder

When the server due schedule contains due or arrears customers, the Field Officer receives one reminder per calendar day. The event key prevents repeated reminders during every background poll.

## 4. SQLite database description

Database file:

```text
creditops_local.db
```

### Table: `notifications`

| Column | Meaning |
|---|---|
| `id` | Local auto-increment notification identifier. |
| `user_id` | The logged-in server user who owns the notification. |
| `event_key` | Stable unique event identity used for de-duplication. |
| `title` | Short notification heading. |
| `message` | Detailed notification body. |
| `category` | Workflow, reminder, attention, payment or success classification. |
| `destination` | App destination such as loans, approvals or collections. |
| `entity_id` | Related server entity, commonly a loan ID. |
| `created_at` | Unix epoch time in milliseconds. |
| `is_read` | `0` for unread and `1` for read. |
| `source` | Origin, currently normally `server_snapshot`. |

Unique rule:

```sql
UNIQUE(user_id, event_key)
```

This means two users may have the same event key, but one user cannot store the same event twice.

### Table: `notification_sync_state`

| Column | Meaning |
|---|---|
| `user_id` | User whose server snapshot is being tracked. |
| `state_key` | State name, for example `loan_status_38`. |
| `state_value` | Last known server value, for example `applied` or `approved`. |
| `updated_at` | Last update time in epoch milliseconds. |

Primary key:

```sql
PRIMARY KEY(user_id, state_key)
```

This table allows the app to detect a change without modifying the server database.

## 5. Show SQLite using Android Studio Database Inspector

1. Connect the physical Android phone with USB debugging enabled.
2. Run the **debug** build from Android Studio.
3. Sign in and open Notifications at least once.
4. Open:

```text
View → Tool Windows → App Inspection
```

5. Select **Database Inspector**.
6. Select the process:

```text
com.marcolminc.creditopsv2
```

7. Expand:

```text
creditops_local.db
```

8. Open:

```text
notifications
notification_sync_state
```

Useful live queries:

```sql
SELECT
    id,
    user_id,
    title,
    category,
    destination,
    entity_id,
    is_read,
    source,
    datetime(created_at / 1000, 'unixepoch', 'localtime') AS created_local
FROM notifications
ORDER BY created_at DESC;
```

```sql
SELECT *
FROM notification_sync_state
ORDER BY user_id, state_key;
```

```sql
SELECT user_id, COUNT(*) AS unread
FROM notifications
WHERE is_read = 0
GROUP BY user_id;
```

## 6. Export and inspect SQLite from PowerShell

First locate ADB:

```powershell
adb devices
```

Stop the app so SQLite finishes pending writes:

```powershell
adb shell am force-stop com.marcolminc.creditopsv2
```

List the app databases:

```powershell
adb shell run-as com.marcolminc.creditopsv2 ls -l databases
```

Export the main database:

```powershell
cmd /c "adb exec-out run-as com.marcolminc.creditopsv2 cat databases/creditops_local.db > creditops_local.db"
```

With SQLite command-line tools installed:

```powershell
sqlite3 .\creditops_local.db ".tables"
sqlite3 .\creditops_local.db ".schema notifications"
sqlite3 .\creditops_local.db ".schema notification_sync_state"
sqlite3 -header -column .\creditops_local.db "SELECT id,title,category,is_read FROM notifications ORDER BY id DESC;"
```

Database Inspector is preferable during a live demonstration because it can inspect the running application without manual export.

## 7. Server database description

The server PostgreSQL database is the authoritative business database. The Android SQLite database is only a user-specific local notification cache and snapshot store.

Important server entities include:

| Server entity | Purpose and relationship |
|---|---|
| `users` | Staff accounts, roles, branch and region scope. |
| `devices` | Registered Android devices; the API contract accepts an optional push token. |
| `customers` | Approved customer profiles and Field Officer ownership. |
| `customer_onboardings` | Draft, submitted, returned, rejected and approved onboarding workflow. |
| `loans` | Principal, interest, repayment cycle, status and decision timestamps. Belongs to a customer. |
| `loan_installments` | Server-generated due dates and outstanding amounts. Belongs to a loan. |
| `repayments` | Idempotent payment records, collection method, collector and receipt reference. Belongs to a loan. |
| `cash_sessions` | Branch Manager cash-control sessions. |
| `cash_entries` | Cash received or handed over within a session. |
| `audit_logs` | Trace of sensitive business and support actions. |

The exact physical names must be verified from Laravel migrations or PostgreSQL because API resource names and table names are not guaranteed to be identical.

### Important current limitation

There is no confirmed server `notifications` endpoint or notification-outbox table in the current Android API contract. The Android implementation therefore reads existing authoritative entities and derives local notifications.

A later real-time FCM implementation should add a server notification/outbox design such as:

```text
notifications
- id
- user_id
- type
- title
- body
- data_json
- read_at
- created_at

device push token
- user_id
- device_id
- push_token
- last_seen_at
```

The Laravel backend would create the notification in the same transaction as a business event, dispatch it to FCM, and expose inbox/read endpoints. That future server schema must be implemented in backend migrations rather than being invented by Android.

## 8. Show the PostgreSQL schema on the server

Connect to the production or development host:

```bash
ssh ubuntu@creditops-prod
cd /opt/creditops
```

List Docker services first because the PostgreSQL service name can differ:

```bash
docker compose config --services
docker compose ps
```

Use the actual PostgreSQL service name in place of `<postgres-service>` and the configured database user/name in place of the placeholders:

```bash
docker compose exec <postgres-service> \
  psql -U <DB_USERNAME> -d <DB_DATABASE>
```

Inside `psql`:

```sql
\conninfo
\dt
\d+ users
\d+ devices
\d+ customers
\d+ customer_onboardings
\d+ loans
\d+ loan_installments
\d+ repayments
\d+ cash_sessions
\d+ cash_entries
\d+ audit_logs
```

Example relationship query:

```sql
SELECT
    l.id AS loan_id,
    c.name AS customer,
    l.status,
    l.principal_amount,
    l.interest_amount,
    COUNT(i.id) AS installments,
    COALESCE(SUM(i.amount_due - i.paid_amount), 0) AS schedule_outstanding
FROM loans l
JOIN customers c ON c.id = l.customer_id
LEFT JOIN loan_installments i ON i.loan_id = l.id
GROUP BY l.id, c.name, l.status, l.principal_amount, l.interest_amount
ORDER BY l.id DESC
LIMIT 20;
```

If one of the listed table names differs, use `\dt` and the migration filenames as the source of truth before changing the query.

### Safe presentation practice

Do not display or copy:

- `DB_PASSWORD`;
- authentication tokens;
- real PINs;
- recovery or backup codes;
- full NIDA or identity-document values;
- customer phone numbers unless the demonstration data is approved.

Prefer a development database or anonymised records during demonstrations.
