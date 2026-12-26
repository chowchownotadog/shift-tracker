# Shift Tracker

Android app (APK + home-screen widget) for rotating 12-hour shifts in Singapore. Tracks shifts and works out pay in SGD.

- Shifts are saved inside the app (no phone calendar). Pick a shift per day, or repeat a pattern for 4–26 weeks.
- Singapore public holidays from MOM for 2026 and 2027 are built in. A holiday on a Sunday pays PH rates on the Sunday; the Monday after pays normal rates. Any day can be marked as a public holiday by hand.
- Pay cycle 16th to 15th by shift start date; payday the 27th. Gross = basic + shifts that have ended.
- Rates are editable in the app.

## Pay rules (defaults)
| Shift | Normal | Public holiday |
| --- | --- | --- |
| DAY | $70.00 | $321.76 |
| NIGHT | $110.00 | $361.76 |
| REST OT DAY | $326.76 | $578.52 |
| REST OT NIGHT | $366.76 | $618.52 |
| OFF OT DAY | $263.82 | $515.58 |
| OFF OT NIGHT | $303.82 | $555.58 |

A public holiday adds 2 to the multiplier (Off OT 1.5 → 3.5, Rest OT 2 → 4, normal 0 → 2). Allowances and the $5 OT extra are never multiplied.

## Build
- Tests: `javac -encoding UTF-8 -d out app/src/main/java/com/jiayi/shifttracker/{Pay,Holidays,Roster}.java test/PayTest.java && java -cp out PayTest`
- APK: GitHub Actions runs the pay tests, builds a signed release APK on every push to `main`, and attaches it to the release for that version (Releases page). It is signed with a fixed key kept in the repo secrets `SIGNING_KEYSTORE_B64` and `SIGNING_PASSWORD`, so new versions install over old ones and keep your shifts. Local builds: `gradle :app:assembleDebug` (Gradle 8.7, JDK 17).
