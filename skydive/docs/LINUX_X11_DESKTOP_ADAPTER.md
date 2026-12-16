# Linux X11 Desktop Adapter (alpha.10)

## Supported scope

`LinuxX11DesktopDriver` implements the existing `ComputerUseGateway` driver contract for a dedicated Linux X11 display. It is not a Wayland, macOS or Windows driver. It does not connect to the user's shared desktop by default.

The host must provide Python 3, `python-xlib` with the XTest extension, X11/Xauthority, and `scrot` for screenshots. Tests additionally use Xvfb, `xauth`, Openbox and Tkinter. The adapter executes the X11 helper with `execFile` (no shell), with bounded timeouts, output sizes and an AbortSignal.

## Authorization boundary

The driver requires:

- An Xauthority file that exists, is a regular non-symlink file, is owned by the current OS user, and has no group/world permission bits (normally mode `0600`).
- A host `displayAccessCheck` callback on session open, every observation and every dispatch. It receives the gateway-provided owner ID, consent scope, display, Xauthority path and exact WM_CLASS allowlist.
- The callback must return `{ granted: true, dedicatedDisplay: true }` only after checking the authenticated user's consent and proving that the display is dedicated to this runner. A Boolean `true` is rejected.
- The shared gateway's authenticated consent verifier, live policy and exact-action approval. Since X11 windows do not expose a reliable cross-toolkit semantic control tree, all opaque desktop interactions (click, keypress, scroll, Back) require a fresh single-use approval for the exact action and observation.

Xauthority is an X server client authentication credential, not per-application confinement. A malicious process that already has access to the same X server may observe or control that display. Therefore `dedicatedDisplay: true` must mean a separate X server/session whose Xauthority is not shared with unrelated processes. Do not point this adapter at a normal shared `:0` desktop and do not weaken the check to make it start.

## Observation and actions

- The allowlist contains exact X11 `WM_CLASS` class names, case-sensitive. Only visible matching top-level windows are exposed. Their titles are untrusted labels.
- Each target is bound to the observed XID and class. Before click dispatch the helper rechecks that the same window still exists, remains visible and has the same class.
- `click` activates the center of the observed window. `keypress` is restricted to the gateway's small key allowlist and optional Ctrl/Alt/Shift/Meta modifiers. `scroll` is bounded to at most ten wheel events. `back` maps to Alt+Left.
- Arbitrary text injection is intentionally disabled. The driver cannot reliably determine which X11 widget is a password, OTP or payment field, so text must be entered directly by the user.
- `captureScreenshot()` returns an ephemeral PNG buffer and dimensions. It writes the capture to a randomly named temporary directory and removes that directory on both success and failure. Calls must go through `ComputerUseGateway.captureScreenshot()`, which checks the active session and foreground scope before and after capture, validates the PNG signature/dimensions and 32 MiB maximum, rejects concurrent actions/captures, and allows at most 20 screenshots per session. The gateway audit contains only dimensions and byte length. `DurableComputerUseCoordinator.captureScreenshot()` commits metadata with `imageBytesPersisted: false`; pixel bytes are never written to SQLite.
- A screenshot does not refresh the driver target observation. Capture latency may exceed the 5-second action freshness window; call `observe()` again before proposing an action.
- The caller must cancel the gateway session on user takeover. Aborted helper processes are terminated; the driver removes its session record on close.

## Local acceptance evidence

`npm run check:desktop` starts a real Xvfb X server with an Xauthority cookie and TCP listening disabled, launches Openbox and a Tk application fixture, then verifies window discovery, screenshot signature/dimensions, XTest click dispatch and a changed window title. Further tests prove display-grant denial, user-only text entry, shared-gateway screenshot handling, single-use approval, post-action observation, session cancellation, and a real SQLite-backed desktop action followed by database reopen and checkpoint recovery.

This verifies the Linux X11 code path against a dedicated virtual X server and real local application process. It does not claim acceptance on a physical workstation, Wayland session, or other desktop OS. The virtual-display test does not prove host firewall isolation, and the X11 driver does not claim to provide that capability.

## Example host wiring

```js
import { ComputerUseGateway, LinuxX11DesktopDriver } from './src/index.mjs';

const desktop = new LinuxX11DesktopDriver({
  display: process.env.DISPLAY,
  xAuthority: process.env.XAUTHORITY,
  displayAccessCheck: async ({ ownerId, consentScope, display, xAuthority, allowlist }) => {
    // Replace with a real NEXUS consent + dedicated-X-server supervisor check.
    // Return the structured grant only after both checks succeed.
    return await supervisor.verifyDedicatedDisplay({ ownerId, consentScope, display, xAuthority, allowlist });
  },
});

const gateway = new ComputerUseGateway({
  drivers: { desktop },
  verifyConsent: nexus.verifyConsent,
  authorizeApproval: nexus.authorizeApproval,
  policy: nexus.evaluateComputerUseAction,
});
```

The `supervisor` and `nexus` objects above are host integration contracts, not implementations exported by this package. Missing checks must deny; do not replace them with unconditional grants.
