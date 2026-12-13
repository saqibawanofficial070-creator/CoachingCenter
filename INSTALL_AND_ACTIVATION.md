# Build, install and activate

## 1. Build (you, the seller)
1. Install Android Studio (Ladybug or newer). Open the `CoachingCenter` folder. Wait for Gradle sync.
2. Copy `local.properties.example` to `local.properties`. Set `master.password` (YOUR secret admin password) and a random `master.salt`.
   The password is stored only as a salted PBKDF2 hash inside the APK. Do not share it with customers.
3. Debug APK:   Build > Build Bundle(s) / APK(s) > Build APK(s)  ->  app/build/outputs/apk/debug/app-debug.apk
4. Release APK: create a keystore (Build > Generate Signed Bundle / APK > APK > Create new), put its path/passwords in `local.properties`
   (see example file), then run `./gradlew assembleRelease` -> app/build/outputs/apk/release/app-release.apk
   KEEP YOUR KEYSTORE SAFE. Updates must be signed with the same key.
5. Optional: run `./gradlew test` (license logic tests).

## 2. Install on the customer's phone
- Copy the APK to the phone, open it, allow "Install unknown apps" when asked.
- This app sends SMS automatically, which Google Play does not allow, so it is distributed as an APK only.
- If an older test build is installed, uninstall it first (database format changed).

## 3. Activate (customer sees the Activation screen)
1. Enter YOUR master password, choose the period, tap Activate.
2. The customer creates their own app password (opens the app daily). Forgot it? Use "Forgot password?" with your master password.
3. First use: open Settings, enter coaching center name/contact, choose SIM, allow SMS + phone + notification permissions,
   choose the backup location, and set the battery usage of the app to Unrestricted.

## 4. Renew
When the license expires the app locks and shows "License expired - data is safe". Enter your master password and pick a new period.
Renewing while still active adds the time after the current expiry. Data is untouched.

## 5. Move to another phone
1. Old phone: Settings > Backup now. Copy the whole CoachingCenter folder to the new phone (cable, cloud, memory card).
2. New phone: install APK, activate with master password, create app password.
3. Settings > Restore from CoachingCenter folder. The app restarts with all data. The license on the new phone is whatever you activated; a backup can never extend it.

## 6. Android limitations to know
- Android asks "Allow this app to send many SMS?" after about 30 messages in a short time. Tap Allow (or "Always allow"); otherwise the messages show Failed - press Retry.
- Some brands (Xiaomi, Oppo, Vivo, Realme, Huawei, Samsung) kill background apps. Set battery to Unrestricted and lock the app in recent apps.
- A phone must have a SIM with an SMS package and signal. Failed reasons are shown per message.
- After a phone restart, the queue continues automatically if the OS allows it; otherwise as soon as the app is opened.
- Excel files are for reports and sharing. Full restore uses CompleteBackup.db.
