# Privacy

In short: TrueGames has no account, no analytics, no crash SDK and no ads. Your library stays on your device.

## What stays on your device
- The app stores your library, play times and game achievements locally only.
- The list of apps you add never leaves your device and is excluded from Android backup.
- Games save their own progress. TrueGames only reads the optional progress file of a curated game (key `truegames.progress`) to show achievements.
- **Parental mode (GitHub version only):** the app stores the age level, your choice of games and check values of the parents’ PIN and the recovery code, not the PIN itself. This data never leaves your device and is excluded from Android backup.
- **Diagnostic mode:** Only when you turn it on, the app writes a technical log (error messages, addresses of loaded pages without parameters, device and WebView version) to your device. It turns itself off after 24 hours. During that time games can add their own technical entries. The log leaves the device only if you save, share or send it yourself.

## Connections the app makes
- **Catalog:** the app loads the signed catalog and its images from {{CATALOG_HOST}}. The host sees your IP address, as with any web request.
- **Playing:** starting a game connects to that game's server.
- **Adding a link:** checking a link fetches the page directly from your device to read its name and image.
- **Update check (GitHub version only):** At start, at most every 15 minutes, the app asks api.github.com whether a new version exists. If you tap “Download”, the app loads the new version from GitHub and keeps it in its cache until it is installed. GitHub sees your IP address each time. The Play Store version does not do this.
- **Files in games:** When a game wants to save or load a backup, the app opens the Android file dialog. The game only gets the file you pick there and only saves where you choose. The app itself keeps no copy.
- **Sign-in in games:** TrueGames itself has no account. When a game starts sign-in with the truegames-id service, the app opens it in a browser tab, preferably in Chrome (for passkeys), otherwise in the default browser. Afterwards the app passes a one-time code to that game only and does not store it. On installation, Android checks via truegames-id.byoernn.workers.dev that this return link belongs to the app.
- **Sending diagnostics (only on request):** When you tap “Send to diagnostics”, the app transfers the log to the TrueGames diagnostics service at Cloudflare (truegames-diag.byoernn.workers.dev). It sends a random run ID, app, Android and WebView version, device model, language and the technical entries. No IP address, no names, no text samples of game pages, no parameters in addresses. Cloudflare deletes the entries after at most 7 days.
- **Safe Browsing:** the game player uses Google Safe Browsing to detect dangerous pages; Android sends shortened hashes of addresses to Google.
- **Google Play Games (if enabled):** unlocked TrueGames achievements are sent to Google Play Games when you are signed in there.

## Reports by email
Reporting a game opens your email app. We see your address and your text and delete reports after 6 months.

## Backup and export
Android may include the library (without the app list) in your device backup. You save the export under Settings → Data yourself; it contains no saved games and apps only if you choose so.

## Your rights
You can delete all data by clearing the app data in Android settings or uninstalling the app. Questions: {{CONTACT}}
