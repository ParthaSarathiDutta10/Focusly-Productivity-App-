# Local authentication

Focusly uses AndroidX Biometric 1.1.0 and the Android device screen lock. The app never receives or stores fingerprint templates, face data, device PINs, patterns, or passwords.

`SecurityController` keeps successful authentication grants in memory, independently for the whole app, Finance, Journal, Backup & Restore, and each private note (`note_<id>`). A process restart always removes these grants. DataStore contains only area preferences and the selected background timeout.

`SecurityGate` withholds its content until preferences have loaded and the selected area has been authenticated. A forced gate protects an individual private note even when broader module locks are disabled. Protected content has `FLAG_SECURE`, including while unlocked, to prevent screenshots and recent-app previews. Nested protected areas retain this flag until all protected surfaces close.

The timeout is measured from leaving the activity using elapsed realtime. Supported choices are immediate, 30 seconds, one minute, five minutes, and on close. Authentication itself may display an Android activity; a successful result establishes a fresh session. Protected settings can only be enabled when Android reports that authentication is configured.

On Android 11 and later, the prompt permits strong biometrics or the device credential. Android 10 uses the supported weak-biometric-or-device-credential combination. Android's prompt owns authentication and any enrollment/retry policies.

This is an application access lock. Room data is stored in Android's application sandbox and the device's normal storage protection; the app does not claim additional per-record AES encryption. Exported files are controlled by the user-selected destination and are not encrypted by the authentication gate. Biometric/keystore secrets, session grants, Android permission grants, and running service state are excluded from full backups.

Reference: [Android biometric authentication](https://developer.android.com/identity/sign-in/biometric-auth), [AndroidX PromptInfo authenticators](https://developer.android.com/reference/androidx/biometric/BiometricPrompt.PromptInfo.Builder).
