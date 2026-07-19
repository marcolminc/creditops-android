# CreditOps Android API Contract — v2 (Merged, Sprint 11–14)

> This document merges and supersedes: `android-api-contract-v1.md` (Sprint 11/12), `sprint13-android-integration-plan.md`, `sprint13-permission-navigation-map.md`, `sprint13-retrofit-java-template.md`, and `android-sprint14-api-contract.md`. It is the single source of truth for building the Android client against the CreditOps backend. Where later sprints changed behavior, this document states the current (latest) behavior and calls out what it replaced.

---

## 0. How to read this document

- **Backend is the source of truth.** Do not re-derive business state (due dates, loan status, eligibility, permissions) on-device. Always call the relevant endpoint.
- **Two customer-creation eras exist.** A legacy direct `POST /customers` endpoint (Sprint ≤12) and the Sprint 14 **Customer Onboarding** pipeline (draft → evidence → guarantors → GPS → submit → approve). New Android work should build against the onboarding pipeline (§7); the legacy endpoint is kept for compatibility/reference only (§7.9).
- **Two collections models exist.** Legacy installment-adjacent endpoints (`due-loans`, `arrears-aging`, `defaulters`) and the Sprint 14 `due-schedule` endpoint, which is now the primary daily FO screen. Never compute due dates from `disbursed_at + term_days` on-device — the schedule table is authoritative.
- **Permissions, not roles, drive UI visibility.** `role` is only for navigation grouping/hierarchy labels. See §5.

---

## 1. Base URL, health, and headers

```text
Production base URL: https://creditops-api.duckdns.org/api/v1
Health check:        https://creditops-api.duckdns.org/health
```

Standard JSON requests:

```http
Authorization: Bearer <access_token>
Accept: application/json
Content-Type: application/json
```

File upload requests (multipart endpoints):

```http
Authorization: Bearer <access_token>
Accept: application/json
Content-Type: multipart/form-data
```

---

## 2. Roles

| Role | Meaning | Primary Android surface |
|---|---|---|
| `fo` | Field Officer | Customer onboarding, loan applications, repayments/collections, field visits & evidence, own reports |
| `bm` | Branch Manager | Onboarding review/approval, loan approvals, cash sessions/entries, branch staff, branch reports, field review |
| `rm` | Regional Manager | Regional oversight, variance approval, cash entry approval, regional staff, regional reports, field review |
| `ceo` | CEO | Executive dashboard, all-scope reports, all-scope visibility, field review, audit visibility |
| `auditor` | Auditor | Read-only audit logs, reports, receipts, field review visibility |
| `sys_admin` | System Admin (technical support role) | Support portal only — users, devices, audit, system health. **Not** a normal business operator (§5, §6, §16) |

---

## 3. Common response and error shapes

**Paginated list response** (controllers cap `per_page` at 50):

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

**Validation error (422):**

```json
{
  "message": "The given data was invalid.",
  "errors": { "field_name": ["Validation message."] }
}
```

**Unauthenticated (401):**

```json
{ "message": "Unauthenticated." }
```

**Forbidden / outside scope (403):**

```json
{ "message": "This resource is outside your permitted scope." }
```

A disabled device returns a 403-class error on login/refresh/register — Android must block app access and route the user to a support/manager message (§6.3).

---

## 4. Authentication

### 4.1 Login

```http
POST /auth/login
```

```json
{
  "phone": "0712345678",
  "pin": "1234",
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15"
}
```

| Field | Required | Rule |
|---|---:|---|
| phone | yes | Tanzanian format `07XXXXXXXXX`; `+2557XXXXXXXXX` is normalized to `07XXXXXXXXX` |
| pin | yes | string, 4–6 digits |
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
    "status": "active",
    "must_change_pin": false,
    "permissions": ["customers.view", "loans.view", "repayments.create"]
  }
}
```

Android must persist `access_token`, `refresh_token`, expiry values, `user`, and `permissions`. If `must_change_pin = true`, navigate to the forced PIN-change screen before showing the dashboard (§5.4).

### 4.2 Refresh token

```http
POST /auth/refresh
```

```json
{
  "refresh_token": "plain-refresh-token",
  "device_id": "android-device-uuid",
  "device_name": "Samsung Galaxy A15"
}
```

Response shape is identical to login. If refresh fails, clear the session and return to login.

### 4.3 Current user

```http
GET /auth/me
```

```json
{ "user": { "...same shape as login.user, including must_change_pin and permissions..." } }
```

### 4.4 Logout

```http
POST /auth/logout
```

Optional body: `{ "refresh_token": "plain-refresh-token" }`
Response: `{ "message": "Logged out successfully." }`
Android must clear the entire local session on logout.

### 4.5 Change own PIN

```http
POST /auth/change-pin
```

Roles: `sys_admin, fo, bm, rm, ceo, auditor`

```json
{
  "current_pin": "123456",
  "new_pin": "654321",
  "new_pin_confirmation": "654321"
}
```

Success: `{ "message": "PIN changed successfully." }`
Effects: clears `must_change_pin`; **revokes existing refresh tokens** (Android must re-derive session state after this call, since old refresh tokens die).

---

## 5. Permissions and navigation (Android UI contract)

### 5.1 Core principle

Never hard-code visibility from `role` alone. Use `permissions[]` from the auth payload to decide what a screen/action shows. `role` is used only for:
- Bottom navigation grouping and hierarchy labels
- Scoping semantics described per-endpoint below (e.g. "bm: own branch")

### 5.2 Canonical permission catalog

| Permission | Unlocks |
|---|---|
| `system.portal.access` | sys_admin support portal |
| `users.create.any` | sys_admin create-user fallback (any role) |
| `users.create.fo` | branch-level FO creation |
| `users.reset_pin` | Reset PIN action |
| `devices.disable` | Scoped device disable |
| `devices.disable.any` | sys_admin device disable (any device) |
| `devices.view.any` | sys_admin view of all devices |
| `reports.view` | Reports center |
| `repayments.receipt` | Repayment receipt screen/share |
| `field_visits.review` | Field visit review action |
| `field_evidence.review` | Field evidence review action |
| `customers.view`, `loans.view`, `repayments.create` | (examples) baseline business permissions returned per role |

### 5.3 Navigation groups by role

**Field Officer** — show: Customers, Customer Onboarding, Loans, Repayments/Collections, Field Visits, Field Evidence, My Reports, Profile. Hide: Staff Management, PIN reset for others, device disable for others, field review actions, sysadmin support, customer transfer.

**Branch Manager** — show: Branch Dashboard, Staff FO Management, PIN reset (own branch FO), Device disable (own branch FO), Onboarding review/approval, Loan approvals, Cash sessions, Reports, Field review, Repayment receipts, Audit (branch view), Customer transfer.

**Regional Manager** — show: Regional Dashboard, BM/FO visibility (own region), PIN reset (own region), Device disable (own region), Onboarding review/approval, Reports, Field review, Cash entry/variance approval, Audit (region view), Customer transfer.

**CEO** — show: Executive Dashboard, all business reports, all staff visibility (except sysadmin operations), Onboarding review/approval, Repayment receipts, Field review, Audit visibility, Customer transfer.

**Auditor** — show: Audit logs, Reports, Receipts, Field review (read-only), read-only business visibility.

**Sys Admin** — show: Support portal, Users support, Devices support, Audit support, System health, create fallback/support accounts, reset PIN with support reason, force logout with support reason, disable device with support reason. Hide: Customers, Onboarding, Loans, Repayments business entry, Cash operations, Business reports, Field review business routes, Collections, Targets.

### 5.4 must_change_pin rule

If the `user` payload (from login or `/auth/me`) has `must_change_pin = true`, Android must navigate to the forced PIN-change screen before rendering the main dashboard, regardless of role.

### 5.5 Sysadmin `support_reason` rule

Any sys_admin-initiated action on another user or device (create user, reset PIN, force logout, disable device) **requires** a `support_reason` string in the request body. Non-sys_admin actors do not need to supply it (though it's harmless to include).

---

## 6. Devices

### 6.1 List devices

```http
GET /devices
```

Roles: `sys_admin, fo, bm, rm, ceo, auditor` — Filters: `status, user_id, page, per_page`

Scope: `sys_admin` (with `devices.view.any`), `ceo`, `auditor` → all devices; `rm` → users in own region; `bm` → users in own branch; `fo` → own devices only.

### 6.2 Register device

```http
POST /devices/register
```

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

Call this immediately after login, and whenever device/app details change.

### 6.3 Disable device

```http
POST /devices/{userDevice}/disable
```

```json
{ "support_reason": "Lost phone reported by branch." }
```
(`support_reason` required only when actor is `sys_admin`.)

Effect: sets device status to `disabled`; revokes refresh tokens linked to that device. A disabled device cannot login, refresh, or re-register. Android must detect this condition and show a blocking "contact support" screen rather than looping on login/refresh.

---

## 7. Customer Onboarding (Sprint 14 — canonical customer-creation pipeline)

This is the KYC-driven flow FOs use to acquire new customers. It replaces ad-hoc customer creation for real production use; §7.9 documents the legacy direct-creation endpoint for reference.

### 7.1 Create draft onboarding

```http
POST /customer-onboardings
```

Role: `fo`. Always creates a **draft** — never submits in the same call.

```json
{
  "client_uuid": "b0f63eb2-cd4b-4d38-9264-2718a77fb9af",
  "customer": {
    "full_name": "Asha Mteja",
    "phone": "0712345678",
    "gender": "female",
    "date_of_birth": "1994-05-21",
    "identity_document_type": "nida",
    "identity_document_number": "19940521123456789000",
    "address": "Kariakoo, Dar es Salaam"
  },
  "business": {
    "business_name": "Asha Shop",
    "business_type": "small",
    "business_location": "Kariakoo Market",
    "monthly_revenue_estimate": 1200000,
    "current_takeaway_amount": null,
    "business_age_months": 24
  },
  "location": {
    "business_latitude": -6.8100000,
    "business_longitude": 39.2800000,
    "business_accuracy_m": 10,
    "home_latitude": -6.8200000,
    "home_longitude": 39.2900000,
    "home_accuracy_m": 12
  },
  "sync_status": "synced",
  "last_client_updated_at": "2026-07-10T13:30:00+03:00"
}
```

`business_type`: `small | medium | employment`
`identity_document_type`: `voters_card | passport | nida | drivers_license`

Rules: for `employment`, `current_takeaway_amount` is required (at submit time). For `small`/`medium`, two guarantors are required before submit.

### 7.2 List / view onboardings

```http
GET /customer-onboardings
GET /customer-onboardings/{customerOnboarding}
```

Filters: `status=draft|submitted|returned|approved|rejected`, `business_type`, `sync_status`, `officer_id`, `per_page`.

### 7.3 Upload onboarding evidence

```http
POST /customer-onboardings/{customerOnboarding}/evidences
```
`multipart/form-data`.

`evidence_type`: `identity_document_front | identity_document_back | customer_photo | salary_slip | business_photo | home_photo | asset_inventory_photo | other`

Fields: `file` (binary), `evidence_type`, `client_uuid`, `latitude`, `longitude`, `accuracy_m`, `captured_at` (ISO-8601), `notes` (optional).

### 7.4 Guarantors

```http
POST /customer-onboardings/{customerOnboarding}/guarantors
GET  /customer-onboardings/{customerOnboarding}/guarantors
```

```json
{
  "client_uuid": "7381dfb3-f23c-49c6-b131-2100f03575be",
  "guarantor_position": 1,
  "full_name": "Juma Ally",
  "phone": "0788000001",
  "relationship": "Business associate",
  "address": "Ilala, Dar es Salaam",
  "identity_document_type": "nida",
  "identity_document_number": "19880101123456789000",
  "home_latitude": -6.8300000,
  "home_longitude": 39.2700000,
  "home_accuracy_m": 10,
  "workplace_or_business_name": "Juma Hardware",
  "workplace_or_business_type": "business",
  "workplace_or_business_address": "Kariakoo",
  "workplace_latitude": -6.8400000,
  "workplace_longitude": 39.2600000,
  "workplace_accuracy_m": 10,
  "collateral_description": "Shop inventory",
  "collateral_estimated_value": 500000,
  "notes": "Known customer guarantor"
}
```

Guarantor evidence upload:

```http
POST /customer-onboardings/{customerOnboarding}/guarantors/{guarantor}/evidences
```
`evidence_type`: `guarantor_identity_document_front | guarantor_identity_document_back | guarantor_collateral_photo | guarantor_collateral_document | guarantor_home_photo | guarantor_workplace_photo | other`

### 7.5 GPS verification

```http
POST /customer-onboardings/{customerOnboarding}/gps-verifications
```

`verification_type`: `customer_home | customer_business | guarantor_home | guarantor_workplace | collateral_location`
`verification_status`: `verified | flagged`

```json
{
  "client_uuid": "266d8f3d-3ab2-4609-89ad-7dc5f4c37d67",
  "customer_onboarding_guarantor_id": null,
  "verification_type": "customer_home",
  "latitude": -6.8200000,
  "longitude": 39.2900000,
  "accuracy_m": 12,
  "captured_at": "2026-07-10T13:30:00+03:00",
  "verification_status": "verified",
  "notes": "Home location verified"
}
```

### 7.6 Submit onboarding

```http
POST /customer-onboardings/{customerOnboarding}/submit
```

Role: `fo`. Allowed only from status `draft` or `returned`.

Possible 422 validation messages (surface these verbatim to the FO as checklist items):

```text
Identity document type and number are required before submission.
Front image of the identity document is required before submission.
Back image of the identity document is required before submission.
Customer home GPS verification is required before submission.
Customer business GPS verification is required before submission.
Current takeaway amount is required for employed customers.
Salary slip evidence is required for employed customers.
Asset or inventory photo evidence is required for small and medium business customers.
Two guarantors are required for small and medium business customers.
Each guarantor must have identity document type and number.
```

Full submission requirement matrix:

| Segment | Required before submit |
|---|---|
| All customers | `identity_document_front`, `identity_document_back`, `customer_home` GPS verified, `customer_business` GPS verified |
| Employment | `current_takeaway_amount` set, `salary_slip` evidence |
| Small / Medium | `asset_inventory_photo` evidence, two guarantors, each guarantor's identity front/back, guarantor collateral evidence, guarantor home/workplace/collateral GPS verification |

### 7.7 Approve / reject / return

```http
POST /customer-onboardings/{customerOnboarding}/approve
POST /customer-onboardings/{customerOnboarding}/reject
POST /customer-onboardings/{customerOnboarding}/return
```

Reviewer roles: `bm, rm, ceo`.

On approve: creates the `customer` record, links `onboarding.customer_id`, sets onboarding status to `approved`. The customer's owning officer remains the original onboarding FO (approving manager is not assigned as owner).

### 7.8 Duplicate check

```http
POST /customers/duplicate-check
```

```json
{
  "phone": "0712345678",
  "identity_document_number": "19940521123456789000",
  "customer_name": "Asha Mteja",
  "business_name": "Asha Shop",
  "latitude": -6.8200000,
  "longitude": 39.2900000
}
```

Android behavior: run this before/at onboarding creation. If a duplicate is returned, warn or block normal submission and escalate to manager review rather than proceeding to create a duplicate customer.

### 7.9 Legacy direct customer creation (compatibility only)

```http
GET  /customers
POST /customers
GET  /customers/{customer}
```

Role for create: `fo`. Required fields: `name`, `phone`. This bypasses the KYC evidence/guarantor/GPS pipeline described above.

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

`GET /customers` roles: `fo, bm, rm, ceo, auditor`. Filters: `status, sync_status, search, page, per_page`.

**Do not build new Android screens against this endpoint** — treat it as a fallback compatibility path only; the onboarding pipeline (§7.1–§7.7) is the production flow.

---

## 8. Customer profile completeness and loan eligibility

### 8.1 Profile completeness

```http
GET /customers/{customer}/profile-completeness
```

Response keys: `customer_id, customer_name, business_type, profile_completeness_percent, classification, loan_readiness, source, onboarding_id, sections, missing_items`

`classification`: `complete | acceptable | shallow | incomplete`
`loan_readiness`: `ready_for_loan_review | requires_manager_review | block_loan_application`

Android rule: always show `profile_completeness_percent` on the customer profile screen. Disable the normal loan-application button when `loan_readiness = block_loan_application`; show a manager-review warning banner when `requires_manager_review`.

### 8.2 Loan eligibility pre-check

```http
POST /customers/{customer}/loan-eligibility-check
```

Response keys: `customer_id, customer_name, business_type, profile_completeness_percent, classification, eligible_for_application, loan_readiness, manager_review_required, block_reason, missing_items, profile_summary`

Decision thresholds (server-enforced, shown here for UI messaging only — do not replicate the math client-side):

| Completeness | Outcome |
|---|---|
| ≥ 85% | eligible, `ready_for_loan_review` |
| 70–84% | eligible, `requires_manager_review` |
| < 70% | blocked, `block_loan_application` |

Call this before letting an FO start a loan application, and surface `block_reason` / `missing_items` if blocked.

### 8.3 Customer transfer

```http
POST /customers/{customer}/transfer-officer
```

Roles: `bm, rm, ceo` (FO cannot transfer customers).

```json
{ "to_officer_id": 15, "reason": "Customer moved to another field officer area." }
```

Transfer creates a history record and updates the customer's officer/branch/region — the customer is never duplicated for reassignment.

---

## 9. Loans (application & approval lifecycle)

### 9.1 List / show

```http
GET /loans
GET /loans/{loan}
```
Filters: `status, customer_id, repayment_cycle, search, page, per_page`

### 9.2 Create (apply)

```http
POST /loans
```
Role: `fo`. Required: `customer_id`, `principal_amount`. Run the loan-eligibility pre-check (§8.2) before showing this form.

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

### 9.3 Approve / reject / disburse

```http
POST /loans/{loan}/approve    { "notes": "Approved after branch review." }
POST /loans/{loan}/reject     { "notes": "Rejected due to insufficient repayment capacity." }  // notes required
POST /loans/{loan}/disburse   { "notes": "Disbursed to customer." }
```
Role for all three: `bm`.

Loan status enum: `applied | approved | rejected | disbursed | active | closed | defaulted`

---

## 10. Repayments

### 10.1 Create repayment

```http
POST /repayments
```
Role: `fo`. Required: `idempotency_key`, `loan_id`, `amount`.

```json
{
  "idempotency_key": "d9c4ef40-dc4e-40d7-aa7f-f98ab7f12a8f",
  "loan_id": 1,
  "amount": 70000,
  "method": "cash",
  "reference": "PAY-001",
  "collected_at": "2026-07-10T13:30:00+03:00",
  "sync_status": "synced",
  "notes": "Collected during field visit"
}
```
`method`: `cash | mobile_money | bank`

**Always generate a fresh, unique `idempotency_key` per repayment attempt** (including retries after a network timeout — do not reuse a key across a genuinely new attempt unless replaying the exact same failed request) to prevent duplicate payment recording.

Server behavior: creates the repayment, reduces loan outstanding balance, allocates payment to the **oldest unpaid installment schedules first**. A fully-paid installment becomes `paid`; a partly-paid one becomes `partial`; a fully-settled loan becomes `closed`. The response `meta` contains `installment_allocation` — render this to the FO as a receipt/allocation breakdown.

### 10.2 List / show / receipt / history

```http
GET /repayments
GET /repayments/{repayment}
GET /repayments/{repayment}/receipt
GET /collections/customers/{customer}/repayment-history
```
List filters: `method, sync_status, loan_id, customer_id, from_date, to_date, search, page, per_page`

**Receipt** — roles: `fo, bm, rm, ceo, auditor`. Scope: `fo` own repayment; `bm` own branch; `rm` own region; `ceo`/`auditor` all. `sys_admin` is blocked from this business route.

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

Use this for the receipt-preview screen, receipt sharing, and customer-facing verification display.

---

## 11. Collections

### 11.1 Due schedule — primary daily FO screen

```http
GET /collections/due-schedule
```

Query: `as_of, officer_id, branch_id, repayment_cycle=weekly|monthly`

Summary keys: `today_due_amount, arrears_amount, total_collectable, collected_today, remaining_amount, achievement_percent, customer_count, installment_count, refreshed_overdue_count`

Per-customer item keys: `customer_id, customer_name, phone, business_name, business_type, customer_status, loan_id, loan_status, repayment_cycle, salary_due_day, today_due_amount, arrears_amount, total_collectable, earliest_due_date, installment_count, gps, installments`

Android behavior: this is the main FO daily collection screen. Group by customer, show today-due/arrears/total-collectable, and use `gps` for map/visit planning.

### 11.2 Legacy collection endpoints (installment-schedule based, kept for compatibility)

```http
GET  /collections/due-loans
GET  /collections/arrears-aging
GET  /collections/defaulters
POST /collections/refresh-loan-statuses
```

`refresh-loan-statuses` roles: `bm, rm, ceo`.

```json
{ "as_of": "2026-07-01", "min_days_overdue": 1, "branch_id": 1, "officer_id": 1 }
```

**Never** calculate due loans from `disbursed_at + term_days` on-device. The backend source of truth is `loan_installment_schedules`; prefer §11.1 for daily FO work and treat these legacy routes as secondary/reporting views.

---

## 12. Officer targets

```http
GET  /targets
GET  /targets/my-current
POST /targets
```

`target_type`: `customer_acquisition | loan_amount | arrears_reduction | active_customers`

> **`collection_amount` has been removed. Do not use it anywhere in Android** — it must not appear in target creation forms, target lists, or KPI dashboards.

| Target type | Unit |
|---|---|
| `customer_acquisition` | count |
| `loan_amount` | amount |
| `arrears_reduction` | percent |
| `active_customers` | count |

Arrears reduction KPI: `outside_sums_percent = overdue unpaid installment balance / active+defaulted outstanding portfolio × 100`. **Lower is better.** A target is achieved when `actual_value <= target_value`. Always label this KPI as "outside sums percentage, lower is better" in the UI.

---

## 13. Field visits and field evidence (with review workflow)

### 13.1 Field visits

```http
GET  /field-visits
POST /field-visits
GET  /field-visits/{fieldVisit}
GET  /field-visits/officers/{officer}/route-history
```

List filters: `customer_id, floan_id, visit_type, outcome, sync_status, officer_id, from_date, to_date, review_status, page, per_page`

Create role: `fo`. Required: `customer_id`.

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
`visit_type`: `collection | customer_check | business_verification | home_verification | arrears_followup`

### 13.2 Field evidence

```http
GET  /field-evidences
POST /field-evidences               // metadata only (legacy JSON path)
GET  /field-evidences/{fieldEvidence}
POST /field-evidences/upload        // real file upload — use this for actual files
```

List filters: `field_visit_id, customer_id, loan_id, evidence_type, sync_status, officer_id, from_date, to_date, review_status, page, per_page`

`evidence_type` (field visit evidence, distinct from onboarding evidence types in §7.3): `photo | document | signature | audio | other`

`POST /field-evidences` (metadata-only, JSON) — required: `field_visit_id`. Kept for reference; **prefer the multipart upload below for real files.**

```json
{
  "client_uuid": "c44fa7a9-1778-4e64-8387-84d67b29cc01",
  "field_visit_id": 1,
  "evidence_type": "photo",
  "file_name": "customer_shop.jpg",
  "file_path": "field-evidence/customer_shop.jpg",
  "mime_type": "image/jpeg",
  "file_size_bytes": 345000,
  "sha256_hash": "aaaa...aaaa",
  "latitude": -6.7924,
  "longitude": 39.2083,
  "accuracy_m": 10,
  "captured_at": "2026-07-01T09:15:00+03:00",
  "notes": "Shop photo.",
  "sync_status": "synced"
}
```

**Multipart upload** — `POST /field-evidences/upload`, `multipart/form-data`:

| Field | Required | Note |
|---|---:|---|
| client_uuid | no | Android-generated UUID |
| field_visit_id | yes | Server field visit ID |
| evidence_type | no | `photo, document, signature, audio, other` |
| file | yes | Max 20 MB |
| latitude / longitude / accuracy_m | no | GPS |
| captured_at | no | ISO-8601 |
| notes | no | |
| sync_status | no | `synced` or `pending` |

Allowed extensions: `jpg, jpeg, png, webp, pdf, mp3, wav, m4a, aac, mp4, txt`

### 13.3 Review workflow

`review_status` values: `pending | approved | rejected | flagged | needs_followup`

```http
POST /field-visits/{fieldVisit}/review
POST /field-evidences/{fieldEvidence}/review
```

```json
{ "review_status": "approved", "review_notes": "Visit verified." }
```

Review scope: `bm` own branch; `rm` own region; `ceo`/`auditor` all. `fo` cannot review. `sys_admin` is blocked from these business routes.

Android must show review action buttons only for `bm, rm, ceo, auditor`, and must render `review_status` as a visible badge on visit/evidence detail screens for everyone who can see the record.

---

## 14. Cash sessions and cash entries

### 14.1 Cash sessions

```http
GET  /cash-sessions
POST /cash-sessions                              // role: bm
POST /cash-sessions/{cashSession}/close           // role: bm
POST /cash-sessions/{cashSession}/approve-variance // role: rm
GET  /cash-sessions/{cashSession}
```

List filters: `status, branch_id, from_date, to_date, page, per_page`
Status enum: `open | closed | variance_pending | variance_approved`

Open (required: `opening_float`):
```json
{ "client_uuid": "0c67b45c-0aad-49a3-b6ad-63d6c3c21733", "session_date": "2026-07-01", "opening_float": 100000, "expected_cash": 100000 }
```
Close (required: `actual_cash`):
```json
{ "actual_cash": 875000, "justification_note": "Cash counted and verified." }
```
Approve variance:
```json
{ "notes": "Variance accepted after supporting explanation." }
```

### 14.2 Cash entries

```http
GET  /cash-entries
POST /cash-entries                        // role: bm
POST /cash-entries/{cashEntry}/approve     // role: rm
GET  /cash-entries/{cashEntry}
```

List filters: `direction, category, status, sync_status, cash_session_id, branch_id, from_date, to_date, search, page, per_page`

`direction`: `income | expense`
Income categories: `form_sales, collateral_auction_profit, penalty, admin_fee, other_income`
Expense categories: `voucher, transport_fare, staff_lunch, stationery, motorcycle_service, office_tax, municipal_contribution, cleanliness, social_contribution, other_expense`

Create (required: `direction, category, amount`):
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

---

## 15. Reports center

Business endpoints — **not** sysadmin endpoints.

```http
GET /reports/summary
GET /reports/collections
GET /reports/loans
GET /reports/officers
```

Roles: `fo, bm, rm, ceo, auditor`. **Blocked for `sys_admin`.**

Scope: `fo` own records; `bm` own branch; `rm` own region; `ceo`/`auditor` all.

Common filters: `from_date, to_date, officer_id, branch_id, method, status, page, per_page`

---

## 16. Dashboard

```http
GET /dashboard/overview
GET /dashboard/officer-performance
GET /dashboard/branch-performance
GET /dashboard/region-performance
```

---

## 17. Reference data, regions/branches, and audit logs

### 17.1 Live reference endpoint

```http
GET /references
```

Requires Bearer token. **Call this after login** to populate dropdowns instead of hardcoding enums (note: it does not yet include the Sprint 14 onboarding/collection/target enums listed in §17.3 — validate against this endpoint's actual response and fall back to §17.3 for anything missing).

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

### 17.2 Regions and branches

```http
GET /regions
GET /regions/{region}
GET /branches
GET /branches/{branch}
```

### 17.3 Full enum catalog (includes Sprint 14 additions)

```text
User roles:              fo, bm, rm, ceo, auditor, sys_admin
Customer status:         active, pending, disabled
Sync status:              synced, pending
Loan status:              applied, approved, rejected, disbursed, active, closed, defaulted
Repayment cycle:          daily, weekly, monthly
Repayment method:         cash, mobile_money, bank
Field visit type:         collection, customer_check, business_verification, home_verification, arrears_followup
Field evidence type:      photo, document, signature, audio, other
Cash session status:      open, closed, variance_pending, variance_approved
Cash entry direction:     income, expense
Cash income categories:   form_sales, collateral_auction_profit, penalty, admin_fee, other_income
Cash expense categories:  voucher, transport_fare, staff_lunch, stationery, motorcycle_service, office_tax,
                           municipal_contribution, cleanliness, social_contribution, other_expense
Review status:            pending, approved, rejected, flagged, needs_followup

--- Sprint 14 additions ---
Onboarding status:            draft, submitted, returned, approved, rejected
Business type:                small, medium, employment
Identity document type:       voters_card, passport, nida, drivers_license
Onboarding evidence type:     identity_document_front, identity_document_back, customer_photo,
                               salary_slip, business_photo, home_photo, asset_inventory_photo, other
Guarantor evidence type:      guarantor_identity_document_front, guarantor_identity_document_back,
                               guarantor_collateral_photo, guarantor_collateral_document,
                               guarantor_home_photo, guarantor_workplace_photo, other
GPS verification type:        customer_home, customer_business, guarantor_home, guarantor_workplace,
                               collateral_location
GPS verification status:      verified, flagged
Profile classification:       complete, acceptable, shallow, incomplete
Loan readiness:                ready_for_loan_review, requires_manager_review, block_loan_application
Target type:                   customer_acquisition, loan_amount, arrears_reduction, active_customers
                                (collection_amount REMOVED — do not use)
```

### 17.4 Audit logs

```http
GET /audit-logs
GET /audit-logs/{auditLog}
```

Roles: `bm, rm, ceo, auditor` (`fo` has no audit-log route access).

Visibility: `bm` branch-level; `rm` region-level; `ceo`/`auditor` all.

Filters: `event, actor_user_id, branch_id, region_id, auditable_type, from_date, to_date, page, per_page`

---

## 18. Staff (users) management

### 18.1 List / show

```http
GET /users
GET /users/{user}
```
Roles: `sys_admin, bm, rm, ceo, auditor`. Filters: `role, status, branch_id, region_id, search, page, per_page`
Scope: `sys_admin, ceo, auditor` → all users; `rm` → own region; `bm` → own branch; `fo` → not allowed through this route group.

### 18.2 Create staff user

```http
POST /users
```
Roles: `sys_admin, bm, rm, ceo`

```json
{ "name": "New Field Officer", "phone": "0712345678", "role": "fo", "branch_id": 1, "temporary_pin": "123456" }
```
`sys_admin` requests must additionally include `"support_reason": "Initial support setup."`

Creation hierarchy: `sys_admin` → any role (with support_reason); `ceo` → `rm`, `auditor`; `rm` → `bm` in own region; `bm` → `fo` in own branch.

Created users always have `must_change_pin = true`.

### 18.3 Reset PIN / force logout

```http
POST /users/{user}/reset-pin
POST /users/{user}/force-logout
```
```json
{ "temporary_pin": "123456", "support_reason": "User forgot PIN and identity was verified." }
```
```json
{ "support_reason": "Compromised credentials reported." }
```
`support_reason` required when actor is `sys_admin`. Force-logout revokes refresh tokens and deletes access tokens.

---

## 19. Sysadmin support portal (web/admin surface — not normal Android flows)

Role: `sys_admin` only. Base path: `/system/support`.

```http
GET /system/support/overview
GET /system/support/users
GET /system/support/devices
GET /system/support/audit-events
```

Filters — users: `role, status, branch_id, region_id, must_change_pin, disabled, search, page, per_page`
Filters — devices: `status, platform, user_id, stale_days, search, page, per_page`
Filters — audit: `event, actor_user_id, branch_id, region_id, auditable_type, from_date, to_date, page, per_page`

These endpoints are intended for a web/admin support interface. **Do not mix them into normal Android business flows** unless the Android app intentionally ships a separate, clearly-labeled sys_admin support mode.

---

## 20. Offline sync

Android-generated identifiers:

```text
client_uuid       — for onboarding, evidence, guarantors, GPS verification, customers, loans, repayments, field visits/evidence, cash sessions/entries
idempotency_key   — for repayments specifically (see §10.1)
```

Timestamp formats: full ISO-8601 for date-time (`2026-07-01T09:15:00+03:00`), plain date for date-only fields (`2026-07-01`).

Recommended local behavior:

```text
- Generate client_uuid for onboarding, evidence, guarantors, GPS verification, and repayments.
- Save drafts locally; autosave each validated step locally.
- Sync JSON onboarding drafts through /customer-onboardings/sync (batch/offline sync for the onboarding pipeline).
- Upload files separately using multipart endpoints (§7.3, §13.2).
- Use a unique idempotency_key per repayment.
```

### 20.1 Offline sync batch (legacy/general objects)

```http
POST /sync/batch
```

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

Processing order: `customers → loans → repayments → field_visits → field_evidences → cash_sessions → cash_entries`. Each item returns `created`, `existing`, or `error`; a failed item does not stop the whole batch.

---

## 21. Android screen → endpoint map

| Android screen | Endpoint(s) |
|---|---|
| Login | `POST /auth/login` |
| Session restore | `POST /auth/refresh`, `GET /auth/me` |
| Forced PIN change | `POST /auth/change-pin` |
| Device registration | `POST /devices/register` |
| My devices | `GET /devices` |
| Customer onboarding wizard | `POST /customer-onboardings`, `.../evidences`, `.../guarantors`, `.../gps-verifications`, `.../submit` |
| Onboarding review (manager) | `GET /customer-onboardings`, `POST .../approve\|reject\|return` |
| Duplicate check | `POST /customers/duplicate-check` |
| Customer list / detail | `GET /customers`, `GET /customers/{customer}` |
| Customer profile completeness | `GET /customers/{customer}/profile-completeness` |
| Loan eligibility pre-check | `POST /customers/{customer}/loan-eligibility-check` |
| Customer transfer (manager) | `POST /customers/{customer}/transfer-officer` |
| Loan list / detail | `GET /loans`, `GET /loans/{loan}` |
| Apply loan | `POST /loans` |
| Approve / reject / disburse loan | `POST /loans/{loan}/approve\|reject\|disburse` |
| FO daily collection screen | `GET /collections/due-schedule` |
| Legacy collections views | `GET /collections/due-loans\|arrears-aging\|defaulters` |
| Repayment collection | `POST /repayments` |
| Repayment history | `GET /repayments`, `GET /collections/customers/{customer}/repayment-history` |
| Receipt preview / share | `GET /repayments/{repayment}/receipt` |
| Officer targets | `GET /targets`, `GET /targets/my-current`, `POST /targets` |
| Field visit form | `POST /field-visits` |
| Field evidence upload | `POST /field-evidences/upload` |
| Field/evidence review (manager) | `POST /field-visits/{fieldVisit}/review`, `POST /field-evidences/{fieldEvidence}/review` |
| Cash session | `GET/POST /cash-sessions`, `.../close`, `.../approve-variance` |
| Cash entries | `GET/POST /cash-entries`, `.../approve` |
| Reports center | `GET /reports/summary\|collections\|loans\|officers` |
| Dashboard | `GET /dashboard/*` |
| Audit screen | `GET /audit-logs` |
| Staff management | `GET/POST /users`, `.../reset-pin`, `.../force-logout` |
| Sysadmin support portal | `GET /system/support/*` |
| Offline sync queue | `POST /sync/batch` |

---

## 22. Android client architecture guide

### 22.1 Recommended package structure (Java)

```text
app/src/main/java/com/creditops/
  data/
    remote/
      ApiClient.java
      CreditOpsApi.java
      AuthInterceptor.java
      TokenAuthenticator.java
    model/
      auth/ users/ devices/ reports/ field/ repayments/ onboarding/ collections/ targets/
    repository/
      AuthRepository.java UserRepository.java DeviceRepository.java ReportRepository.java
      FieldRepository.java RepaymentRepository.java OnboardingRepository.java CollectionRepository.java
      TargetRepository.java
  session/
    SessionManager.java
    PermissionManager.java
  ui/
    auth/ pin/ dashboard/ users/ reports/ fieldreview/ receipts/ support/ onboarding/ collections/ targets/
```

> Sprint 13's package structure did not yet include `onboarding/`, `collections/`, or `targets/` model/repository packages — these must be added to cover the Sprint 14 endpoints in §7–§12.

### 22.2 Gradle dependencies

```gradle
implementation 'com.squareup.retrofit2:retrofit:2.11.0'
implementation 'com.squareup.retrofit2:converter-gson:2.11.0'
implementation 'com.squareup.okhttp3:okhttp:4.12.0'
implementation 'com.squareup.okhttp3:logging-interceptor:4.12.0'
```

### 22.3 ApiClient.java

```java
package com.creditops.data.remote;

import android.content.Context;
import com.creditops.session.SessionManager;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static final String BASE_URL = "https://creditops-api.duckdns.org/api/v1/";
    private static Retrofit retrofit;

    private ApiClient() {}

    public static synchronized CreditOpsApi getApi(Context context) {
        if (retrofit == null) {
            SessionManager sessionManager = new SessionManager(context.getApplicationContext());

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new AuthInterceptor(sessionManager))
                    .authenticator(new TokenAuthenticator(sessionManager))
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build();

            retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return retrofit.create(CreditOpsApi.class);
    }
}
```

### 22.4 AuthInterceptor.java

```java
package com.creditops.data.remote;

import com.creditops.session.SessionManager;
import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public class AuthInterceptor implements Interceptor {
    private final SessionManager sessionManager;

    public AuthInterceptor(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        Request.Builder builder = original.newBuilder()
                .header("Accept", "application/json")
                .header("Content-Type", "application/json");

        String token = sessionManager.getAccessToken();
        if (token != null && !token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }
        return chain.proceed(builder.build());
    }
}
```

> Note: for multipart requests (onboarding evidence, guarantor evidence, field evidence upload), do **not** force `Content-Type: application/json` — build those calls with `@Multipart` Retrofit methods so OkHttp sets the correct multipart boundary header instead.

### 22.5 TokenAuthenticator.java responsibility

```text
On 401:
1. Read refresh_token from SessionManager.
2. Call POST /auth/refresh.
3. Save new access_token and refresh_token.
4. Retry the original request once.
5. If refresh fails, clear session and route to login.
```

### 22.6 CreditOpsApi.java — baseline interface (extend with Sprint 14 methods)

The Sprint 13 template below covers auth, devices, users, reports, receipts, and field review. **It must be extended** with Retrofit methods for the Sprint 14 surfaces in §7–§12 (customer onboarding CRUD + evidences + guarantors + GPS verifications + submit/approve/reject/return, duplicate-check, profile-completeness, loan-eligibility-check, transfer-officer, collections/due-schedule, targets) before Sprint 14 screens can be wired up.

```java
package com.creditops.data.remote;

import com.creditops.data.model.ApiResponse;
import com.creditops.data.model.auth.ChangePinRequest;
import com.creditops.data.model.auth.LoginRequest;
import com.creditops.data.model.auth.LoginResponse;
import com.creditops.data.model.auth.RefreshRequest;
import com.creditops.data.model.devices.DeviceRegisterRequest;
import com.creditops.data.model.devices.DisableDeviceRequest;
import com.creditops.data.model.field.ReviewFieldRecordRequest;
import com.creditops.data.model.users.CreateUserRequest;
import com.creditops.data.model.users.ForceLogoutRequest;
import com.creditops.data.model.users.ResetPinRequest;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface CreditOpsApi {
    @POST("auth/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    @POST("auth/refresh")
    Call<LoginResponse> refresh(@Body RefreshRequest request);

    @GET("auth/me")
    Call<ApiResponse<Object>> me();

    @POST("auth/logout")
    Call<ApiResponse<Object>> logout();

    @POST("auth/change-pin")
    Call<ApiResponse<Object>> changePin(@Body ChangePinRequest request);

    @GET("users")
    Call<ApiResponse<Object>> users(
            @Query("role") String role, @Query("status") String status,
            @Query("search") String search, @Query("page") Integer page, @Query("per_page") Integer perPage);

    @POST("users")
    Call<ApiResponse<Object>> createUser(@Body CreateUserRequest request);

    @POST("users/{user}/reset-pin")
    Call<ApiResponse<Object>> resetPin(@Path("user") long userId, @Body ResetPinRequest request);

    @POST("users/{user}/force-logout")
    Call<ApiResponse<Object>> forceLogout(@Path("user") long userId, @Body ForceLogoutRequest request);

    @GET("devices")
    Call<ApiResponse<Object>> devices(
            @Query("status") String status, @Query("user_id") Long userId,
            @Query("page") Integer page, @Query("per_page") Integer perPage);

    @POST("devices/register")
    Call<ApiResponse<Object>> registerDevice(@Body DeviceRegisterRequest request);

    @POST("devices/{userDevice}/disable")
    Call<ApiResponse<Object>> disableDevice(@Path("userDevice") long userDeviceId, @Body DisableDeviceRequest request);

    @GET("reports/summary")
    Call<ApiResponse<Object>> summaryReport();

    @GET("reports/collections")
    Call<ApiResponse<Object>> collectionsReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("reports/loans")
    Call<ApiResponse<Object>> loansReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("reports/officers")
    Call<ApiResponse<Object>> officersReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("repayments/{repayment}/receipt")
    Call<ApiResponse<Object>> repaymentReceipt(@Path("repayment") long repaymentId);

    @POST("field-visits/{fieldVisit}/review")
    Call<ApiResponse<Object>> reviewFieldVisit(@Path("fieldVisit") long fieldVisitId, @Body ReviewFieldRecordRequest request);

    @POST("field-evidences/{fieldEvidence}/review")
    Call<ApiResponse<Object>> reviewFieldEvidence(@Path("fieldEvidence") long fieldEvidenceId, @Body ReviewFieldRecordRequest request);

    @GET("system/support/overview")
    Call<ApiResponse<Object>> supportOverview();

    @GET("system/support/users")
    Call<ApiResponse<Object>> supportUsers(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("system/support/devices")
    Call<ApiResponse<Object>> supportDevices(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("system/support/audit-events")
    Call<ApiResponse<Object>> supportAuditEvents(@Query("page") Integer page, @Query("per_page") Integer perPage);

    // --- Sprint 14: to be added ---
    // customer-onboardings (CRUD, evidences, guarantors, gps-verifications, submit, approve, reject, return)
    // customers/duplicate-check, customers/{id}/profile-completeness, customers/{id}/loan-eligibility-check
    // customers/{id}/transfer-officer
    // collections/due-schedule
    // targets, targets/my-current
}
```

---

## 23. Integration order (build sequence for a coding agent)

```text
1. API client foundation: Retrofit + OkHttp, SessionManager, AuthInterceptor, TokenAuthenticator.
2. Authentication flow: login, refresh, me, logout, change-pin; persist permissions[] and must_change_pin.
3. Device registration: register after login; handle disabled-device 403 by blocking app access.
4. Role + permission-based navigation: permissions[] → feature visibility; role → grouping/labels (§5).
5. Customer onboarding pipeline: draft → evidence → guarantors → gps-verifications → submit → (manager) approve/reject/return (§7).
6. Profile completeness + loan eligibility gates before loan application (§8).
7. Loan lifecycle: apply, approve, reject, disburse (§9).
8. Collections: due-schedule as primary FO screen; legacy endpoints as secondary (§11).
9. Repayments: idempotent create, receipt, allocation display (§10).
10. Officer targets (§12).
11. Field visits + evidence + review workflow (§13).
12. Cash sessions + cash entries (§14, bm/rm only).
13. Reports center (§15) and dashboards (§16).
14. Reference/enum loading, regions/branches, audit logs (§17).
15. Staff management + sysadmin support portal, kept as a distinct mode (§18, §19).
16. Offline sync: client_uuid generation, local drafts, /sync/batch, multipart uploads (§20).
```

## 24. Completion checklist

```text
[ ] Retrofit client compiles, ApiClient/AuthInterceptor/TokenAuthenticator in place
[ ] Login works against production; permissions[] and must_change_pin persisted
[ ] Refresh token flow works; disabled-device 403 handled
[ ] Device registration works
[ ] Role + permission-based navigation implemented (not role-only)
[ ] must_change_pin redirects correctly before dashboard
[ ] Customer onboarding wizard: draft, evidence, guarantors, GPS, submit — with 422 messages surfaced
[ ] Onboarding review (approve/reject/return) works for bm/rm/ceo
[ ] Duplicate-check integrated into onboarding creation
[ ] Profile completeness + loan-eligibility-check gate the loan application button
[ ] Loan approve/reject/disburse works for bm
[ ] Collections due-schedule is the primary FO daily screen
[ ] Repayment creation uses fresh idempotency_key; allocation breakdown shown
[ ] Repayment receipt screen works
[ ] Officer targets screen excludes collection_amount
[ ] Field visit + evidence multipart upload works
[ ] Field/evidence review screen works for bm/rm/ceo/auditor; badges shown to all viewers
[ ] Cash session + cash entry flows work for bm/rm
[ ] Reports screen hidden from sys_admin
[ ] Sysadmin support portal kept as separate mode, requires support_reason on sensitive actions
[ ] Offline sync batch + client_uuid generation implemented
[ ] Logout clears local session entirely
```

---

## Sprint 16 Android Addendum: Device Administration, Audits, PIN Recovery, and Remote Wipe

See `docs/sprint16-android-device-pin-recovery-api-contract.md` for the complete Sprint 16 mobile API contract and behavior notes.

Client additions:

- Stable Android device identity stored locally and sent silently during login, device registration, and PIN recovery.
- sys_admin Devices tab connected to `/api/v1/system/support/devices`.
- sys_admin device actions connected to disable, reactivate, remote wipe, and remove endpoints.
- sys_admin Audits tab connected to `/api/v1/system/support/audit-events`.
- Forgot PIN flow connected to `/api/v1/auth/forgot-pin/start`, `/verify`, and `/reset`.
- First-time PIN change now leads to security questions setup through `/api/v1/auth/security-questions/setup`.
- Remote wipe polling uses `/api/v1/devices/commands/pending` and `/api/v1/devices/commands/{deviceCommand}/acknowledge`.
- Global connection-lost state is a modal overlay with blurred background and automatic retry.

Backend Scribe reference:

- Sprint 16 backend main commit: `a348cd3`
- Server tests at merge: `89 passed (627 assertions)`
- Scribe docs were regenerated after Sprint 16 routes were added.
