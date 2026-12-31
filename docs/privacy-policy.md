# Netlane privacy policy

Last updated: 31 December 2026

Netlane lets you choose which DNS server each app on your phone uses.

**What Netlane reads**
- The domain names that apps on your phone look up (for example "example.com"), and which app made each lookup. Netlane reads these through a VPN that runs only on your phone and carries only DNS lookups.
- The list of apps installed on your phone, so you can pick a server for each one.
- Only if you turn on Auto-start: which app is on your screen (Android's "Usage access"), so Netlane can turn on when a chosen app opens. This is checked while Auto-start is on, including in the background. It is not saved and never leaves your phone.

**Where it goes**
- Each lookup is sent to the DNS server you chose for that app (for example Cloudflare, Quad9 or a server you added). That server's own privacy policy then applies to the lookup.
- If "Check for updates" is on, the version from GitHub asks GitHub about once a day, and when you open Netlane, whether there is a newer version. GitHub sees your IP address, as with any visit to it; [its privacy statement](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement) applies. You can switch this off in Settings. A build without the updater (`fdroid` in the source code) doesn't do this.
- Nothing is sent to us. Netlane has no servers and no accounts, and it contains no analytics or advertising SDKs.

**What stays on your phone**
- Your settings, and the query log if it is switched on. The log goes back 24 hours, can be switched off in the app, and is removed when you uninstall Netlane.
- The debug log, only if you switch it on, and a record of the last crash. They include the names of apps, Netlane's settings and your phone's model, but never the sites that apps look up. They leave your phone only if you share them yourself, and you can delete them in the app.

**Children**: Netlane doesn't knowingly collect data from anyone, children included.

**Contact**: supportbabapps@gmail.com
