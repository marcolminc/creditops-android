# Sprint 16 Android Client API Contract: System Admin Devices, Audits, PIN Recovery, and Remote Wipe

## Scope

This document records the Android client work added after the Sprint 16 backend release. It aligns the mobile client with the backend Scribe documentation generated for Sprint 16, where the server added device administration commands, PIN recovery by known device and security questions, support fallback tickets, and sys_admin audit visibility.

Backend production reference:

- Backend branch merged to `main`: `a348cd3 Merge Sprint 16 device admin commands and PIN recovery`
- Backend feature commit: `34d64a6 Sprint 16: add device admin commands and PIN recovery`
- Backend verification: `89 passed (627 assertions)`
- Backend API docs: regenerated with Scribe after Sprint 16 routes were added.

Android client reference:

- Android branch: `auth_b`
- Package: `com.marcolminc.creditopsv2`
- Sys_admin bottom navigation: Dashboard, Users, Devices, Audits, Profile

---

## 1. Device Identity Foundation

The Android client keeps a stable local `device_id` and derives a readable `device_name` and platform value. These values must be sent silently by the app; the user must not manually type device identity details.

### Login Device Fields

During login, the app includes:

```json
{
  "phone": "0XXXXXXXXX",
  "pin": "123456",
  "device_id": "stable-local-device-id",
  "device_name": "Android Device Name",
  "platform": "android"
}
```

### Register Device

```http
POST /api/v1/devices/register
Authorization: Bearer <token>
```

Purpose:

- Register the Android phone after login.
- Keep `last_seen_at` and device metadata current.
- Enable known-device PIN recovery.
- Allow sys_admin device administration.

---

## 2. Sys Admin Devices Tab

The sys_admin Devices tab is backed by the support devices endpoint.

### List Devices

```http
GET /api/v1/system/support/devices
Authorization: Bearer <sys_admin_token>
```

Supported query parameters used by Android:

```text
search=
status=active|disabled
platform=android
stale_days=
per_page=
page=
```

### Disable Device

```http
POST /api/v1/devices/{userDevice}/disable
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Verified lost phone report from branch manager."
}
```

### Reactivate Device

```http
POST /api/v1/devices/{userDevice}/reactivate
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Device ownership verified and user regained access."
}
```

### Queue Remote Wipe

```http
POST /api/v1/devices/{userDevice}/remote-wipe
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Device confirmed stolen; clear local data."
}
```

### Remove Device

```http
DELETE /api/v1/devices/{userDevice}
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Device permanently retired from company use."
}
```

### UI Requirements

- The Devices tab uses the same top-bar search behavior as the Users tab.
- Search is hidden by default.
- The notification bell position is replaced by a search icon.
- Tapping search opens the search field.
- Tapping close clears search and hides the field.
- Sensitive actions require a `support_reason` dialog.
- After a successful device action, the list refreshes.

---

## 3. Remote Wipe Client Polling

The server queues remote wipe commands, while the Android client performs the actual local wipe.

### Check Pending Commands

```http
GET /api/v1/devices/commands/pending?device_id=<device_id>
Authorization: Bearer <token>
```

Android behavior:

1. Poll while a user is logged in.
2. Send the current local `device_id`.
3. Look for command type `remote_wipe`.
4. Acknowledge the command before clearing local data.
5. Clear local session, cached credentials, and local app data controlled by `SessionManager`.
6. Return immediately to the Login screen.

### Acknowledge Command

```http
POST /api/v1/devices/commands/{deviceCommand}/acknowledge
Authorization: Bearer <token>
Content-Type: application/json
```

Body:

```json
{
  "device_id": "stable-local-device-id"
}
```

Security rule:

- If acknowledgement fails because the session/device is already blocked, the client should still clear local data for safety.

---

## 4. Sys Admin Audits Tab

The sys_admin Audits tab uses the support audit feed.

### List Audit Events

```http
GET /api/v1/system/support/audit-events
Authorization: Bearer <sys_admin_token>
```

Supported query parameters:

```text
event=
actor_user_id=
branch_id=
region_id=
auditable_type=
from_date=
to_date=
per_page=
page=
```

Android display fields:

- Event name
- Actor name
- Actor phone
- Actor role
- Branch
- Region
- Auditable type
- Auditable id
- Metadata/details where supplied
- Timestamp

### UI Requirements

- Search is hidden by default.
- Top-bar search icon toggles the search field.
- Audit cards should be chronological, newest first.
- Category chips may group events such as All, Device, PIN, User, and Auth.
- Empty state should be calm and instructional.
- Network failure must use the global connection-lost modal overlay.

---

## 5. Forgot PIN Flow

The old OTP-style placeholder flow is replaced by known-device verification and security questions.

### Start Forgot PIN

```http
POST /api/v1/auth/forgot-pin/start
Content-Type: application/json
```

Body sent silently by Android:

```json
{
  "phone": "0XXXXXXXXX",
  "device_id": "stable-local-device-id",
  "device_name": "Android Device Name",
  "platform": "android"
}
```

Possible outcomes:

1. Known active device + enough security questions: show returned questions.
2. Unknown device: show support ticket opened message.
3. Disabled device: show support ticket opened message.
4. Missing security questions: show support ticket opened message.

### Verify Security Answers

```http
POST /api/v1/auth/forgot-pin/verify
Content-Type: application/json
```

Body:

```json
{
  "request_id": 123,
  "answers": [
    { "question_id": 1, "answer": "answer one" },
    { "question_id": 2, "answer": "answer two" },
    { "question_id": 3, "answer": "answer three" }
  ]
}
```

Success response gives a `pin_reset_token`.

### Reset PIN

```http
POST /api/v1/auth/forgot-pin/reset
Content-Type: application/json
```

Body:

```json
{
  "pin_reset_token": "server-token",
  "new_pin": "654321",
  "new_pin_confirmation": "654321"
}
```

Android rules:

- PIN must be numeric.
- PIN must be six digits in the client UI.
- After successful reset, return user to Login.
- Do not auto-login after reset.

---

## 6. Security Questions After First PIN Change

New users with a temporary PIN must complete recovery setup immediately after first PIN change.

### Setup Security Questions

```http
POST /api/v1/auth/security-questions/setup
Authorization: Bearer <token>
Content-Type: application/json
```

Body:

```json
{
  "questions": [
    { "question_text": "Question one?", "answer": "answer one" },
    { "question_text": "Question two?", "answer": "answer two" },
    { "question_text": "Question three?", "answer": "answer three" },
    { "question_text": "Question four?", "answer": "answer four" },
    { "question_text": "Question five?", "answer": "answer five" }
  ]
}
```

Android flow:

```text
Temporary PIN login
â†“
ForceChangePinScreen
â†“
Save new PIN
â†“
Save five recovery security answers
â†“
Route to normal role dashboard
```

---

## 7. Sys Admin PIN Reset Support Tickets

These endpoints support fallback cases from unknown devices, disabled devices, missing questions, or too many failed security answers.

### List PIN Reset Tickets

```http
GET /api/v1/system/support/pin-reset-tickets
Authorization: Bearer <sys_admin_token>
```

Typical filters:

```text
status=
device_match_status=
search=
per_page=
page=
```

### Resolve Ticket

```http
POST /api/v1/system/support/pin-reset-tickets/{pinResetRequest}/resolve-reset-pin
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Identity verified through branch manager and customer records.",
  "temporary_pin": "123456"
}
```

### Reject Ticket

```http
POST /api/v1/system/support/pin-reset-tickets/{pinResetRequest}/reject
Authorization: Bearer <sys_admin_token>
Content-Type: application/json
```

Body:

```json
{
  "support_reason": "Identity verification failed."
}
```

---

## 8. Global Connection-Lost Modal Behavior

Network/server failures must not show raw exception cards by default.

Android behavior:

- Current screen remains visible underneath.
- Background content is blurred.
- Light theme uses a whitish translucent scrim.
- Dark theme uses a dark translucent scrim.
- The connection-lost animation appears inside a centered modal card.
- There is no close button.
- Manual Retry remains available.
- Automatic retry runs in the background.
- The modal dismisses only when connectivity is restored, not merely when Retry is tapped.

Visual animation update:

- The robot holds a cable.
- A separate plug connector moves toward the socket.
- The robot hand itself is no longer the connector.

---

## 9. Verification Checklist

Minimum Android verification before merge:

```text
./gradlew.bat :app:assembleDebug
```

Manual smoke tests:

1. sys_admin login opens Support Console.
2. Users tab still works.
3. Devices tab loads and search toggles from the top bar.
4. Device disable/reactivate/remote-wipe/remove all require support reason.
5. Audits tab loads and search toggles from the top bar.
6. Forgot PIN from Login sends device identity silently.
7. Known device shows security questions.
8. Unknown device shows support ticket opened state.
9. First-time PIN change leads to security questions setup before dashboard.
10. Server-down state opens the modal connection-lost overlay.
11. Remote wipe command logs user out and clears local session.
```

---

## 10. Notes for Future Polish

Future work may include:

- Push/FCM for device commands instead of polling only.
- Richer audit search if backend adds free-text search.
- Dedicated sys_admin PIN reset ticket tab/card if support volume increases.
- Replacing deprecated Material icons with AutoMirrored variants.
