# Security Summary

**Reviewed Files**: 14
**Issues Resolved**: 7

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Cloud Backup Exposure | `app/src/main/AndroidManifest.xml` | 19 | Android auto-backup was enabled with empty exclusion rules, allowing unencrypted patient records and caretaker numbers to be included in backups. | Medium | Fixed | Disabled auto-backup (`android:allowBackup="false"`) and excluded local database and preference files in `backup_rules.xml` and `data_extraction_rules.xml`. |
| Dialer & SMS Number Sanitization | `app/src/main/java/com/example/alarm/CareDoseAlarmScheduler.kt` | 403 | Raw phone strings were passed directly to `tel:`/`smsto:` intents and logged in `Log.e` on failure. | Medium | Fixed | Added `sanitizePhoneNumber` to allow only `+` and digits (blocking `*`, `#`, `;`, `,` control codes) and redacted phone numbers from log messages. |
| Broadcast Action Validation | `app/src/main/java/com/example/alarm/CareDoseReceivers.kt` | 82, 262 | `BootCompletedReceiver` ran without checking `intent.action`, and `DoseActionReceiver` did not allowlist `actionType`. | Medium | Fixed | Verified `ACTION_BOOT_COMPLETED`/`ACTION_MY_PACKAGE_REPLACED` on boot receiver and allowlisted valid dose notification action types. |
| Local Database User Scoping | `app/src/main/java/com/example/local/LocalCareDatabase.kt` | 181 | Room update and delete queries matched only by record ID without checking `userId`. | Medium | Fixed | Scoped all Room `UPDATE` and `DELETE` statements with `AND userId = :userId`. |
| Sign-Out Cache Cleanup | `app/src/main/java/com/example/auth/AuthHelper.kt` | 224 | Cached alarm schedules and caretaker phone numbers remained in `SharedPreferences` after signing out. | Low | Fixed | Added `AlarmScheduleStore.clearAll(context)` and called it during sign-out. |
| Error Log Privacy | `app/src/main/java/com/example/data/FirestoreErrorHandler.kt` | 35 | User email addresses were written to system error logs on Firestore errors. | Low | Fixed | Removed raw email fields from error log payloads. |
| Web CSP & Backup Import Validation | `web/index.html`, `web/app.js` | 8, 120 | The web app lacked a Content Security Policy and trusted imported JSON backup fields without validation or prototype-key filtering. | High | Fixed | Added a strict Content Security Policy meta header, `no-referrer` policy, 2 MB file size limit, and `sanitizeImportedState` to validate IDs, colors, phone numbers, times, and keys on import and load. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Cloud Database Rules | `firestore.rules` | Requires Firebase sign-in and enforces strict per-user document ownership (`request.auth.uid == userId`), field allowlists, and type/length validation. |
| Google Sign-In | `app/src/main/java/com/example/auth/AuthHelper.kt` | Uses Android Credential Manager Google ID tokens with graceful uninitialized Firebase fallback. |
| Web Rendering | `web/app.js` | Escapes all user-entered names, dosages, notes, and messages with `escapeHtml` before rendering. |

## PoC Verification

### Dialer Control Code & Unsanitized Web Import Prevention

#### Summary
| Field | Value |
|---|---|
| Issue Type | Dialer URI Injection & Unsanitized JSON Import |
| Impact | Medium / High |
| Affected File | `app/src/main/java/com/example/alarm/CareDoseAlarmScheduler.kt:403`, `web/app.js:120` |
| Test Scenario | Supplying `*#21#` or `+919876543210;123` as a caretaker phone number, and importing a JSON backup containing `__proto__`, an invalid `colorHex` (`red;background-image:url(...)`), or a `*#06#` phone string. |

#### How It Was Fixed
Added `sanitizePhoneNumber` on Android and `sanitizePhone` + `sanitizeColor` + `sanitizeImportedState` on Web to strip non-standard characters and reject malformed values before rendering links or launching dialer/SMS actions.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Test phone input `*#21#` enters `CareDoseAlarmScheduler.sanitizePhoneNumber` (`CareDoseAlarmScheduler.kt:403`) or `sanitizePhone` (`web/app.js:96`). | Special characters `*` and `#` detected |
| 2 | Both sanitizers return an empty string `""` before `buildCallIntent` / `tel:` link generation. | Dialer/SMS intent is blocked |
| 3 | Crafted backup JSON enters `sanitizeImportedState` (`web/app.js:120`), which skips `__proto__`/`constructor`/`prototype` keys and resets invalid colors to `#0F6B66`. | **Handled Safely** |

#### Conclusion
**Fix Verified** - Verified with automated Robolectric unit tests (`gradle :app:testDebugUnitTest`) and Node syntax validation, confirming control codes are rejected, local caches wipe on sign-out, Room deletions stay scoped by user ID, and Web JSON imports are sanitized.
