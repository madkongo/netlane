<div align="center">

<img src="docs/images/banner.png" width="100%" alt="Netlane: every app gets its own DNS">

[![Download the APK](https://img.shields.io/badge/Download-APK-E8573F?style=for-the-badge&logo=android&logoColor=white&labelColor=22252E)](https://github.com/madkongo/netlane/releases/latest)
[![Telegram group](https://img.shields.io/badge/Telegram-group-2AABEE?style=for-the-badge&logo=telegram&logoColor=white&labelColor=22252E)](https://t.me/+5SfVVLHAC6g0MTY0)
[![Android 11 or later](https://img.shields.io/badge/Android-11%2B-F6DC9C?style=for-the-badge&labelColor=22252E)](#install)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-F6DC9C?style=for-the-badge&labelColor=22252E)](LICENSE)

**Pick a different DNS server for each app on your Android phone.**

Free and open source. No root, no ads, no account.

</div>

A DNS server tells your apps where to find each site. Some also block ads, malware or adult sites. Android lets you pick one for the whole phone. Netlane lets you pick one **for each app**.

<div align="center">

<img src="docs/images/lanes.png" width="100%" alt="The browser uses AdGuard, which blocks ads. A kids' game uses Cloudflare Family, which blocks adult sites. Other apps use your default server.">

</div>

## What you can do with it

- 🧒 **Protect the kids' apps.** Put a family filter on their game or browser. Your own apps don't change.
- 🚫 **Cut the ads in one app.** Give it a server that filters ads.
- 🔧 **Fix an app that filtering breaks.** Put it back on your normal DNS and keep the filter for the rest.
- 🔎 **See what your apps look up.** The log shows each app and the sites it asked for.

<div align="center">

<img src="docs/images/screen-1.png" width="160" alt="Home: the on/off button, the default server and the apps with their own server">
<img src="docs/images/screen-2.png" width="160" alt="Apps: every app on the phone and the server it uses">
<img src="docs/images/screen-3.png" width="160" alt="Servers: the built-in DNS servers, each with a Test button">
<img src="docs/images/screen-4.png" width="160" alt="Log: which app looked up which site, and which server answered">

</div>

## Features

- 🛣️ **A server for each app**, and a default for the rest
- 📶 **A different default** on Wi-Fi and on mobile data
- 🌐 **Built-in servers:** Cloudflare, Quad9, AdGuard, Google, Control D and CleanBrowsing
- ➕ **Your own servers**, or your NextDNS ID
- 🔐 **Encrypted DNS:** DNS over HTTPS and DNS over TLS
- ⚡ **Speed test** to find the fastest server for you
- 🛟 **Backup server** for when yours stops answering
- ✋ **Block an app's lookups**, or leave the app out of Netlane
- 📜 **Log** kept on your phone for up to 24 hours
- ⏸️ **Pause** for 15 minutes or an hour, and a quick settings tile
- 👪 **Parent lock** with a PIN
- 🤖 **Auto-start** (experimental): on only while the apps you chose are open
- 🔄 **Updates in the app:** it tells you, and installs after you tap Update
- 💾 **Save your settings** to a file and load them on another phone
- 🎨 **Colours** that show what each server does
- 🌍 **Light and dark**, in English and 18 translations

## Install

You need Android 11 or later.

1. On your phone, download the APK from [**Releases**](https://github.com/madkongo/netlane/releases/latest).
2. Open it. If Android asks, allow your browser to install apps.
3. Open Netlane, pick a server, and allow the VPN when Android asks.

<details>
<summary><b>Check the download</b> (optional)</summary>

<br>

Every release is signed with the same key. On a computer with the Android SDK build tools, run this with the name of your file:

```
apksigner verify --print-certs netlane.apk
```

The certificate SHA-256 should be:

```
533364ef001f6af510cbbf413cfd6eda3c38f0dbc8829ee7add0e6648b2bcff9
```

</details>

## How it works

Netlane uses Android's VPN feature, but the VPN runs only on your phone. DNS lookups go through it, and Netlane sends each one to the server you picked for that app. Everything else goes straight to the internet, as before.

## Privacy

| | Who sees it? |
|---|---|
| **DNS lookups** | Only the DNS servers you choose |
| **The log** | Only you. It stays on your phone, and you can turn it off |
| **Update check** | GitHub sees your IP address, about once a day and when you open the app. You can switch it off |
| **Accounts, ads, analytics** | None. We run no servers |

Each DNS server has its own privacy policy. Ours is [here](docs/privacy-policy.md).

## Good to know

- **One VPN at a time.** That is Android's rule, so Netlane can't run next to another VPN app. **Settings › Use with another VPN** helps you set one server for the whole phone instead.
- **Some apps can skip Netlane.** Browsers can have their own secure DNS; turn it off in the browser's settings. Apps with a DNS server built in skip it too.
- **Private DNS** in Android's settings must be Off or Automatic.
- **Android Auto** over Wi-Fi may not connect while a VPN is on. Netlane leaves Android Auto out, but we haven't tested it over Wi-Fi in a car.
- **Not every server is encrypted.** Your network's own DNS usually isn't, and neither is a server you add by IP address.
- **The parent lock guards Netlane, not the phone.** Someone who can uninstall apps can still remove it.

## FAQ

<details>
<summary><b>Does Netlane hide my IP address?</b></summary>

<br>

No. It only changes who answers your DNS lookups.

</details>

<details>
<summary><b>Does it block ads?</b></summary>

<br>

Netlane has no block lists of its own. A server that filters ads can block many of them, but not all.

</details>

<details>
<summary><b>I picked a server, but the app doesn't use it.</b></summary>

<br>

Close the app and open it again. If it's a browser, turn off its own secure DNS.

</details>

<details>
<summary><b>Some sites don't open.</b></summary>

<br>

The server may be blocking them, or not answering. Try another one, or set a backup server in Settings.

</details>

<details>
<summary><b>Netlane turns off by itself.</b></summary>

<br>

Your phone may be stopping it to save battery. Turn on **Auto-restart** in Settings, and let Netlane run in the background in Android's settings.

</details>

## Help and contact

- **Questions, ideas and news:** [Telegram group](https://t.me/+5SfVVLHAC6g0MTY0)
- **Found a problem?** Turn on **Settings › Debug log**, repeat the problem, then [open an issue](https://github.com/madkongo/netlane/issues) with the log. It includes app names, but never the sites they look up.
- **Email:** supportbabapps@gmail.com

## Support Netlane

I make Netlane in my free time. If it's useful to you, you can leave a tip on [Ko-fi](https://ko-fi.com/madkongo), [PayPal](https://paypal.me/MadKongo) or [Buy Me a Coffee](https://buymeacoffee.com/madkongo). Thank you!

## Build it yourself

You need JDK 17 and the Android SDK.

```
./gradlew :core:test :app:assembleGithubRelease
```

There are two variants: `github` updates itself, `fdroid` has no updater. Without our signing key the release APK comes out unsigned, which is expected.

Netlane is written with the help of AI coding tools and tested on real phones.

## Licence

[GPL-3.0](LICENSE)
