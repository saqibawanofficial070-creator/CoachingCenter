# Coaching Center Manager - offline Android app

Kotlin + Jetpack Compose + Room (SQLite). No Firebase, no internet, no paid APIs.

## Features
- License: master-password activation (7/15/30 days, 3/6 months, 1 year), auto-lock on expiry, clock-tamper detection, data never deleted.
- Classes & students: add / edit / delete, search, class-wise filter.
- Attendance: per-student Present/Absent, Select All Present, one Save, automatic parent SMS, duplicate attendance and SMS blocked.
- SMS engine: SIM-based, persistent queue, foreground service, one at a time, >= 3 s interval, Sent / Failed / Pending, pause / resume / retry, resumes after app restart or reboot, dual-SIM choice.
- Fees: monthly records, Mark Received, partial payments, outstanding balances, payment history, fee reminder SMS (Select All Due or pick students).
- Dashboard: totals, today's attendance, monthly %, fees, 6-month charts, SMS statistics.
- Backup: CoachingCenter folder (Students/Classes/Attendance/Fees/Payments/SMS_History .xlsx + CompleteBackup.db) via Storage Access Framework; restore on any phone; restore never touches the license.

See INSTALL_AND_ACTIVATION.md for build, install and customer activation.
