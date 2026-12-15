# Nexora Mobile (iOS & Android)

Capacitor mobile wrapper around Nexora's `web/` frontend, connecting to your hosted Railway Java backend over HTTPS.

## 1. Deploy the backend update to Railway

`src/web/Main.java` includes CORS preflight (`OPTIONS`) handling, Capacitor WebView origin support (`https://localhost`, `capacitor://localhost`), and an `X-Session-Id` session header fallback for cross-origin mobile WebViews (while keeping normal browser cookies unchanged).

Push the branch / merge into `main` so Railway rebuilds and deploys the updated Java backend.

## 2. Configure your Railway URL (optional before build)

You can either:

- **Bake it into the mobile build:** copy `mobile.config.example.json` to `mobile.config.json` and put your Railway URL:
  ```json
  {
    "apiOrigin": "https://your-nexora-app.up.railway.app"
  }
  ```
  (Or set the `NEXORA_API_URL` environment variable / GitHub Repository Variable.)
- **Or enter it inside the app:** if `apiOrigin` is left empty, the login screen in the mobile app lets you paste your Railway URL on first launch (or switch to Demo Mode).

## 3. Sync & build locally

From `mobile/`:

```bash
npm install
npm run sync:android   # Windows / Android
npm run android        # Opens Android Studio to run or build APK/AAB
```

On macOS with Xcode installed:

```bash
npm run sync:ios
npm run ios            # Opens Xcode to run on iOS Simulator / device or archive for App Store
```

## 4. Cloud builds via GitHub Actions (no local Android Studio or Mac required)

`.github/workflows/mobile-build.yml` builds:
- `nexora-android-debug` (`app-debug.apk`) on `ubuntu-latest`
- `nexora-ios-simulator` (`App.app`) on `macos-latest`

Run it manually from **GitHub -> Actions -> Build Mobile Apps -> Run workflow** (you can pass your Railway URL in the `api_url` input, or save it once as a GitHub Actions Variable named `NEXORA_API_URL`).
