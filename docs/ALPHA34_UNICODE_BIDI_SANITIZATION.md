# Alpha.34 — Unicode bidirectional-control sanitization

## Finding

The Alpha.33 screen-observation labels and model-generated approval-card reasons did not consistently remove Unicode bidirectional controls. The screen-label sanitizer removed most explicit bidi overrides and isolates, but omitted U+061C ARABIC LETTER MARK, U+200E LEFT-TO-RIGHT MARK, U+200F RIGHT-TO-LEFT MARK, and U+202C POP DIRECTIONAL FORMATTING.

These characters can alter the visual ordering of untrusted text shown in the observation review UI. They do not provide a legitimate reason to change the source application's content, and should not be preserved in sanitized labels.

## Change

- Add one shared `UntrustedTextPolicy` and apply it to both screen-observation labels and model-generated app-launch approval reasons.
- Strip the complete Unicode Bidi_Control set: U+061C, U+200E–U+200F, U+202A–U+202E, and U+2066–U+2069.
- Preserve U+200C ZERO WIDTH NON-JOINER and U+200D ZERO WIDTH JOINER. They are not bidi controls and are important for shaping scripts, including Myanmar.
- Keep existing length, node-count, depth, privacy and local-chat trust-boundary limits unchanged.
- Add JVM regression tests that exercise all bidi-control code points in screen labels and approval reasons, and verify Myanmar shaping joiners survive.

## Verification boundary

The source change is being submitted on a child branch of the verified Alpha.33 head. CI must pass for that exact child-branch commit before the fix is considered CI-qualified. Emulator and HONOR ALI-AN00 runtime checks remain separate and are not implied by JVM tests.
