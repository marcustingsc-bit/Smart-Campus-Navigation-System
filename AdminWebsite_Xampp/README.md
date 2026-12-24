# Admin website

The web console is separate from the Android app. It uses HTML, CSS and JavaScript, with a PHP endpoint for announcement notifications. XAMPP is an option for local testing; no XAMPP installation or database export is included.

## Local test setup

1. Put **only this folder's website contents** in a dedicated directory such as `C:\xampp\htdocs\smartcampus-admin`. Do not serve the repository root.
2. Copy [firebase-config.example.js](firebase-config.example.js) to `firebase-config.js` alongside `app.js`. Replace the example values with the Firebase Web settings of a separate test project. The latter file stays local.
3. Set up Firebase Authentication and Cloud Firestore using test accounts. A trusted owner must create an `admins/{uid}` document whose `role` field is `admin` for an authorised account. Configure and test Firestore access rules independently. The interface check is not a substitute for those rules. Deployed rules are not included.
4. Start Apache and browse to `http://localhost/smartcampus-admin/`. The browser needs connectivity to load the Firebase SDK imports. Use fictitious profiles and location records only.

## Optional resources

- The [original map assets](assets/campus-maps/README.md) are not distributed. Bundled map imports need approved local images. The admin console uses sample BLE addresses, consistent with the Android app.
- The [announcement endpoint](api/push-announcement.php) uses PHP, cURL and OpenSSL. It is not required to inspect the source. To set it up locally, replace `PROJECT_ID` in the **local serving copy only**. In the standard layout it looks for `C:\xampp\scns-private\firebase-service-account.json`, outside the web root and outside version control. Do not put this key in the repository or browser code.
- The [optional Cloud Function](../Optional-Cloud-Functions/README.md) provides an alternative notification path. Do not activate both senders for the same announcements.
