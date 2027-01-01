# WearWise · 0.1.0 development milestone

Native Kotlin Android source. A standalone package; does not alter Rural Company or Wedding Gallery AI.

## What this milestone implements
- Private SQLite persistence for local profiles, garments, saved outfits, wear history and shopping searches.
- Separate local family wardrobes, editable profile/name/size/style/budget/colour/brand preferences.
- Gallery image selection or camera thumbnail capture; private JPEG copies; approximate colour estimation from central pixels; manual garment category/pattern and correction.
- Search/filter/edit/delete clothing; same-photo duplicate detection within each profile using the stored re-encoded image hash.
- Rule-based colour pairing and wardrobe-first matching; shopping links to retailer search results on Amazon India, Flipkart and Myntra; no fabricated prices, inventory, exact product links or affiliate tracking.
- Saved outfit descriptions and usage history; offline wardrobe access.

## Cloud metadata sync (configuration required)
Firebase Email/Password sign-in, verified-email private Firestore records and manual per-device sync are implemented in source. Configuration and rules deployment are required; see docs/firestore-setup.md. No cloud photo upload or restore.

## Not yet implemented
Production Firebase project and cloud deployment, automatic sync/restore, Google/mobile OTP authentication, secure parent-managed online accounts, deep product catalog APIs and live pricing/rating/size inventory, automated full clothing detection, multiple-garment detection, background removal, fabric AI or virtual try-on. These must not be advertised as working. The current matching logic is deterministic, not a trained AI model; visual colour detection may be wrong. The camera integration obtains a thumbnail, not full-resolution capture. Retailer search links open apps or browsers if compatible; Myntra slug resolution must be verified on real devices.

All records and images remain in app-private local storage. App uninstall removes them. Profiles separate local data in software, not separate authenticated security boundaries. No personal data is uploaded. Do not use this prototype as a production children's service without consent and security review.

## Build
Install Android Studio with Android SDK 35, JDK 17, Gradle 8.9. Open this folder, sync and build. Alternatively run `gradle :app:assembleDebug`. Package name `com.wearwise.app`; min Android API 30.
The included GitHub workflow builds a **debug preview**, not a production update. It does not publish a release or create signing keys. Configure permanent signing securely and test the APK on device before publishing.

## Regression checks
```
python3 tests/test_database.py
mkdir -p /tmp/wearwise-test
javac -d /tmp/wearwise-test app/src/main/java/com/wearwise/app/MatchEngine.java tests/MatchEngineTest.java
java -ea -cp /tmp/wearwise-test MatchEngineTest
```
These cover the real schema and pure match logic, not Android UI or APK compilation. Full Android SDK is required for build and emulator/device regression tests.

## Production path
Create separate private WearWise GitHub repository and Firebase project; configure auth and restricted per-user profile access; handle consent and deletion; use local SQLite as offline cache with explicit cloud sync. Use authorized affiliate/product feeds, retain retailer redirects, and verify terms for product images and prices. Add opt-in virtual try-on only after model license, compute and privacy assessment.

## 0.3 milestone
Preserves the previous SQLite schema through a non-destructive v1→v2 migration. Adds garment brand, size, season, occasion and manually entered fabric, extended optional profile preferences, season filters, outfit selection from owned items or shopping suggestions, and contextual ranking for season/occasion. Measurements, skin tone and climate preferences stay local. Retailer results remain search links, not live inventory or verified prices. AndroidX is enabled for Firebase dependencies.

## 0.4 milestone
Adds sequential review of up to 50 selected clothing photos, a local saved-shopping wishlist with validated HTTPS retailer links, user-entered price snapshots, budget totals, and manual purchase tracking. SQLite v2→v3 migration adds wishlist without deleting existing rows. Wishlist records are included in opt-in Firestore metadata synchronization. This is not a live product feed, automatic checkout, or proof of purchase.

## 0.5 milestone
Profile includes an App version and Check for updates entry. The permanent channel uses a separate application ID so existing debug previews are not overwritten. The CI workflow verifies the APK, tests the exact artifact, and publishes stable GitHub releases and Firestore version records only when the required private release credentials are configured and all tests pass. See docs/updates.md. No signing credentials, live Firebase deployment, or stable release has been configured yet.
