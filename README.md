<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Netlane icon"/>

# Netlane

**A different DNS server for each app on your Android phone. No root.**

</div>

Pick one DNS server for the whole phone, and a different one for any app: a family filter for a kids' game, AdGuard for one app, your normal network DNS for the rest.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Home">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Apps">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Servers">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="Log">
</p>

## What it does

- **A server per app**, plus a default for everything else
- **Encrypted DNS**: DNS over HTTPS and DNS over TLS
- **Built-in servers**: Cloudflare, Quad9, AdGuard, Google, Control D and CleanBrowsing, or add your own
- **Auto-start** (experimental): on only while the apps you chose are open
- **Log**: which app looked up what, kept on your phone for 24 hours
- **Backup server**, for when yours stops answering
- **Parent lock** with a PIN
- **Updates itself** from GitHub, after you tap Update
- **18 languages**

## Install

Download the APK from [Releases](https://github.com/madkongo/netlane/releases/latest). Needs Android 11 or later.

Every release is signed with the same key. To check a download, run `apksigner verify --print-certs` on it; the SHA-256 should be:

```
533364ef001f6af510cbbf413cfd6eda3c38f0dbc8829ee7add0e6648b2bcff9
```

## Good to know

- Netlane uses Android's VPN feature on the phone itself, and only DNS lookups go through it. Android allows one VPN app at a time, so it can't run together with another VPN.
- Some browsers have their own secure DNS, which skips Netlane until you turn it off in the browser's settings.
- Android Auto over Wi-Fi doesn't connect while a VPN is on, so Netlane leaves Android Auto out.

## Privacy

No accounts, ads or analytics, and we run no servers. Lookups go only to the DNS servers you choose. The one other thing Netlane contacts is GitHub, about once a day, to look for a new version; you can switch that off. [Privacy policy](docs/privacy-policy.md)

## Build

Needs JDK 17 and the Android SDK.

```
./gradlew :core:test :app:assembleGithubRelease
```

There are two variants: `github` updates itself, `fdroid` has no updater.

Without the signing key the release APK comes out unsigned, which is expected.

## Support

Netlane is free. If it's useful to you, you can leave a tip on [Ko-fi](https://ko-fi.com/madkongo), [PayPal](https://paypal.me/MadKongo) or [Buy Me a Coffee](https://buymeacoffee.com/madkongo).

Found a problem? Turn on **Settings › Debug log**, repeat the problem and share the log. [Open an issue](https://github.com/madkongo/netlane/issues) or write to supportbabapps@gmail.com.

## Licence

[GPL-3.0](LICENSE). Netlane is written with the help of AI coding tools and tested on real phones.
