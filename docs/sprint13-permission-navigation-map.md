# CreditOps Android Permission and Navigation Map

## 1. Core principle

Android should not hard-code access only by role. Use:

```text
permissions[] from auth response
```

for feature visibility.

## 2. Navigation groups

### Field Officer

Show:

```text
Customers
Loans
Repayments
Field Visits
Field Evidence
My Reports
Profile
```

Hide:

```text
Staff Management
PIN Reset for others
Device disable for others
Field review actions
Sysadmin support
```

### Branch Manager

Show:

```text
Branch Dashboard
Staff FO Management
PIN Reset for own branch FO
Device disable for own branch FO
Loan approvals
Cash sessions
Reports
Field review
Repayment receipts
Audit branch view
```

### Regional Manager

Show:

```text
Regional Dashboard
BM/FO visibility in own region
PIN reset in own region
Device disable in own region
Reports
Field review
Audit region view
```

### CEO

Show:

```text
Executive Dashboard
All business reports
All staff visibility except sysadmin operations
Repayment receipts
Field review
Audit visibility
```

### Auditor

Show:

```text
Audit logs
Reports
Receipts
Field review
Read-only business visibility
```

### Sys Admin

Show:

```text
Support portal
Users support
Devices support
Audit support
System health
Create fallback/support accounts
Reset PIN with support reason
Force logout with support reason
Disable device with support reason
```

Hide:

```text
Customers
Loans
Repayments business entry
Cash operations
Business reports
Field review business routes
```

## 3. Permission examples

```text
system.portal.access -> show sysadmin support portal
users.create.any -> show sysadmin create user fallback
users.create.fo -> show branch FO creation
users.reset_pin -> show reset PIN action
devices.disable -> show scoped device disable
devices.disable.any -> show sysadmin device disable
reports.view -> show reports center
repayments.receipt -> show receipt action
field_visits.review -> show field visit review action
field_evidence.review -> show field evidence review action
```

## 4. PIN rule

If auth user payload has:

```text
must_change_pin = true
```

Android must navigate to the change PIN screen before showing the main dashboard.
