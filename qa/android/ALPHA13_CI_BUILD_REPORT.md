# NEXUS Skydive Android alpha.13 — CI build report

**Disposition:** Gradle build and static/packaging checks passed. Android runtime acceptance remains pending.

- Workflow: https://github.com/Bochishido/nexus-skydive-project/actions/runs/49733502357
- Source branch: \`android/android-only-free-first\`
- Source commit: \`a40778def7e707174a5473edfaed77901a7d7cfd\`
- Android package: \`com.bochishido.nexus.skydive\`
- Version: \`0.1.0-alpha.13\` (versionCode 13)
- Minimum SDK: 30
- Target SDK: 35
- Compile SDK: 36
- Android Gradle Plugin: 9.4.1
- Gradle: 9.6.0
- JDK: 17
- Gradle result: \`testDebugUnitTest\`, \`lintDebug\`, and \`assembleDebug\` completed; \`BUILD SUCCESSFUL in 2m 14s\`.
- Manifest check: no \`android.permission.INTERNET\`.
- APK signer: Android Debug; RSA 2048; APK Signature Scheme v2 verified.
- Signing certificate SHA-256: \`843b6b3f84ef733fc48b40cb08ae0035e3da9abba0fb1cd8e880eff7ef542b9b\`.
- APK SHA-256: \`1ac34c9bf6a69a18070a649e20a2c8af4e4df167fbe27f634e3feef7afa37eb9\`.
- APK size: 29,296,136 bytes.
- GitHub Actions artifact ID: \`16968383813\`, expires 2027-01-15.

The artifact ZIP was downloaded in this session. Its SHA-256 (\`5ade96621620e206144fe7c61949c4a676556370bbb1ba7229b25f1860513d90\`) matches the Actions artifact digest. Its embedded \`SHA256SUMS.txt\` validates the APK binary.

The workflow ended with a failed direct-publish step because the earlier \`peaceiris/actions-gh-pages\` action could not authenticate its Git push. This did not invalidate Gradle build, APK verification or artifact upload. Publication is being changed to use the GitHub Git Data API.

No emulator installation or launch is claimed. The Android 15 emulator was started, but the local-path ApkRunner installation uploader could not be reached from the execution container. No physical HONOR ALI-AN00 test was performed. Accessibility runtime, UI screenshots, process restart, task execution, network and performance checks remain pending.


## Latest source build: run #14

- Workflow: https://github.com/Bochishido/nexus-skydive-project/actions/runs/49734999234
- Source commit: \`1baee49f89a193ad13e0b731cbaa7560e12e697c\`.
- Gradle tasks: \`testDebugUnitTest\`, \`lintDebug\`, and \`assembleDebug\` all passed.
- Unit report: 9/9 tests passed; zero failures, errors, or skipped tests.
- APK verification and APK/test report artifact upload passed.
- Latest APK SHA-256: \`0541c7b82d32112a7575884084b55661abc134cda17091805f01766131424d1c\`.
- APK Actions artifact: 16970680340 (expires 2027-01-15).
- Test/lint report artifact: 16969691728.

The optional direct publisher failed with HTTP 401 \`Bad credentials\` from the workflow token. The current workflow is being changed to keep this optional publishing failure from making a successful build red; the Actions artifacts remain the canonical CI downloads. APK Runner installation and visual QA are still pending; this is not a physical HONOR test.
