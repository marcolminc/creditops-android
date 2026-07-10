# CreditOps Android API Contract v1

## 1. Base URL

Production base URL:

```text
https://creditops-api.duckdns.org/api/v1
```

Health endpoint:

```http
GET /health
```

All protected endpoints require:


```http
Authorization: Bearer <access_token>
Accept: application/json
Content-Type: application/json
```

---

## 2. Authentication

### 2.1 Login

```http
POST /auth/login
```

Request:


```json
{
  "phone": "0712345678",
  "pin": "1234",
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15"
}
```

Validation rules:

| Field | Required | Rule |
|---|---:|---|
| phone | yes | Tanzanian phone format `07XXXXXXXXX`; `+2557XXXXXXXXX` is normalized to `07XXXXXXXXX' |
| pin | yes | string, 4 to 6 digits |
| device_id | no | string, max 100 |
| device_name | no | string, max 120 |

Success response:

```json
{
  "token_type": "Bearer",
  "access_token": "plain-access-token",
  "access_expires_at": "2026-07-01T11:00:00.000000Z",
  "refresh_token": "plain-refresh-token",
  "refresh_expires_at": "2026-07-15T10:30:00.000000Z",
  "user": {
    "id": 1,
    "name": "Branch Manager",
    "phone": "0712345678",
    "role": "bm",
    "branch_id": 1,
    "region_id": 1,
    "status": "active"
  }
}
```

### 2.2 Refresh Token

```http
POST /auth/refresh
```

Request:

```json
{
  "refresh_token": "plain-refresh-token",
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15"
}
```

Response shape is the same as login.

### 2.3 Current User

```http
GET /auth/me
```

Response:


```json
{
  "user": {
    "id": 1,
    "name": "Branch Manager",
    "phone": "0712345678",
    "role": "bm",
    "branch_id": 1,
    "region_id": 1,
    "status": "active"
  }
}
```

### 2.4 Logout


```http
POST /auth/logout
```

Optional request:


```json
{
  "refresh_token": "plain-refresh-token"
}
```

Response:

```json
{
  "message": "Logged out successfully."
}
```

---

## 3. Roles

| Role | Meaning | Main Android use |
|---|---|---|
| fo | Field Officer | Customers, loan applications, repayments, field visits, evidence |
| bm | Branch Manager | Loan approvals, cash sessions, cash entries, branch dashboard |
| rm | Regional Manager | Regional oversight, variance approval, cash entry approval |
| ceo | CEO | Executive reporting and all-scope visibility |
| auditor | Auditor | Audit log visibility and compliance review |

---

## 4. Common Response and Error Formats

### 4.1 Paginated list response

Most list endpoints return:


```json
{
  "data": {
    "current_page": 1,
    "data": [],
    "per_page": 15,
    "total": 0
  }
}
```

Controllers cap `per_page` at 50.

### 4.2 Validation error

```json
{
  "message": "The given data was invalid.",
  "errors": {
    "field_name": [
      "Validation message."
    ]
  }
}
```

### 4.3 Unauthorized


```json
{
  "message": "Unauthenticated."
}
```

### 4.4 Forbidden / outside scope

```json
{
  "message": "This resource is outside your permitted scope."
}
```

---

## 5. Customer Endpoints

### 5.1 List customers


```http
GET /customers
```

Roles:

```text
fo, bm, rm, ceo, auditor
```

Typical filters:


```text
status
sync_status
search
page
per_page
```

### 5.2 Create customer

```http
POST /customers
```

Role:

```text
fo
```

Required fields:

```text
name
phone
```

Request example:

```json
{
  "client_uuid": "9bb94f84-34d5-42cb-bf53-d89b96de0a01",
  "name": "Asha Mohamed",
  "phone": "0712345678",
  "national_id": "19900101123456789012",
  "business_name": "Asha Shop",
  "business_type": "Retail",
  "business_latitude": -6.7924,
  "business_longitude": 39.2083,
  "business_accuracy_m": 12,
  "home_latitude": -6.8001,
  "home_longitude": 39.2154,
  "home_accuracy_m": 15,
  "consent_at": "2026-07-01T10:00:00+03:00",
  "status": "active",
  "sync_status": "synced"
}
```

### 5.3 Show customer

```http
GET /customers/{customer}
```

---

## 6. Loan Endpoints

### 6.1 List loans

```http
GET /loans
```

Filters:

```text
status
customer_id
repayment_cycle
search
page
per_page
```

### 6.2 Create loan

```http
POST /loans
```

Role:

```text
fo
```

Required fields:

```text
customer_id
principal_amount
```

Request example:

```json
{
  "client_uuid": "6f4975c2-77ab-4a0f-8b43-9bb117db5a20",
  "customer_id": 1,
  "principal_amount": 500000,
  "interest_amount": 50000,
  "repayment_cycle": "weekly",
  "term_days": 90,
  "notes": "First business loan."
}
```

### 6.3 Approve loan

```http
POST /loans/{loan}/approve
```

Role:

```text
bm
```

Request:


```json
{
  "notes": "Approved after branch review."
}
```

### 6.4 Reject loan

```http
POST /loans/{loan}/reject
```

Role:

```text
bm
```

Request:

```json
{
  "notes": "Rejected due to insufficient repayment capacity."
}
```

`notes` is required.

### 6.5 Disburse loan

```http
POST /loans/{loan}/disburse
```

Role:

```text
bm
```

Request:

```json
{
  "notes": "Disbursed to customer."
}
```

### 6.6 Show loan

```http
GET /loans/{loan}
```

---

## 7. Repayment Endpoints

### 7.1 List repayments

```http
GET /repayments
```

Filters:

```text
method
sync_status
loan_id
customer_id
from_date
to_date
search
page
per_page
```

### 7.2 Create repayment

```http
POST /repayments
```

Role:


```text
fo
```

Required fields:

```text
idempotency_key
loan_id
amount
```

Request example:

```json
{
  "client_uuid": "3d46cc40-79ae-4cc2-a0d2-2d162e4c5691",
  "idempotency_key": "a24e8120-0407-4d54-9f68-8da2f9b7fd66",
  "loan_id": 1,
  "amount": 25000,
  "method": "cash",
  "reference": "RCPT-0001",
  "collected_at": "2026-07-01T09:30:00+03:00",
  "sync_status": "synced",
  "notes": "Weekly repayment."
}
```

Important Android rule:

```text
Use a unique idempotency_key per repayment attempt to prevent duplicate payment recording.
```

### 7.3 Show repayment


```http
GET /repayments/{repayment}
```

---

## 8. Field Visit Endpoints

### 8.1 List field visits

```http
GET /field-visits
```

Filters:


```text
customer_id
floan_id
visit_type
outcome
sync_status
officer_id
from_date
to_date
page
per_page
```

### 8.2 Create field visit

```http
POST /field-visits
```

Role:

```text
fo
```

Required fields:


```text
customer_id
```

Request example:

```json
{
  "client_uuid": "4d6f4fb7-cd39-4e45-a252-6fa13f135949",
  "customer_id": 1,
  "loan_id": 1,
  "visit_type": "collection",
  "outcome": "paid",
  "latitude": -6.7924,
  "longitude": 39.2083,
  "accuracy_m": 10,
  "visited_at": "2026-07-01T09:00:00+03:00",
  "notes": "Customer paid weekly installment.",
  "sync_status": "synced"
}
```

### 8.3 Officer route history

```http
GET /field-visits/officers/{officer}/route-history
```

### 8.4 Show field visit

```http
GET /field-visits/{fieldVisit}
```

---

## 9. Field Evidence Endpoints

### 9.1 List field evidence

```http
GET /field-evidences
```

Filters:


```text
field_visit_id
customer_id
loan_id
evidence_type
sync_status
officer_id
from_date
to_date
page
per_page
```

### 9.2 Create field evidence metadata

```http
POST /field-evidences
```

Role:

```text
fo
```

Required fields:


```text
field_visit_id
```

Current endpoint stores metadata only. Actual multipart file upload is a pending backend enhancement.

Request example:


```json
{
  "client_uuid": "c44fa7a9-1778-4e64-8387-84d67b29cc01",
  "field_visit_id": 1,
  "evidence_type": "photo",
  "file_name": "customer_shop.jpg",
  "file_path": "field-evidence/customer_shop.jpg",
  "mime_type": "image/jpeg",
  "file_size_bytes": 345000,
  "sha256_hash": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "latitude": -6.7924,
  "longitude": 39.2083,
  "accuracy_m": 10,
  "captured_at": "2026-07-01T09:15:00+03:00",
  "notes": "Shop photo.",
  "sync_status": "synced"
}
```

### 9.3 Show field evidence

```http
GET /field-evidences/{fieldEvidence}
```

---

## 10. Cash Session Endpoints

### 10.1 List cash sessions

```http
GET /cash-sessions
```

Filters:

```text
status
branch_id
from_date
to_date
page
per_page
```

### 10.2 Open cash session

```http
POST /cash-sessions
```

Role:


```text
bm
```

Required fields:

```text
opening_float
```

Request example:

```json
{
  "client_uuid": "0c67b45c-0aad-49a3-b6ad-63d6c3c21733",
  "session_date": "2026-07-01",
  "opening_float": 100000,
  "expected_cash": 100000
}
```

### 10.3 Close cash session

```http
POST /cash-sessions/{cashSession}/close
```

Role:

```text
bm
```

Required fields:

```text
actual_cash
```

Request example:


```json
{
  "actual_cash": 875000,
  "justification_note": "Cash counted and verified."
}
```

### 10.4 Approve variance


```http
POST /cash-sessions/{cashSession}/approve-variance
```

Role:


```text
rm
```

Request:


```json
{
  "notes": "Variance accepted after supporting explanation."
}
```

### 10.5 Show cash session

```http
GET /cash-sessions/{cashSession}
```

---

## 11. Cash Entry Endpoints

### 11.1 List cash entries

```http
GET /cash-entries
```

Filters:

```text
direction
category
status
sync_status
cash_session_id
branch_id
from_date
to_date
search
page
per_page
```

### 11.2 Create cash entry

```http
POST /cash-entries
```

Role:

```text
bm
```

Required fields:

```text
direction
category
amount
```

Request example:

```json
{
  "client_uuid": "1c9958e0-721e-4205-aad3-9d487da1dd48",
  "cash_session_id": 1,
  "direction": "expense",
  "category": "transport_fare",
  "amount": 15000,
  "entry_date": "2026-07-01",
  "description": "Officer transport support.",
  "reference": "VCH-001",
  "sync_status": "synced"
}
```

### 11.3 Approve cash entry

```http
POST /cash-entries/{cashEntry}/approve
```

Role:

```text
rm
```

Request:


```json
{
  "notes": "Approved after review."
}
```

### 11.4 Show cash entry

```http
GET /cash-entries/{cashEntry}
```

---

## 12. Dashboard Endpoints


```http
GET /dashboard/overview
GET /dashboard/officer-performance
GET /dashboard/branch-performance
GET /dashboard/region-performance
```

---

## 13. Collection Endpoints

```http
GET /collections/due-loans
GET /collections/arrears-aging
GET /collections/defaulters
GET /collections/customers/{customer}/repayment-history
POST /collections/refresh-loan-statuses
```

`POST /collections/refresh-loan-statuses` roles:


```text
bm
rm
ceo
```

Request example:


```json
{
  "as_of": "2026-07-01",
  "min_days_overdue": 1,
  "branch_id": 1,
  "officer_id": 1
}
```

---

## 14. Region and Branch Reference Endpoints

```http
GET /regions
GET /regions/{region}
GET /branches
GET /branches/{branch}
```

---

## 15. Audit Log Endpoints


```http
GET /audit-logs
GET /audit-logs/{auditLog}
```

Roles:

```text
bm
rm
ceo
auditor
```

Visibility:

```text
bm      branch-level audit logs
rm      region-level audit logs
ceo     all audit logs
auditor all audit logs
fo      no audit log route access
```

Filters:


```text
event
actor_user_id
branch_id
region_id
auditable_type
from_date
to_date
page
per_page
```

---


### Live Reference Endpoint

```http
GET /references
```

Requires Bearer token.

Android should call this endpoint after login to populate dropdowns and avoid hardcoding enum values.

Response shape:

```json
{
  "data": {
    "roles": ["fo", "bm", "rm", "ceo", "auditor"],
    "customer_statuses": ["active", "pending", "disabled"],
    "sync_statuses": ["synced", "pending"],
    "loan_statuses": ["applied", "approved", "rejected", "disbursed", "active", "closed", "defaulted"],
    "repayment_cycles": ["daily", "weekly", "monthly"],
    "repayment_methods": ["cash", "mobile_money", "bank"],
    "field_visit_types": ["collection", "customer_check", "business_verification", "home_verification", "arrears_followup"],
    "field_evidence_types": ["photo", "document", "signature", "audio", "other"],
    "cash_session_statuses": ["open", "closed", "variance_pending", "variance_approved"],
    "cash_entry_directions": ["income", "expense"],
    "cash_income_categories": ["form_sales", "collateral_auction_profit", "penalty", "admin_fee", "other_income"],
    "cash_expense_categories": ["voucher", "transport_fare", "staff_lunch", "stationery", "motorcycle_service", "office_tax", "municipal_contribution", "cleanliness", "social_contribution", "other_expense"],
    "audit_events": ["customer.created", "customer.viewed", "loan.created", "loan.approved", "loan.rejected", "loan.disbursed", "repayment.created", "cash_entry.created", "cash_entry.approved", "cash_session.opened", "cash_session.closed", "cash_session.variance_approved", "field_visit.created", "field_evidence.created"]
  }
}
```

## 16. Enum and Reference Values

### User roles


```text
fo
bm
rm
ceo
auditor
```

### Customer status

```text
active
pending
disabled
```

### Sync status

```text
synced
pending
```

### Loan status

```text
applied
approved
rejected
disbursed
active
closed
defaulted
```

### Repayment cycle


```text
daily
weekly
monthly
```

### Repayment method


```text
cash
mobile_money
bank
```

### Field visit type

```text
collection
customer_check
business_verification
home_verification
arrears_followup
```

### Field evidence type


```text
photo
document
signature
audio
other
```

### Cash session status

```text
open
closed
variance_pending
variance_approved
```

### Cash entry direction


```text
income
expense
```

### Cash income categories


```text
form_sales
collateral_auction_profit
penalty
admin_fee
other_income
```

### Cash expense categories


```text
voucher
transport_fare
staff_lunch
stationery
motorcycle_service
office_tax
municipal_contribution
cleanliness
social_contribution
other_expense
```

---

## 17. Android Implementation Notes

Android should generate UUIDs for:


```text
client_uuid
idempotency_key
```

Use ISO-8601 timestamps for date-time fields:

```text
2026-07-01T09:15:00+03:00
```

Use date-only format where required:

```text
2026-07-01
```

Important offline-safe objects:

```text
customers
loans
repayments
field_visits
field_evidences
cash_sessions
cash_entries
```

---

## 18. Android Screen to Endpoint Map

| Android screen | Endpoint |
|---|---|
| Login | POST /auth/login |
| Session restore | POST /auth/refresh, GET /auth/me |
| Customer list | GET /customers |
| Customer detail | GET /customers/{customer} |
| Add customer | POST /customers |
| Loan list | GET /loans |
| Loan detail | GET /loans/{loan} |
| Apply loan | POST /loans |
| Approve/reject/disburse loan | POST /loans/{loan}/approve, reject, disburse |
| Repayment collection | POST /repayments |
| Repayment history | GET /repayments |
| Field visit form | POST /field-visits |
| Field evidence metadata | POST /field-evidences |
| Cash session | GET/POST /cash-sessions |
| Cash entries | GET/POST /cash-entries |
| Dashboard | GET /dashboard/* |
| Audit screen | GET /audit-logs |

---

## 19. Pending Backend Enhancements Before Full Android Production


```text
1. Dedicated enum/reference endpoint
2. Device/session registration endpoint
3. Offline sync batch endpoint
4. Actual multipart field evidence upload endpoint
5. Consistent validation error envelope
6. Final role-scope automated tests
7. Post-hardening production smoke test
```

---

## 20. Sprint 11 Android Production Enhancement Endpoints

This section documents the final backend enhancements required before building the full Android client.

### 20.1 Device Registration

Android should call this after login and whenever device or app details change.

```http
GET /devices
POST /devices/register
```

Request for `devices/register`:

```json
{
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15",
  "platform": "android",
  "app_version": "1.0.0",
  "os_version": "Android 14",
  "push_token": "optional-fcm-token"
}
```

### 20.2 Offline Sync Batch

Used by Android to send multiple offline-created records in one request.

```http
POST /sync/batch
```

Request shape:

```json
{
  "batch_id": "9bb94f84-34d5-42cb-bf53-d89b96de0a01",
  "device_id": "android-device-uuid",
  "customers": [],
  "loans": [],
  "repayments": [],
  "field_visits": [],
  "field_evidences": [],
  "cash_sessions": [],
  "cash_entries": []
}
```

Processing order:


```text
customers -> loans -> repayments -> field_visits -> field_evidences -> cash_sessions -> cash_entries
```

Each item returns `created`, `existing`, or `error`. A failed item does not stop the whole batch.

### 20.3 Multipart Field Evidence Upload

Used for real photo, document, signature, audio, or other evidence file upload.

```http
POST /field-evidences/upload
```

Content type:

```http
multipart/form-data
```

Fields:

| Field | Required | Note |
|---|---:|---|
| client_uuid | no | Android-generated UUID |
| field_visit_id | yes | Server field visit ID |
| evidence_type | no | photo, document, signature, audio, other |
| file | yes | Max 20 MB |
| latitude | no | GPS latitude |
| longitude | no | GPS longitude |
| accuracy_m | no | GPS accuracy meters |
| captured_at | no | ISO-8601 datetime |
| notes | no | Notes |
| sync_status | no | synced or pending |

Allowed extensions:

```text
jpg, jpeg, png, webp, pdf, mp3, wav, m4a, aac, mp4, txt
```

### 20.4 Android Screen Map

| Android screen | Endpoint |
|---|---|
| Device registration | POST /devices/register |
| My devices | GET /devices |
| Offline sync queue | POST /sync/batch |
| Field evidence upload | POST /field-evidences/upload |
---

## 18. Sprint 12: Permissions, Staff Management, Reports, Reviews, and Support

Sprint 12 adds role-aware backend support needed before Android production work continues. Android should treat the backend as the authority for permissions, hierarchy, PIN security, device control, receipts, reports, and field review status.

### 18.1 New role: sys_admin

`sys_admin` is a technical platform support role.

Purpose:

```text
System setup, support recovery, audit visibility, device troubleshooting, and support portal access.
```

Important rule:

```text
sys_admin is not a normal business operator.
```

`sys_admin` can access support, users, devices, audit logs, references, and support portal endpoints, but is blocked from normal business operation routes such as customers, loans, repayments, reports, field visits, and cash operations.

### 18.2 Auth payload additions

Login and `/auth/me` user payloads now include `must_change_pin` and `permissions`.

```json
{
  "user": {
    "id": 1,
    "name": "Branch Manager",
    "phone": "0712345678",
    "role": "bm",
    "branch_id": 1,
    "region_id": 1,
    "status": "active",
    "must_change_pin": false,
    "permissions": [
      "customers.view",
      "loans.view",
      "repayments.create"
    ]
  }
}
```

Android should use `permissions` for feature flags and UI visibility.

### 18.3 Change own PIN

```http
POST /auth/change-pin
```

Roles:

```text
sys_admin, fo, bm, rm, ceo, auditor
```

Request:

```json
{
  "current_pin": "123456",
  "new_pin": "654321",
  "new_pin_confirmation": "654321"
}
```

Success:

```json
{
  "message": "PIN changed successfully."
}
```

Notes:

```text
Clears must_change_pin.
Revokes existing refresh tokens.
User should continue using the new PIN.
```

### 18.4 Staff users

#### List users

```http
GET /users
```

Roles:

```text
sys_admin, bm, rm, ceo, auditor
```

Filters:

```text
role
status
branch_id
region_id
search
page
per_page
```

Scope:

```text
sys_admin, ceo, auditor: all users
rm: own region
bm: own branch
fo: not allowed through route group
```

#### Create staff user

```http
POST /users
```

Roles:

```text
sys_admin, bm, rm, ceo
```

Request example:

```json
{
  "name": "New Field Officer",
  "phone": "0712345678",
  "role": "fo",
  "branch_id": 1,
  "temporary_pin": "123456"
}
```

Sysadmin request must include:

```json
{
  "support_reason": "Initial support setup."
}
```

Hierarchy:

```text
sys_admin: can create any role with support_reason
ceo: can create rm and auditor
rm: can create bm in own region
bm: can create fo in own branch
```

Created users have:

```text
must_change_pin = true
```

#### Show user

```http
GET /users/{user}
```

#### Reset user PIN

```http
POST /users/{user}/reset-pin
```

Request:

```json
{
  "temporary_pin": "123456",
  "support_reason": "User forgot PIN and identity was verified."
}
```

`support_reason` is required when actor is `sys_admin`.

#### Force logout user

```http
POST /users/{user}/force-logout
```

Request:

```json
{
  "support_reason": "Compromised credentials reported."
}
```

Effect:

```text
Revokes refresh tokens.
Deletes access tokens.
```

`support_reason` is required when actor is `sys_admin`.

### 18.5 Devices

#### List devices

```http
GET /devices
```

Roles:

```text
sys_admin, fo, bm, rm, ceo, auditor
```

Filters:

```text
status
user_id
page
per_page
```

Scope:

```text
sys_admin with devices.view.any: all devices
ceo, auditor: all devices
rm: users in own region
bm: users in own branch
fo: own devices
```

#### Register Android device

```http
POST /devices/register
```

Request:

```json
{
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15",
  "platform": "android",
  "app_version": "1.0.0",
  "os_version": "Android 15",
  "push_token": "firebase-token"
}
```

#### Disable device

```http
POST /devices/{userDevice}/disable
```

Request:

```json
{
  "support_reason": "Lost phone reported by branch."
}
```

Effect:

```text
Sets device status to disabled.
Revokes refresh tokens linked to that device.
Disabled devices cannot login, refresh, or re-register.
```

`support_reason` is required when actor is `sys_admin`.

### 18.6 Repayment receipt

```http
GET /repayments/{repayment}/receipt
```

Roles:

```text
fo, bm, rm, ceo, auditor
```

Scope:

```text
fo: own repayment
bm: own branch
rm: own region
ceo, auditor: all
sys_admin: blocked from business receipt route
```

Response includes:

```json
{
  "data": {
    "receipt_number": "RCPT-20260704-00000001",
    "verification_code": "ABCD1234EFGH5678",
    "repayment": {},
    "customer": {},
    "loan": {},
    "collector": {},
    "branch": {},
    "region": {}
  }
}
```

### 18.7 Reports center

Reports are Android business endpoints, not sysadmin endpoints.

Roles:

```text
fo, bm, rm, ceo, auditor
```

Scope:

```text
fo: own records
bm: own branch
rm: own region
ceo, auditor: all
sys_admin: blocked
```

Endpoints:

```http
GET /reports/summary
GET /reports/collections
GET /reports/loans
GET /reports/officers
```

Common filters:

```text
from_date
to_date
officer_id
branch_id
method
status
page
per_page
```

### 18.8 Field review workflow

Field visits and field evidence now support review status.

Review statuses:

```text
pending
approved
rejected
flagged
needs_followup
```

List filters:

```text
review_status
```

#### Review field visit

```http
POST /field-visits/{fieldVisit}/review
```

Request:

```json
{
  "review_status": "approved",
  "review_notes": "Visit verified."
}
```

#### Review field evidence

```http
POST /field-evidences/{fieldEvidence}/review
```

Request:

```json
{
  "review_status": "flagged",
  "review_notes": "Photo needs clarification."
}
```

Review scope:

```text
bm: own branch
rm: own region
ceo, auditor: all
fo: cannot review
sys_admin: blocked from business field review routes
```

### 18.9 Sysadmin support portal API

These endpoints are for web support portal use, not Android business operations.

Role:

```text
sys_admin only
```

Base path:

```text
/system/support
```

Endpoints:

```http
GET /system/support/overview
GET /system/support/users
GET /system/support/devices
GET /system/support/audit-events
```

Support users filters:

```text
role
status
branch_id
region_id
must_change_pin
disabled
search
page
per_page
```

Support devices filters:

```text
status
platform
user_id
stale_days
search
page
per_page
```

Support audit filters:

```text
event
actor_user_id
branch_id
region_id
auditable_type
from_date
to_date
page
per_page
```

### 18.10 Android implementation notes

Android should:

```text
Use permissions from auth/me to show or hide features.
Force PIN change screen when must_change_pin is true.
Show reports only for fo, bm, rm, ceo, auditor.
Do not show reports to sys_admin.
Show review actions only for bm, rm, ceo, auditor.
Show field/evidence review_status badges.
Use repayment receipt endpoint for customer receipt screen or receipt sharing.
Respect disabled-device errors and send user to support/manager flow.
```
