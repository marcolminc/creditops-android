# CreditOps Sprint 13 Android Integration Plan

## 1. Current starting point

The production backend is ready for Android integration from:

```text
tag: sprint12-production-permissions-sysadmin-support-v1
base_url: https://creditops-api.duckdns.org/api/v1
health_url: https://creditops-api.duckdns.org/health
```

This repository currently contains the backend only. No Android Gradle project is present in `/opt/creditops`.

## 2. Sprint 13 goal

Connect the Android application to the production backend using:

```text
Retrofit/OkHttp
Bearer access token
Refresh token flow
Device registration
Role-based navigation
Permission-based feature flags
PIN change enforcement
Reports
Repayment receipts
Field review workflow
```

## 3. Required Android modules

Recommended Java/XML Android package structure:

```text
app/src/main/java/com/creditops/
  data/
    remote/
      ApiClient.java
      CreditOpsApi.java
      AuthInterceptor.java
      TokenAuthenticator.java
    model/
      auth/
      users/
      devices/
      reports/
      field/
      repayments/
    repository/
      AuthRepository.java
      UserRepository.java
      DeviceRepository.java
      ReportRepository.java
      FieldRepository.java
      RepaymentRepository.java
  session/
    SessionManager.java
    PermissionManager.java
  ui/
    auth/
    pin/
    dashboard/
    users/
    reports/
    fieldreview/
    receipts/
    support/
```

## 4. Integration order

### Task 1: API client foundation

```text
Add Retrofit + OkHttp
Create CreditOpsApi interface
Create SessionManager
Create AuthInterceptor
Create TokenAuthenticator
```

### Task 2: Authentication flow

```text
POST /auth/login
POST /auth/refresh
GET /auth/me
POST /auth/logout
POST /auth/change-pin
```

Android behavior:

```text
Login saves access_token, refresh_token, expiry values, user, permissions.
If must_change_pin = true, navigate to force PIN change screen.
If access token expires, refresh automatically.
If refresh fails, logout and return to login.
```

### Task 3: Device registration

```text
POST /devices/register
GET /devices
POST /devices/{userDevice}/disable
```

Android behavior:

```text
Register device after login.
Handle disabled-device 403 by blocking app access and showing support message.
```

### Task 4: Role and permission navigation

Android should use both:

```text
role
permissions[]
```

Rule:

```text
permissions[] controls feature visibility.
role controls navigation grouping and hierarchy labels.
```

### Task 5: Reports center

```text
GET /reports/summary
GET /reports/collections
GET /reports/loans
GET /reports/officers
```

Visible to:

```text
fo, bm, rm, ceo, auditor
```

Blocked for:

```text
sys_admin
```

### Task 6: Repayment receipt

```text
GET /repayments/{repayment}/receipt
```

Use for:

```text
Receipt preview
Receipt sharing
Customer verification display
```

### Task 7: Field review workflow

```text
GET /field-visits?review_status=pending
POST /field-visits/{fieldVisit}/review
GET /field-evidences?review_status=pending
POST /field-evidences/{fieldEvidence}/review
```

Visible review action to:

```text
bm, rm, ceo, auditor
```

Blocked for:

```text
fo, sys_admin
```

### Task 8: Sysadmin support portal separation

Sysadmin support portal endpoints:

```text
GET /system/support/overview
GET /system/support/users
GET /system/support/devices
GET /system/support/audit-events
```

These are for a web/admin support interface. They should not be mixed into normal Android business flows unless the Android app intentionally includes a separate sys_admin support mode.

## 5. Completion checklist

```text
[ ] Android project added or linked
[ ] Retrofit client compiles
[ ] Login works against production
[ ] Refresh token works
[ ] auth/me permissions loaded
[ ] must_change_pin redirects correctly
[ ] device registration works
[ ] disabled-device handling works
[ ] role-based bottom navigation works
[ ] reports screen works
[ ] repayment receipt screen works
[ ] field review screen works
[ ] logout clears local session
```
