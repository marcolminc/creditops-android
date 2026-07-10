# CreditOps Android API Contract — Sprint 14

Base path:

/api/v1

Authentication:

Authorization: Bearer <sanctum_token>
Accept: application/json
Content-Type: application/json

For file uploads:

Authorization: Bearer <sanctum_token>
Accept: application/json
Content-Type: multipart/form-data


1. MAIN ANDROID ROLES

fo        Field Officer
bm        Branch Manager
rm        Regional Manager
ceo       CEO
auditor   Auditor
sys_admin System Admin


2. CUSTOMER ONBOARDING

2.1 Create draft onboarding

POST /api/v1/customer-onboardings

Allowed role:

fo

Request JSON:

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

Business type values:

small
medium
employment

Identity document type values:

voters_card
passport
nida
drivers_license

Important rules:

- Always create onboarding as draft first.
- Do not submit during create request.
- For employment, current_takeaway_amount is required.
- For small/medium businesses, two guarantors are required before submit.


2.2 List onboardings

GET /api/v1/customer-onboardings

Query parameters:

status=draft|submitted|returned|approved|rejected
business_type=small|medium|employment
sync_status=synced|pending
officer_id=<id>
per_page=15


2.3 View onboarding

GET /api/v1/customer-onboardings/{customerOnboarding}


2.4 Upload onboarding evidence

POST /api/v1/customer-onboardings/{customerOnboarding}/evidences

Use multipart/form-data.

Evidence type values:

identity_document_front
identity_document_back
customer_photo
salary_slip
business_photo
home_photo
asset_inventory_photo
other

Multipart fields:

file=<binary>
evidence_type=identity_document_front
client_uuid=<uuid>
latitude=-6.8100000
longitude=39.2800000
accuracy_m=10
captured_at=2026-07-10T13:30:00+03:00
notes=Optional notes

Submission requirements:

All customers:
- identity_document_front
- identity_document_back
- customer_home GPS verification
- customer_business GPS verification

Employment:
- current_takeaway_amount
- salary_slip

Small/Medium:
- asset_inventory_photo
- two guarantors
- guarantor identity front/back
- guarantor collateral evidence
- guarantor home/workplace/collateral GPS verification


2.5 Guarantors

POST /api/v1/customer-onboardings/{customerOnboarding}/guarantors
GET  /api/v1/customer-onboardings/{customerOnboarding}/guarantors

Request JSON:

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


2.6 Upload guarantor evidence

POST /api/v1/customer-onboardings/{customerOnboarding}/guarantors/{guarantor}/evidences

Evidence type values:

guarantor_identity_document_front
guarantor_identity_document_back
guarantor_collateral_photo
guarantor_collateral_document
guarantor_home_photo
guarantor_workplace_photo
other


2.7 GPS verification

POST /api/v1/customer-onboardings/{customerOnboarding}/gps-verifications

Verification type values:

customer_home
customer_business
guarantor_home
guarantor_workplace
collateral_location

Verification status values:

verified
flagged

Request JSON:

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


2.8 Submit onboarding

POST /api/v1/customer-onboardings/{customerOnboarding}/submit

Allowed role:

fo

Allowed status before submit:

draft
returned

Common 422 messages:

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


2.9 Approve, reject, return

POST /api/v1/customer-onboardings/{customerOnboarding}/approve
POST /api/v1/customer-onboardings/{customerOnboarding}/reject
POST /api/v1/customer-onboardings/{customerOnboarding}/return

Reviewer roles:

bm
rm
ceo

Approval result:

- Creates customer record.
- Links onboarding.customer_id.
- Sets onboarding status to approved.
- Customer owner/officer remains the original onboarding FO.


3. DUPLICATE CHECK

POST /api/v1/customers/duplicate-check

Request JSON:

{
  "phone": "0712345678",
  "identity_document_number": "19940521123456789000",
  "customer_name": "Asha Mteja",
  "business_name": "Asha Shop",
  "latitude": -6.8200000,
  "longitude": 39.2900000
}

Android behavior:

- If duplicate is returned, warn/block normal submission.
- Escalate to review instead of creating duplicate customer.


4. PROFILE COMPLETENESS

GET /api/v1/customers/{customer}/profile-completeness

Response keys:

customer_id
customer_name
business_type
profile_completeness_percent
classification
loan_readiness
source
onboarding_id
sections
missing_items

Classification values:

complete
acceptable
shallow
incomplete

Loan readiness values:

ready_for_loan_review
requires_manager_review
block_loan_application

Android rule:

- Show profile completeness percent on customer profile.
- Disable normal loan application when loan_readiness = block_loan_application.
- Show manager review warning when loan_readiness = requires_manager_review.


5. LOAN ELIGIBILITY PRE-CHECK

POST /api/v1/customers/{customer}/loan-eligibility-check

Response keys:

customer_id
customer_name
business_type
profile_completeness_percent
classification
eligible_for_application
loan_readiness
manager_review_required
block_reason
missing_items
profile_summary

Decision thresholds:

>= 85%  eligible, ready_for_loan_review
70-84%  eligible, requires_manager_review
< 70%   blocked, block_loan_application


6. CUSTOMER TRANSFER

POST /api/v1/customers/{customer}/transfer-officer

Allowed roles:

bm
rm
ceo

Request JSON:

{
  "to_officer_id": 15,
  "reason": "Customer moved to another field officer area."
}

Rules:

- FO cannot transfer customers.
- Customer should not be duplicated for reassignment.
- Transfer creates history and updates customer officer/branch/region.


7. COLLECTION DUE SCHEDULE

GET /api/v1/collections/due-schedule

Query parameters:

as_of=2026-07-10
officer_id=12
branch_id=3
repayment_cycle=weekly|monthly

Main summary keys:

today_due_amount
arrears_amount
total_collectable
collected_today
remaining_amount
achievement_percent
customer_count
installment_count
refreshed_overdue_count

Customer item keys:

customer_id
customer_name
phone
business_name
business_type
customer_status
loan_id
loan_status
repayment_cycle
salary_due_day
today_due_amount
arrears_amount
total_collectable
earliest_due_date
installment_count
gps
installments

Android behavior:

- This is the main FO daily collection screen.
- Group by customer.
- Show today due, arrears, total collectable.
- Use GPS for map/customer visit planning.


8. LEGACY COLLECTION ENDPOINTS

These remain available but are now installment-schedule based:

GET  /api/v1/collections/due-loans
GET  /api/v1/collections/arrears-aging
GET  /api/v1/collections/defaulters
POST /api/v1/collections/refresh-loan-statuses

Important:

- Do not calculate due loans using disbursed_at + term_days on Android.
- Backend source of truth is loan_installment_schedules.
- Prefer /collections/due-schedule for daily FO work.


9. REPAYMENTS

9.1 Create repayment

POST /api/v1/repayments

Request JSON:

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

Method values:

cash
mobile_money
bank

Expected behavior:

- Creates repayment.
- Reduces loan outstanding balance.
- Allocates payment to oldest unpaid installment schedules first.
- Paid installment becomes paid.
- Partly paid installment becomes partial.
- Fully settled loan becomes closed.

Response meta contains installment_allocation.


9.2 Other repayment endpoints

GET /api/v1/repayments
GET /api/v1/repayments/{repayment}
GET /api/v1/repayments/{repayment}/receipt
GET /api/v1/collections/customers/{customer}/repayment-history


10. OFFICER TARGETS

GET  /api/v1/targets
GET  /api/v1/targets/my-current
POST /api/v1/targets

Target type values:

customer_acquisition
loan_amount
arrears_reduction
active_customers

Removed target:

collection_amount

Do not use collection_amount in Android.

Target units:

customer_acquisition = count
loan_amount = amount
arrears_reduction = percent
active_customers = count

Arrears reduction KPI:

outside_sums_percent = overdue unpaid installment balance / active/defaulted outstanding portfolio * 100

Lower is better.
Target is achieved when actual_value <= target_value.


11. ANDROID OFFLINE SYNC NOTES

Recommended local behavior:

- Generate client_uuid for onboarding, evidence, guarantors, GPS verification, and repayments.
- Save drafts locally.
- Autosave each validated step locally.
- Sync JSON onboarding drafts through /customer-onboardings/sync.
- Upload files separately using multipart endpoints.
- Use idempotency_key for repayments.


12. IMPORTANT ANDROID UI RULES

- Top app bar and bottom navigation remain fixed.
- Customer profile shows profile completeness percent.
- Loan application button is disabled if loan_readiness = block_loan_application.
- Employment onboarding must show current_takeaway_amount and salary_slip upload.
- Small/medium onboarding must show two guarantor sections.
- FO collection screen should use /collections/due-schedule.
- Arrears KPI should be displayed as outside sums percentage, lower is better.
- Do not show collection_amount target anywhere.
