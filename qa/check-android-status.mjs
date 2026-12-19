import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const [gradle, rootReadme, androidReadme, acceptance, currentStatus] = await Promise.all([
  readFile("android/app/build.gradle.kts", "utf8"),
  readFile("README.md", "utf8"),
  readFile("android/README.md", "utf8"),
  readFile("docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md", "utf8"),
  readFile("docs/CURRENT_ENGINEERING_STATUS_2026-12-19.md", "utf8"),
]);

const versionName = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1];
const versionCode = gradle.match(/versionCode\s*=\s*(\d+)/)?.[1];
assert.ok(versionName, "android/app/build.gradle.kts must define versionName");
assert.ok(versionCode, "android/app/build.gradle.kts must define versionCode");

assert.ok(
  rootReadme.includes("**Current Android development line:** " + versionName),
  "README.md must advertise the Gradle version " + versionName,
);
assert.ok(
  androidReadme.includes("**Development version:** " + versionName),
  "android/README.md must advertise the Gradle version " + versionName,
);

const alpha = versionName.match(/alpha\.(\d+)/)?.[1];
assert.ok(alpha, "Expected an alpha version, got " + versionName);
assert.ok(
  acceptance.includes("## Current Alpha." + alpha + " / Nocturne checkpoint"),
  "Acceptance register must contain the current Alpha." + alpha + " checkpoint",
);
assert.ok(
  currentStatus.includes(versionName),
  "Current engineering status must mention " + versionName,
);
assert.ok(
  currentStatus.includes("No production GitHub release"),
  "Current engineering status must preserve the production-release boundary",
);

console.log(
  "Android status consistency passed: " + versionName + " (versionCode " + versionCode +
  ") is aligned across Gradle, both READMEs and the acceptance record.",
);
