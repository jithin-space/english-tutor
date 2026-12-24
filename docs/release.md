# Releasing the Android app

Android installs an update only if it is signed with **the same key** as the
installed app. So every release is signed with one permanent key that only
Jithin holds. CI uses it through four repository secrets, and the release
workflow fails if any of them is missing.

## One-time setup (Jithin, on your own computer)

Do this on your laptop, not on the server, and never paste the keystore,
its base64 or its password into a chat, an issue or a commit.

### 1. Create the keystore

```sh
keytool -genkeypair -v \
  -keystore english-tutor-release.jks -storetype PKCS12 \
  -alias english-tutor -keyalg RSA -keysize 4096 -validity 10000
```

`keytool` comes with any JDK (`sudo apt install openjdk-17-jdk-headless` on
Debian). It asks for a password and for your name and organisation (these
end up in the certificate; any values are fine). With PKCS12 the key uses the
same password as the keystore, so there is only one password.

### 2. Back it up

Store `english-tutor-release.jks` and its password in your password manager
(for example KeePassXC) **and** on an offline copy, such as a USB stick
kept at home. If the key is lost, no later version can be installed over the
app: everyone has to uninstall it (losing its settings) and install again.

### 3. Create the "release" environment and add the four secrets

The secrets go into a GitHub **environment**, not into plain repository
secrets. Only the release workflow on a `v*` tag can read an environment's
secrets; a workflow running on any other branch cannot.

1. In the repository: **Settings → Environments → New environment**, name it
   `release`.
2. Under **Deployment branches and tags**, choose **Selected branches and
   tags**, then **Add deployment branch or tag rule** → type **Tag** →
   pattern `v*`.
3. Still on that environment page, under **Environment secrets**, add:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | the output of `base64 -w0 english-tutor-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | the password from step 1 |
| `ANDROID_KEY_ALIAS` | `english-tutor` |
| `ANDROID_KEY_PASSWORD` | the same password again (PKCS12 uses one password) |

Or add the secrets with the GitHub CLI once the environment exists, from the
folder with the keystore (the password commands prompt, so it stays out of
your shell history):

```sh
base64 -w0 english-tutor-release.jks | gh secret set ANDROID_KEYSTORE_BASE64 --env release -R jithin-space/english-tutor
gh secret set ANDROID_KEYSTORE_PASSWORD --env release -R jithin-space/english-tutor
gh secret set ANDROID_KEY_ALIAS --env release -R jithin-space/english-tutor --body english-tutor
gh secret set ANDROID_KEY_PASSWORD --env release -R jithin-space/english-tutor
```

Don't add them as repository secrets as well.

### 4. Note the fingerprint

```sh
keytool -list -v -keystore english-tutor-release.jks -alias english-tutor | grep SHA256
```

It asks for the keystore password first.

Every release log prints the same SHA-256 fingerprint under "Verify the
signature". If it ever differs, stop and check the secrets.

## Each release

1. Make sure CI is green on `main`.
2. Tag and push from `main` (the workflow refuses a tag on any other commit).
   Tags must look like `vMAJOR.MINOR.PATCH`:

   ```sh
   git checkout main && git pull
   git tag v0.1.0 && git push origin v0.1.0
   ```

   **From the phone, without a computer:** open
   `https://github.com/jithin-space/english-tutor/releases/new`, type the new
   tag (for example `v0.1.0`) in "Choose a tag" and pick "Create new tag on
   publish", set the target to `main`, write the notes, and press **Publish
   release**. Publishing creates the tag, which starts the workflow below. The
   workflow then adds the signed APK to that release and keeps your notes. (The
   release shows no APK for a few minutes while it builds.)

3. The **Android release** workflow builds the APK, checks its signature,
   prints the fingerprint and attaches the APK to the GitHub Release (it creates the release if you did not).
4. On the phone, install the new APK over the old one. Settings are kept.

`versionName` is the tag without the `v` (`0.1.0`). `versionCode` is
`major × 1,000,000 + minor × 1,000 + patch`, so a later tag always has a
higher code (`scripts/version-from-tag.sh`).

## The first signed release

Builds before the permanent key were signed with throwaway debug keys. Uninstall
that app once before installing the first signed release, then enter the
server URL and token again. From then on, updates install over each other.

## Test builds next to the signed app

The debug build (the `lilibo-debug-apk` artifact of the Android workflow) has its own package name,
`io.github.jithinspace.lilibo.debug`, and is called "Lilibo test". It installs next to the signed
app and does not replace it. It keeps its own sign-in, so it needs its own invite code once.
