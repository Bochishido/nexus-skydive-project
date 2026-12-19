# Alpha.13 APK artifact inspection — 2026-12-16

**Disposition:** Downloaded artifact and binary checksums verified. No emulator or physical handset installation is claimed.

## GitHub Actions source

- Workflow run: https://github.com/Bochishido/nexus-skydive-project/actions/runs/49740454355
- Branch: `android/android-only-free-first`
- Workflow run head SHA: `42db0fe32a1062d8d82453ab8c3faca6e9459e8c`
- Artifact ID: `16972381400`
- Artifact name: `nexus-skydive-android-alpha-13-debug`
- Artifact ZIP size reported by GitHub: 10,269,195 bytes
- GitHub artifact digest: `sha256:ef2b34f632bb3435c0ac13cb3c121a1bfbb9701d19e9df203e65c78029727c5b`

The artifact was downloaded using the connected GitHub artifact download operation. The locally computed ZIP SHA-256 exactly matches the GitHub artifact digest:

```
ef2b34f632bb3435c0ac13cb3c121a1bfbb9701d19e9df203e65c78029727c5b  nexus-skydive-android-alpha13-debug.zip
```

## APK contents

The ZIP contained:
- `NEXUS_Skydive_Android_Alpha13_debug.apk`
- `BUILD_INFO.txt`
- `SHA256SUMS.txt`

Build information:
- Package: `com.bochishido.nexus.skydive`
- Version: `0.1.0-alpha.13` / versionCode 13
- Variant: debug
- Minimum SDK: 30
- Target SDK: 35
- Compile SDK: 36
- Android Gradle Plugin: 9.4.1
- Gradle: 9.6.0
- Signing: Gradle-generated debug certificate
- Build commit recorded by workflow: `ceb82dde2fc1c1500bed007041ea00e3e3bd7f23`

The artifact's embedded checksum file and the extracted APK were inspected locally. The APK is 29,297,357 bytes, and its computed SHA-256 matches the embedded `SHA256SUMS.txt`:

```
6d156981e06aa5d04ab1b7e585a8166b22c9d3231717473eefecb00c85375613  NEXUS_Skydive_Android_Alpha13_debug.apk
```

The successful Actions workflow records passing Gradle unit tests, lint, APK assembly, package identity, no-INTERNET-permission and signature checks. The exact artifact ZIP and APK checksums have now also been independently matched after download.

## Acceptance boundary

- Artifact retrieval: **verified**.
- Artifact ZIP checksum: **verified**.
- APK file extraction and binary SHA-256: **verified**.
- Build and signature checks: **verified by the successful Actions run**.
- Android emulator installation/launch: **not verified**. The ApkRunner local APK upload action returned an internal error; no emulator screenshot or Logcat is claimed.
- Physical HONOR ALI-AN00 / Android 15: **not tested**.
- Live camera/microphone, local model initialization, multimodal inference and phone-control workflows: **not implemented in alpha.13**.
- This is a debug artifact and is not Play Store production signing.

The alpha.13 artifact is a starter application, not a live multimodal release.
