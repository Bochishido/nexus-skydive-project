# NEXUS Skydive Research Decisions — 2026-12-15

## Product target

The product reference is **OpenAI Skydive** announced on 14 December 2026. OpenAI describes a macOS desktop-app experience with typed/voice instructions, live visual awareness, interactive cursor control, real-time guidance and interruption/takeover. The public product description says it streams live desktop video and audio to the model; prior computer-use loops relied on repeated screenshot/action/observation requests. Its claimed speed improvement is a vendor statement, not an independently replicated NEXUS benchmark.

NEXUS will reproduce the broad capability pattern with independent components and staged verification. It will not claim parity with OpenAI's private inference stack or use OpenAI's proprietary source.

## Selected foundations

| Area | Decision | Rationale / boundary |
|---|---|---|
| Agent control plane | Existing NEXUS Core | Preserve existing task, policy, durable execution, approval and recovery design. |
| Browser runner | Playwright BrowserContext | Isolated non-persistent contexts; target-aware browser automation. Requires a Node runner outside Cloudflare Workers. |
| Android reference implementation | OpenPhoneUse (MIT) | Active Android phone-use project using AccessibilityService and screenshot + accessible-element targeting. Study and selectively adapt after exact source/dependency/license review; do not merge a second planner/runtime wholesale. |
| Android capture | AccessibilityService `takeScreenshot()` (API 30+) first; MediaProjection only as a separately consented fallback/capability | The inspected MIT reference uses the system AccessibilityService screenshot API. This avoids making MediaProjection a default requirement; secure/custom-rendered windows still need real-device validation. |
| Desktop | Separate native/macOS and Windows adapters | OS permissions differ; do not hide them behind a generic unsupported abstraction. |
| Model/perception | NEXUS provider-neutral adapters | Replaceable models; no hardcoded dependency on one provider or unapproved API spend. |

## License and version notes

- OpenPhoneUse identifies itself as MIT licensed, and its latest published APK release found in this review is v0.0.10 (2 December 2026). Its source tree continued receiving commits on 14 December 2026. Therefore the latest release APK is not necessarily built from the latest source commit; do not assume identical versions. No OpenPhoneUse source code has been copied into this prototype.
- Playwright is not bundled into this prototype. The package now declares the exact `playwright@1.66.0` peer version and Node.js 22+ runtime baseline. The package's actual browser binary and real Chromium session remain untested in this workspace. The adapter requires `BrowserContext.routeWebSocket` and a caller-supplied verified OS-level egress-isolation callback.
- No TinyFish, paid hosted browser service or external paid agent framework is used.

## Security decisions

- NEXUS policy/consent/approval remain the sole authority.
- Browser sessions use new non-persistent contexts; no user's personal browser profile or stored cookies are imported.
- The browser origin boundary now combines a per-session authenticated loopback CONNECT proxy with exact HTTPS-origin rules, DNS resolution in the proxy process, public-IPv4 validation and connection to the resolved IP. Playwright request routes are a second layer. A redirect can follow without re-triggering the route handler, so origin enforcement must happen at the CONNECT proxy as well. The Chromium process still requires an independently verified OS/container egress fence that blocks direct TCP, DNS, UDP and WebRTC.
- Password, OTP, and detected payment credential entry is user-only.
- Android screen and UI operations are available only through an explicitly user-enabled AccessibilityService. The first capture path is `AccessibilityService.takeScreenshot()` (API 30+) behind its declared metadata capability; MediaProjection is not the default. There is no hidden boot-time or unattended capture.

## Reviewed source register

1. OpenAI, **Meet Skydive**, 14 December 2026 — https://openai.com/index/meet-skydive/
2. OpenAI Help Center, **Using Skydive on your Mac** — https://help.openai.com/en/articles/20001745-using-skydive-on-your-mac
3. OpenAI API Docs, **Computer Use** — https://developers.openai.com/api/docs/guides/tools-computer-use
4. Playwright, **Browser contexts / isolation** — https://playwright.dev/docs/browser-contexts
5. Playwright, **BrowserContext API** — https://playwright.dev/docs/api/class-browsercontext
6. Playwright, **Locator ariaSnapshot** — https://playwright.dev/docs/api/class-locator
7. Playwright, **WebSocketRoute / routeWebSocket** — https://playwright.dev/docs/api/class-websocketroute
8. Android Developers, **AccessibilityService API** — https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
9. Android Developers, **Media projection** — https://developer.android.com/media/grow/media-projection
10. Android Developers, **Android 15 foreground-service changes** — https://developer.android.com/about/versions/15/changes/foreground-service-types
11. OpenPhoneUse, **source repository** — https://github.com/joungminsung/OpenPhoneUse
12. OpenPhoneUse, **published releases** — https://github.com/joungminsung/OpenPhoneUse/releases

## Remaining research/engineering questions

- Whether a Chromium browser runner will be deployed as a local desktop helper or an isolated build runner; the answer depends on recovery of the Core source, device access and user experience requirements.
- Whether Android first implementation should combine AccessibilityService UI tree with opt-in MediaProjection frames, or start with UI-tree actions alone. It must be measured on the target Android 15 HONOR phone.
- Which multimodal model endpoint is allowed and affordable. ChatGPT subscription access must not be represented as interchangeable with developer API billing.
- How to deliver streaming video/audio without persisting media, overloading the device, or creating an unbounded surveillance surface.

## Additional browser-network research reviewed for alpha.4

13. Playwright, **Network guide** — https://playwright.dev/docs/network (reviewed 15 December 2026; documents HTTP proxy use per browser context and that route handling does not run on each redirect hop).
14. Playwright, **BrowserContext API** — https://playwright.dev/docs/api/class-browsercontext (reviewed 15 December 2026; documents isolated non-persistent contexts and context-level proxy configuration).
15. npm, **playwright 1.66.0** — https://www.npmjs.com/package/playwright (reviewed 15 December 2026; stable package listing, Apache-2.0 metadata and version catalog).
16. Playwright, **Release notes** — https://playwright.dev/docs/release-notes (reviewed 15 December 2026; current Node support note for the 1.66 release family).


## Android source audit reviewed for alpha.5

17. OpenPhoneUse, **main source HEAD** `c0a2072922adab16e24323a1fd0fb759bee9392a` (14 December 2026) — https://github.com/joungminsung/OpenPhoneUse/commit/c0a2072922adab16e24323a1fd0fb759bee9392a
18. OpenPhoneUse, **MIT License** — https://github.com/joungminsung/OpenPhoneUse/blob/main/LICENSE
19. OpenPhoneUse, **AccessibilityDeviceController** — https://github.com/joungminsung/OpenPhoneUse/blob/main/app/src/main/java/com/phoneuse/service/AccessibilityDeviceController.kt
20. OpenPhoneUse, **AccessibilityTreeReader** — https://github.com/joungminsung/OpenPhoneUse/blob/main/app/src/main/java/com/phoneuse/service/AccessibilityTreeReader.kt
21. Android Developers, **AccessibilityService.takeScreenshot** (API 30+) — https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshot(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback)
22. Android Developers, **Create an accessibility service** — https://developer.android.com/guide/topics/ui/accessibility/service

The source-pinned review is documented in `ANDROID_REFERENCE_AUDIT.md`. No third-party code was copied into this package.


## IPv4 special-purpose registry review for alpha.6

The proxy's IPv4 predicate was cross-checked against the IANA IPv4 Special-Purpose Address Registry (registry page last updated 2025-10-09). The previous `192.0/16` test was broader than the registry: it also excluded globally reachable allocations such as `192.31.196.0/24`, `192.52.193.0/24` and `192.175.48.0/24`. The classifier now blocks the relevant `192.0.0.0/24`, `192.0.2.0/24` and `192.168.0.0/16` ranges without treating all `192.0.x.x` destinations as non-public. The `192.0.0.0/24` block remains conservatively rejected as a whole even though IANA marks some individual anycast entries within it globally reachable. This is a deliberate false-negative preference, not a full replacement for OS-level egress filtering.

23. IANA, **IPv4 Special-Purpose Address Space** — https://www.iana.org/assignments/iana-ipv4-special-registry (last updated 9 October 2025; authoritative `Globally Reachable` field).
24. Node.js, **HTTP API / IncomingMessage.rawHeaders** — https://nodejs.org/api/http.html (reviewed for raw duplicate-header handling).


## Dual-stack proxy policy review for alpha.8

- IPv6 handling is based on the IANA IPv6 Special-Purpose Address Registry, last updated 9 October 2025. The predicate requires 2000::/3 global-unicast space and denies non-global allocations. Inside 2001::/23, only the more-specific entries with `Globally Reachable = True` are admitted; 2001:db8::/32, 2002::/16 (6to4) and 3fff::/20 (documentation) are explicitly denied. The well-known translation prefix 64:ff9b::/96 is conservatively denied because it falls outside the ordinary global-unicast block, despite its registry entry being globally reachable.
- Both A and AAAA DNS queries are performed before choosing an upstream socket. ENODATA/EAI_NODATA is treated as an absent RRset; other DNS errors fail closed. Every record must parse as the expected family and be globally reachable. A mixed private/non-global result in either family rejects the entire connection. The upstream connects to one pinned address/family, avoiding a second DNS resolution.
- IPv6-only DNS and loopback-tunnel behavior is tested with real local TCP sockets and deterministic DNS/connect injection; this does not contact public IPv6 destinations.
- Sources: IANA, **IPv6 Special-Purpose Address Space** (last updated 9 October 2025), https://www.iana.org/assignments/iana-ipv6-special-registry ; IANA, **IPv6 Address Space** (last updated 23 October 2025), https://www.iana.org/assignments/ipv6-address-space .
