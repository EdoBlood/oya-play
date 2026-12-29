# OYA PLAY — Desktop Admin Web Console

This folder is **completely separate from the Android app** and is **not** included in the mobile APK/AAB build (Gradle only packages `app/`).

## Setup

1. In Firebase Console for project `gen-lang-client-0396670124`:
   - Open **Project Settings → General → Your apps**, add a **Web app** (or copy your existing Web app config).
   - *(Optional)* Under **Authentication → Sign-in method**, enable **Email/Password** if you want to use email/password login in addition to Google Sign-In.
2. Copy `config.example.js` to `config.js`:
   ```bash
   cp config.example.js config.js
   ```
   Paste your Web app `apiKey` and `appId` into `config.js`. Never commit service account keys or private server secrets here.
3. Open via any local static server (for example `python3 -m http.server 8080` inside `admin-web/`) or deploy to **Firebase Hosting** (`firebase deploy --only hosting`).

## Security & Server Checks

- Every Firestore read and write in this panel is checked server-side by `firestore.rules` (`isAdmin()` requires either the verified owner email or an entry in `/admins/{uid}`).
- Non-admin accounts see an **Access Denied** page and cannot read player lists or mutate tournaments/config even if they bypass the UI.
- All dynamic values are rendered using safe DOM text APIs (`createElement` / `textContent`), banner image URLs are restricted to `http://` / `https://`, and a strict Content Security Policy is declared in `index.html`.
- Every admin action writes an immutable record to `adminLogs`.
