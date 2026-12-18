# Making a release of Daily Life

This is for Sayed. You do the key part once, then each new version is one command.

## Why there is a "key"
Android only lets an app update itself if the new version is signed with the same key as the old one. The key is a file ending `.jks` (a "keystore") plus its passwords. Without it, friends and family would have to delete the app and lose their data to update it.

## 1. Make the key (once)
You need Java installed. In a terminal, in a safe folder that is not the app's folder:

    keytool -genkeypair -v -keystore release.jks -alias dailylife -keyalg RSA -keysize 2048 -validity 10000

It asks for a password (the "store password"), some details about you, and possibly a key password. Android keystores made this way use one password for both, so the key password is the same as the store password. Write it down.

## 2. Keep it safe, forever
- Make at least two copies of `release.jks` (for example a password manager and an encrypted USB stick), and keep the passwords with them.
- **If you lose the file or the passwords, you can never update the app for the people who have it.** There is no way to recover them.
- Never put the file or the passwords into the app's code or share them. The app's settings already ignore `*.jks` files.

## 3. Give the key to GitHub (once)
GitHub needs four "secrets". On the repository page go to Settings, then Secrets and variables, then Actions, then New repository secret. Add these four:

| Name | What to put |
|---|---|
| `KEYSTORE_B64` | The key file turned into text. Run `base64 -w0 release.jks` (on a Mac: `base64 -i release.jks`) and paste the output. |
| `KEYSTORE_PASSWORD` | The store password. |
| `KEY_ALIAS` | `dailylife` |
| `KEY_PASSWORD` | The same password again (the key password equals the store password). |

## 4. Publish a version
Change `versionName` and raise `versionCode` by one in `app/build.gradle.kts` first, and commit. Then:

    git tag v0.1.0
    git push origin v0.1.0

Use the version number you want after the `v`. GitHub then builds the app, signs it, and adds `daily-life-0.1.0.apk` to the Releases page. It takes a few minutes. You can watch it on the repository's Actions tab.

## 5. How friends and family install it
1. Open the repository's Releases page on the phone and download the `.apk` file, or send them the link.
2. Tap the downloaded file. Android will ask to allow installing from this source (the browser or files app). Allow it for this install.
3. Tap Install, then Open.
4. To update, install the newer `.apk` the same way. Their data stays, because it is signed with your key.

The first time, Android may say the app is not from the Play Store. That is expected for an app shared directly.

## Trying a release build on your own computer
Without the key, `./gradlew :app:assembleRelease` makes an unsigned APK that a phone will not install. It is only useful to check the build works.
