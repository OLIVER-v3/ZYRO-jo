# ZYRO VPN

Android Xray client: VLESS, VMess, Trojan, Shadowsocks (TCP, WS, gRPC, HTTPUpgrade, XHTTP; TLS, Reality).
Khmer and English. Requires Android 7.0+.

## Sharing
`zyro://` links and QR codes. A locked link imports as a profile that cannot be viewed, edited or shared.
Set the repository secret `ZYRO_LOCK_KEY` to use your own lock key, and keep it the same between builds.
The lock stops normal users; someone who reverse engineers the APK can still recover the key.

## Build on GitHub
1. Create a repository.
2. Upload either all these files, or only `ZYRO-VPN.zip`.
3. If you uploaded only the ZIP, create `.github/workflows/build.yml` with the provided content.
4. Open **Actions → Build APK**, wait for the green check, then download **ZYRO-VPN-apk**.

The APK is debug-signed with a key that changes on every build, so uninstall the old version before installing a new one.

Xray core comes from 2dust/AndroidLibXrayLite (see its license before you distribute the app).
