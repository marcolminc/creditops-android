# Customer Onboarding Client/Server Consistency Notes

This document records the Android fields that are intentionally mapped to Sprint 14 backend fields.

## Section 1: Customer details

Android field | Backend payload
--- | ---
Full name | `customer.full_name`
Phone | `customer.phone`
Gender | `customer.gender`
Identity type | `customer.identity_document_type`
Identity number | `customer.identity_document_number`

Optional backend fields not collected in Android at this stage: `customer.date_of_birth`, `customer.address`.
They are not required for submission; GPS verification is used for location proof.

## Section 2: Business / employment details

Android field | Backend payload
--- | ---
Customer type | `business.business_type`
Business name | `business.business_name` for `small` / `medium` only
Monthly revenue estimate | `business.monthly_revenue_estimate` for `small` / `medium` only
Current takeaway amount | `business.current_takeaway_amount` for `employment` only
Business / employment age | `business.business_age_months`

## Section 3: Location / GPS

Android action | Backend payload / endpoint
--- | ---
Capture customer home GPS | `location.home_latitude`, `location.home_longitude`, `location.home_accuracy_m`, plus `verification_type=customer_home`
Capture business / workplace GPS | `location.business_latitude`, `location.business_longitude`, `location.business_accuracy_m`, plus `verification_type=customer_business`

Manual coordinate entry is intentionally not exposed. Coordinates are captured by device GPS.

## Section 4: Guarantors

Android field | Backend payload
--- | ---
Guarantor position | `guarantor_position`
Full name | `full_name`
Phone | `phone`
Relationship | `relationship`
Home address / landmark | `address`
Identity type | `identity_document_type`
Identity number | `identity_document_number`
Workplace / business type | `workplace_or_business_type`
Workplace / business name | `workplace_or_business_name`
Workplace / business landmark | `workplace_or_business_address`
Home GPS | `home_latitude`, `home_longitude`, `home_accuracy_m`, plus `verification_type=guarantor_home`
Workplace GPS | `workplace_latitude`, `workplace_longitude`, `workplace_accuracy_m`, plus `verification_type=guarantor_workplace`
Collateral description | `collateral_description`
Collateral estimated value | `collateral_estimated_value`
Collateral GPS | `verification_type=collateral_location`

## Section 5: Customer evidences

Evidence card | Backend `evidence_type`
--- | ---
Customer photo | `customer_photo`
Identity document front | `identity_document_front`
Identity document back | `identity_document_back`
Home photo | `home_photo`
Business photo | `business_photo`
Stock / asset photo | `asset_inventory_photo`
Salary slip | `salary_slip`

All customer evidences are captured inside the app through the device camera and sent using multipart upload.

## Section 6: Guarantor evidences

Evidence card | Backend `evidence_type`
--- | ---
Guarantor identity front | `guarantor_identity_document_front`
Guarantor identity back | `guarantor_identity_document_back`
Guarantor home photo | `guarantor_home_photo`
Guarantor workplace photo | `guarantor_workplace_photo`
Guarantor collateral photo | `guarantor_collateral_photo`

Guarantor evidence is linked to the saved guarantor id.

## Section 7: Review & submit

Only this section enforces the complete submission checklist. Earlier sections support partial draft saving so field officers can stop and resume.

Submission still uses the backend lifecycle:

`draft -> submitted -> approved -> customer created`

Therefore an onboarding that is submitted successfully appears in the onboarding/drafts review list until approval creates the customer record.

## Local-first sync policy added in Phase 2I

The Android onboarding wizard is now local-first. A section save always writes the values to the device first, then attempts server sync only for the section being saved.

Section | Server sync policy
--- | ---
Customer details | Creates/updates the draft through `POST /customer-onboardings` once name, phone, and customer type are valid.
Business / employment details | Creates/updates the same draft through `POST /customer-onboardings`.
Location / GPS | Syncs only customer/business GPS using `POST /customer-onboardings/{id}/gps-verifications` after the draft id exists.
Guarantors | Syncs guarantor details through `POST /customer-onboardings/{id}/guarantors`. Accuracy values are not sent inside the guarantor detail body; GPS accuracy is sent as integer `accuracy_m` in the GPS verification endpoint.
Customer evidences | Uploads only customer evidence through `POST /customer-onboardings/{id}/evidences`. It does not re-sync guarantor/location sections.
Guarantor evidences | Uploads only guarantor evidence through `POST /customer-onboardings/{id}/guarantors/{guarantor}/evidences`. If a guarantor has no server id yet, Android syncs that one guarantor detail first, without syncing unrelated sections.
Review & submit | Performs the full lifecycle validation and submit call.

This prevents one section's validation problem from appearing while the officer is working in another section. Section dots show `✓` when server synced, `•` when saved locally, and `!` when that specific section has a sync problem.

All GPS accuracy values sent to backend endpoints are rounded to integer metres. Multipart evidence upload sends `accuracy_m` as text containing an integer when accuracy is available.

HTTP 429 responses now trigger a user-visible rate-limit flow: the client retries once in the background and, if still rate-limited, shows a countdown overlay based on the server `Retry-After` header.
