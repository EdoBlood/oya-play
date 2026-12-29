// Copy this file to config.js and fill in your Firebase Web App credentials
// from Firebase Console -> Project Settings -> General -> Your apps (Web app).
// Do NOT commit real secrets or service account keys here.
export const OYA_ADMIN_CONFIG = {
  firebase: {
    apiKey: "YOUR_FIREBASE_WEB_API_KEY",
    authDomain: "gen-lang-client-0396670124.firebaseapp.com",
    projectId: "gen-lang-client-0396670124",
    storageBucket: "gen-lang-client-0396670124.firebasestorage.app",
    messagingSenderId: "511615098090",
    appId: "YOUR_FIREBASE_WEB_APP_ID"
  },
  // Named Firestore database shared with the Android app
  databaseId: "ai-studio-android-oyaplay-2b6eadb2-7578-4f15-afa8-139827287853",
  // Bootstrapped owner email (also enforced server-side in firestore.rules)
  bootstrappedAdminEmail: "davidmoses2510@gmail.com"
};
