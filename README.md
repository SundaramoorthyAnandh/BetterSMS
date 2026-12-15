# BetterSMS

A smart, private SMS manager for Android with a dark frosted-glass look, an accent colour you pick and a choice of fonts.
Every message is sorted automatically, OTPs get their own assistant, scams are flagged before you
tap, and the whole app sits behind your fingerprint. It has **no internet permission**, so nothing
leaves your phone.

| Home | Teal + Manrope | OTP | Scam warning |
|---|---|---|---|
| ![](docs/screenshots/01_home.jpg) | ![](docs/screenshots/02_home_teal_manrope.jpg) | ![](docs/screenshots/03_otp_chat.jpg) | ![](docs/screenshots/04_scam_chat.jpg) |

| Settings | Security Center | Fingerprint lock | Onboarding |
|---|---|---|---|
| ![](docs/screenshots/05_settings.jpg) | ![](docs/screenshots/06_security_center.jpg) | ![](docs/screenshots/07_lock.jpg) | ![](docs/screenshots/08_onboarding.jpg) |

| Dual-SIM chat | SIM picker | Bills | Daily bill pop-up |
|---|---|---|---|
| ![](docs/screenshots/09_dual_sim_chat.jpg) | ![](docs/screenshots/10_sim_picker_dialog.jpg) | ![](docs/screenshots/11_bills.jpg) | ![](docs/screenshots/12_bill_popup_dialog.jpg) |

## Install

1. Download `dist/BetterSMS-v1.4.0.apk` from this repo, or the `BetterSMS-apk` artifact of the latest
   **Build APK** GitHub Actions run.
2. Open it on your phone and allow "Install unknown apps" for your browser or file manager when asked.
3. Follow the 3 setup steps: allow SMS access, make BetterSMS your default SMS app (recommended), and
   turn on fingerprint lock.

Requires Android 8.0 (API 26) or newer.

## Features

### Smart categories
Messages are sorted on-device into **Personal, OTP, Transactions, Bills, Offers, Updates and Spam**.
The classifier combines keyword scoring with sender analysis, including India's TRAI DLT sender headers
(`AX-HDFCBK-S`, `BZ-MYNTRA-P`, and so on: the `-P/-S/-T/-G` suffix tells promotional, service,
transactional and government senders apart). A bank thread shows up under both OTP and Transactions,
each with its latest matching message. You can pin any sender to a category from the chat menu.
Transaction alerts show the amount as a debit or credit pill.

### OTP assistant
- Finds the code reliably and skips amounts, card or account digits, dates, reference numbers and
  phone numbers. Also handles `G-123456`, `<#>` and alphanumeric codes.
- Active OTPs are pinned to the top of the inbox with a big code, a live expiry countdown (read from
  "valid for 10 mins" in the message) and a one-tap **Copy**.
- The notification has a **Copy** button and dismisses itself when the code expires. On the lock
  screen the code is hidden and Copy requires unlocking the phone.
- Codes are copied as *sensitive*, so the Android 13+ clipboard preview and keyboards don't show
  them, and the clipboard is cleared after 30 s, 1 min or 2 min (you choose).
- Optional auto-copy on arrival, which never runs for suspicious messages.
- Optional auto-delete of old OTP messages after 1 h, 24 h or 7 days (needs default SMS app).

### Sending & dual SIM
- Every message you send appears in the chat right away as "Sending…", then shows as sent, or as
  "Not sent · tap to retry". BetterSMS keeps its own encrypted record of sent messages, so they don't
  disappear on phones (some Vivo, Xiaomi and Oppo builds) that never save SMS sent by an app that isn't
  the default. When the system SMS store saves a copy, BetterSMS merges the two so you never see doubles.
- On dual-SIM phones you choose how to send in **Settings › SIM for sending**: *Ask every time*
  (default), *Phone's default SIM*, or always SIM 1 or always SIM 2.
- When BetterSMS asks, the picker shows each SIM with its carrier and marks the one the conversation's
  last message arrived on ("Received here"). Tick "Always use this SIM" to stop being asked.
- A chip above the message box shows which SIM will send. Tap it to switch SIM for that chat.
- Each message shows the SIM it used (e.g. `12:50 PM · SIM 2`).
- Replies from a notification go out on the SIM the message arrived on, unless you picked a fixed SIM.

### Look
- Dark frosted glass: a still, soft glow in your accent colour sits behind everything. The top bar,
  search, filter chips and message box are real backdrop blur (Android 12+), so messages blur as they
  scroll under them. Cards and settings groups are translucent glass. Dialogs blur the app behind them
  where the phone allows it. On Android 11 and older, the bars use a solid dark fill instead of blur.
- Compact inbox rows (no card per message) and solid accent buttons (no gradients).
- **Settings › Accent colour**: Blue (default), Teal, Green, Orange, Pink or Purple.
- **Settings › Font**: Inter (default), Manrope, Plus Jakarta Sans, or your phone's own font. The
  picker previews each one. The bundled fonts are under the SIL Open Font License; the licence texts
  are in Settings › Font licences and `app/src/main/assets/licenses/`.

### Bill reminders
- BetterSMS reads bills from SMS sent by banks, card issuers, lenders, insurers, utilities and mobile
  operators. It covers **credit card statements**, **loan / EMI dues**, **electricity, gas, water,
  broadband and DTH bills**, **mobile postpaid bills and plan expiry**, and **insurance premiums**.
  For each bill it picks out the total due, the minimum due, the due date and the card or account's
  last 4 digits. It understands date formats like `05-JAN-27`, `05/01/2027`, `5th Jan`,
  `Jan 5, 2027`, "due tomorrow" and "in 3 days".
- When a **credit card statement is generated**, you get a high-priority notification right away
  ("Credit card statement generated · HDFC Bank ••4521 · Total ₹12,345.67 · Min ₹620 · Due 5 Jan").
- Reminders arrive **7, 3 and 1 days before the due date and on the due day**, then 1 and 3 days
  after it if the bill is still unpaid. They go out at 9 AM (you can change the time in Settings),
  never after 10 PM, and each one fires only once.
- The **first time you open the app each day**, a pop-up lists unpaid bills that are due within a
  week or overdue, with a one-tap **Paid** button.
- Bills are **marked paid automatically** when a "payment received" or "EMI debited" SMS for the
  same card or account arrives. Refunds don't count as payments. You can also tap **Mark paid** on
  the notification, the pop-up or the Bills screen, and undo it with **Not paid**.
- When next month's statement arrives, the previous one is closed automatically.
- The **Bills screen** (receipt icon on Home) has three sections: *Needs attention*, *Coming up* and
  *Paid & closed*. A card on Home shows how many bills are due and the total.
- Only registered company senders count. Messages from phone numbers, promotional (`-P`) senders,
  offers and anything flagged as a scam are never treated as bills.
- The daily check is set up again after a reboot or a clock change. It also runs whenever an SMS
  arrives, so a reminder skipped by an aggressive battery saver still shows up. The Bills screen
  offers to exempt BetterSMS from battery optimisation (useful on vivo, Oppo and Xiaomi).

### Scam & phishing shield
- Flags fake KYC/PAN/Aadhaar updates, "account will be blocked" threats, lottery/KBC, job and
  easy-money scams, electricity disconnection, parcel/customs, remote-access app requests, `.apk` links,
  and anyone asking you to share an OTP, PIN or CVV.
- Checks every link for URL shorteners, raw IPs, punycode look-alikes, risky domain endings and brand
  impersonation (e.g. `sbi-kyc-verify.xyz` is not SBI). `.gov.in` and `.bank.in` domains are trusted.
- Links never open on a single tap: a dialog shows the real domain first and warns loudly if it looks
  dangerous.
- Dangerous messages go to Spam, show red warnings with reasons, and are never auto-copied.

### Security & privacy
| Protection | How |
|---|---|
| Fingerprint login | `BiometricPrompt` with your fingerprint, or your phone PIN as a fallback. On Android 11+ each unlock is bound to a Keystore key, and you're warned if fingerprints on the phone change. |
| Auto-lock | Locks right away or after 30 s, 1 min or 5 min in the background. The content is hidden from screen readers while locked. |
| Screenshot blocking | `FLAG_SECURE` blocks screenshots and screen recording and blanks the Recents preview. |
| Tapjacking defence | Touches are filtered while another app draws on top, and other apps' overlays are hidden on Android 12+. |
| Encrypted app data | Settings, block list and categories are stored with AES-256-GCM. The key is in the Android Keystore (hardware-backed on most phones) and the file is in no-backup storage. |
| No network | The `INTERNET` permission is removed in the manifest. Nothing is uploaded, and there is no analytics. |
| No backups | `allowBackup=false` plus data-extraction rules that exclude everything from cloud backup and device transfer. |
| Private notifications | The lock screen always shows a redacted version. Optionally hide sender and text everywhere. |
| Sender blocking | Messages from blocked senders are silent, marked read and kept out of the inbox. |
| Security Center | Shows a protection score covering app lock, screen lock, fingerprint, root, USB debugging, debugger, backups, encryption and network. |
| Erase data | Wipes BetterSMS data and destroys its encryption key after you confirm with your fingerprint. Your SMS are not touched. |

## Build

```bash
./gradlew testDebugUnitTest   # classifier tests + Robolectric screen tests (writes app/build/screenshots)
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

Requires JDK 17+ and the Android SDK (platform 35).

**Signing.** Release APKs in `dist/` from v1.2.0 on are signed with a permanent BetterSMS release key
(certificate SHA-256 `47:BA:37:75:F5:69:82:6A:0E:59:8B:D9:07:45:F6:FF:83:ED:D7:BA:5B:B5:CA:36:A7:7A:1A:F0:42:E8:8F:DA`),
so each new version installs over the previous one. The key is kept privately by the owner, never in
this repo. To sign, set `BETTERSMS_KEYSTORE`, `BETTERSMS_KEYSTORE_PASSWORD`, `BETTERSMS_KEY_ALIAS` and
`BETTERSMS_KEY_PASSWORD`. Without them the APK is signed with the build machine's debug key, which won't
install over a release build. Versions before 1.2.0 used a debug key: uninstall them once before
installing 1.2.0.

## Permissions

| Permission | Why |
|---|---|
| `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | Read, sort, receive and send messages (the last two are required for the default-SMS-app role) |
| `READ_CONTACTS` | Show contact names instead of numbers |
| `READ_PHONE_STATE` | List your SIM cards so you can choose which one sends |
| `RECEIVE_BOOT_COMPLETED` | Re-arm the daily bill reminder after the phone restarts |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Let you exempt BetterSMS from battery saver so reminders arrive on time |
| `POST_NOTIFICATIONS` | New-message and OTP alerts |
| `USE_BIOMETRIC` | Fingerprint lock |
| `HIDE_OVERLAY_WINDOWS` | Hide other apps' overlays while BetterSMS is open |

## Limitations

- **MMS (picture or group messages) are not downloaded yet.** If BetterSMS is your default SMS app,
  incoming MMS won't be shown. Keep another app as default if you rely on MMS.
- Blocking, deleting and OTP auto-delete need BetterSMS to be the default SMS app (an Android rule).
  Without that, sorting, OTP help, scam warnings and notifications still work.
- Categorisation and scam detection use on-device rules tuned for Indian and English-language SMS.
  They are not a guarantee, so stay careful with any message asking for money or codes.

## Project layout

```
app/src/main/java/com/bettersms/app/
  classify/   OtpExtractor, ThreatDetector, MessageClassifier, SenderAnalyzer (pure Kotlin, unit-tested)
  data/       SmsRepository (provider → classified inbox), SecureStore (encrypted settings), SmsProvider
  sms/        Receivers (SMS_DELIVER / SMS_RECEIVED / WAP_PUSH), SmsSender, HeadlessSmsSendService
  notify/     Notifier (channels, OTP Copy action, direct reply), NotificationActionReceiver
  security/   AppLockManager, BiometricAuth, ClipboardGuard, DeviceIntegrity
  ui/         Frosted theme, fonts + components, Home, Conversation, New message, Lock, Onboarding, Settings, Security Center
```
