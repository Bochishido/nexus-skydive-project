# NEXUS — NOCTURNE OBSERVATORY
## Visual research, product decisions and Compose design-system specification

**Research baseline:** Alpha.28 screenshots at `a27147f07a71a802d7e045249b7a899b16ce48c6`  
**Implementation base:** `feature/m2-burmese-english-tts` at `99fb9299b90e93177fb6aa41f963add041fecbc0`  
**Implementation branch:** `feature/nocturne-observatory-ui`  
**Scope:** Android / Jetpack Compose / HONOR MagicOS 9 / Android 15

---

## 1. Evidence reviewed

The six Alpha.28 application screenshots were reviewed as actual device captures, not recreated design boards:

- [Chat](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261217_235810_com_bochishido_nexus_skydive_MainActivity.jpg)
- [Overview](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261217_235815_com_bochishido_nexus_skydive_MainActivity.jpg)
- [Tasks](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261218_000059_com_bochishido_nexus_skydive_MainActivity.jpg)
- [Approvals](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261218_000120_com_bochishido_nexus_skydive_MainActivity.jpg)
- [Activity](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261218_000133_com_bochishido_nexus_skydive_MainActivity.jpg)
- [Settings](https://github.com/Bochishido/nexus-skydive-project/blob/a27147f07a71a802d7e045249b7a899b16ce48c6/Screenshot_20261218_000147_com_bochishido_nexus_skydive_MainActivity.jpg)

The source review covered `SkydiveDashboard.kt`, `MainActivity.kt`, the active M2 LiteRT-LM runtime, the task proposal and execution-gate callbacks, Nara SAR microphone flow, Nara TTS flow and CameraX still-image path.

### Screenshot diagnosis

| Screen | Alpha.28 observation | Redesign response |
|---|---|---|
| Chat | Two companion illustrations compete; empty-state headline is clipped behind the composer; header and status copy consume too much height; six tiny-icon destinations are hard to scan. | One compact companion in the header; editorial but short empty state; fixed composer area; five labelled destinations; explicit Photo / Listen / Camera / Voice actions. |
| Overview | Long scroll of oversized cards and policy paragraphs; actual device state is hard to distinguish from explanatory copy. | Small live status metrics first; concise Core, Voice, Camera and Local Intelligence groups; capability notes remain factual. |
| Tasks | Large hero and repeated proposal-only explanation dominate the planner. | Objective and Worker result take priority; execution limitations remain clear but compact. |
| Approvals | Safety state and emergency stop are visually buried below a large hero. | Safety is removed from bottom-nav competition but always directly reachable from the header; emergency stop is prominent at the top of its destination. |
| Activity | Large hero repeats that the journal is offline, followed by a separate snapshot card. | Clearly separate “no durable events yet” from the live, read-only state snapshot. |
| Settings | Dense technical copy is compressed into a tall, repetitive card stack. | Five progressive-disclosure groups; Local Model opens by default, other configuration groups collapse until requested. |

---

## 2. Shipped-product research and decisions

This is a pattern study, not a request to imitate another product's branding.

### ChatGPT mobile and Voice

The official Android app listing documents voice conversations and image input. The official Voice guidance describes voice as a conversation mode with selectable voices and a transcript associated with the chat, rather than a disconnected utility screen.

**Adopt:** keep voice, transcript and text in one conversation context; make microphone state explicit; maintain interrupt/stop access; keep photo selection close to the composer.  
**Avoid:** recreating ChatGPT's layout, colors, icons or branded voice presentation.

References:
- [ChatGPT for Android — Google Play](https://play.google.com/store/apps/details?id=com.openai.chatgpt)
- [Voice Mode FAQ — OpenAI Help Center](https://help.openai.com/en/articles/8400625-voice-mode-faq)

### Perplexity Android

The Perplexity Android screen-flow reference used in this study is a real-device capture record (not a portfolio mockup). It is useful as a shipped search-product comparator for prompt entry, progressive disclosure and information density.

**Adopt:** a clear primary input, restrained secondary actions, readable source/content hierarchy and low-friction access to follow-up controls.  
**Avoid:** turning NEXUS into a search-result clone or borrowing its brand identity.

Reference:
- [Perplexity Android app screen captures — UI Lane](https://uilane.com/apps/perplexity)

### Material 3 Expressive and Jetpack Compose

The existing app already uses Compose Material 3. The official Compose guidance positions Material 3 as a theming and component system and documents expressive motion, shape and typography options.

**Adopt:** Material semantics, accessible touch targets, consistent type roles, predictable surfaces and motion that communicates state.  
**Avoid:** treating expressive design as permission to add continuous animation, oversized pills or excessive shape variation.

Reference:
- [Material Design 3 in Jetpack Compose — Android Developers](https://developer.android.com/develop/ui/compose/designsystems/material3)

### Nothing OS

Nothing's current OS design language emphasizes a custom type system, consistent iconography, restrained micrographics, grouped settings and purposeful motion.

**Adopt:** compact data labels, aligned micrographics, deliberate negative space and grouped technical settings.  
**Avoid:** copying the dot-matrix identity, glyphs or monochrome brand signature. NEXUS uses a warmer observatory palette and a living companion instead.

Reference:
- [Nothing OS](https://nothing.tech/pages/nothing-os)

### HONOR MagicOS 9 and Magic Capsule

HONOR's official material describes Magic Portal and Magic Capsule as system-level contextual surfaces. HONOR support material also explains that Capsule availability is tied to supported preset functions; it is not a generic guarantee that any app notification becomes a native Capsule.

**Adopt:** glanceable status, compact transitions and a small persistent point of orientation.  
**Avoid:** claiming that the in-app portal is the native Magic Capsule, depending on an undocumented/private HONOR API, or treating an ordinary notification as proof of native Capsule support.

References:
- [HONOR MagicOS 9](https://www.honor.com/global/magic-os/)
- [HONOR Support — Magic Capsule](https://www.honor.com/global/support/content/en-us15837542/)

---

## 3. Product identity

**Name:** NEXUS — NOCTURNE OBSERVATORY  
**Design premise:** a quiet, nocturnal instrument for a capable AI companion. The interface should feel observant and alive without looking like a generic “AI dashboard”.

The Japanese influence is expressed through restraint, asymmetry, deliberate spacing, editorial hierarchy and quiet detail—not decorative kanji, stereotyped motifs or ornamental overload.

The companion is a recognizable vector character rendered directly in Compose Canvas. This avoids shipping a large raster asset or introducing an image-rendering dependency. Full portrait and compact chibi modes share the same face, hair, outfit and expression language. Only the header displays the companion; empty chat and other screens do not duplicate her.

### Companion expression contract

| State | Trigger in current UI | Expression cue |
|---|---|---|
| Resting | No active audio, inference, analysis or TTS | Soft open eyes, relaxed smile, low-amplitude breathing |
| Listening | User-started microphone capture | Attentive gaze and open mouth |
| Thinking | Chat generation or local inference | Slight upward gaze and focused mouth |
| Observing | Camera still analysis | Side focus and copper observation mark |
| Speaking | TTS message playback | Open mouth and fine sea-glass arc |

The state label is an interface reflection of the connected app state, not a claim that the model has emotions or independent awareness.

---

## 4. Design tokens

### Color

| Token | Hex | Role |
|---|---|---|
| Obsidian | `#0A0D12` | Application background |
| Graphite | `#111720` | Primary surface |
| Raised graphite | `#1A242C` | Nested surface / disabled control |
| Porcelain | `#F0ECE4` | Primary text |
| Mist | `#9AA6A8` | Secondary text and metadata |
| Burnished copper | `#D99B70` | Editorial accent, state emphasis |
| Sea-glass | `#91CFC0` | Primary action and healthy state |
| Smoky iris | `#B3A4E5` | Thinking/secondary expression accent |
| Muted coral | `#E58F88` | Destructive and emergency actions |
| Observatory blue | `#91B9C3` | Camera and technical information |

WCAG relative-luminance contrast calculations for the proposed foregrounds against the three principal dark surfaces:

| Foreground | Obsidian | Graphite | Raised |
|---|---:|---:|---:|
| Porcelain | 16.52:1 | 15.27:1 | 13.37:1 |
| Mist | 7.78:1 | 7.19:1 | 6.30:1 |
| Copper | 8.22:1 | 7.60:1 | 6.66:1 |
| Sea-glass | 11.02:1 | 10.19:1 | 8.92:1 |
| Smoky iris | 8.67:1 | 8.02:1 | 7.02:1 |
| Muted coral | 7.98:1 | 7.38:1 | 6.47:1 |

These ratios describe the solid token pairs only. Alpha overlays, disabled text, outlines and small visual details require separate verification in the rendered UI.

### Type

- Functional copy: Android system sans-serif to preserve native script fallback and Burmese legibility.
- Short English editorial headings: system serif for a restrained observatory/magazine contrast.
- Screen index and micro-label: 9sp, semibold, tracked uppercase.
- Supporting copy: 11–12sp with 15–17sp line height.
- Message body: 14sp with 22sp line height.
- Page title: 27sp with 31sp line height.
- Composer: Material text field with normal system text sizing and multiline expansion.

Do not apply a decorative Latin typeface to Burmese. Burmese copy must continue to use Android's script-capable system fallback.

### Spacing and geometry

- Base spacing unit: 4dp.
- Working rhythm: 4 / 8 / 12 / 16 / 20 / 24dp.
- Screen horizontal inset: 16–18dp.
- Major content groups: 12–14dp vertical separation.
- Surface corner radius: 13–18dp; use larger geometry only for the portal/character composition.
- Borders: 1dp, low contrast. Do not outline every nested element.
- Touch controls: aim for a 48dp minimum height where practical.
- Five labelled primary bottom destinations; Approvals remains one tap away through the header Safety control.

### Motion

- Companion breathing: approximately 1.8% scale variation over 2.8 seconds.
- Blink cycle: approximately 4.7 seconds with a short closure.
- State changes should be discrete and tied to real input, inference, camera or TTS callbacks.
- No continuous shimmer, particle field, high-intensity glow or expensive blur.
- Avoid animating entire scrolling surfaces. Use small, low-cost vector changes.

---

## 5. Navigation and screen architecture

| Route | Primary purpose | Information priority |
|---|---|---|
| Chat | Text, image, microphone and offline voice interaction | Conversation history → state → tools → composer |
| Overview | Read-only runtime and device view | Core/model/gate state → Voice → Camera → local inference |
| Tasks | Build a structured Worker proposal | Objective → result/status → explicit proposal-only boundary |
| Approvals | Permission and execution-safety controls | Emergency stop → gate state → device access → truthful queue status |
| Activity | Historical event view when implemented | Empty journal truth → live state clearly labelled as non-history |
| Settings | Configuration | Model → Core → permissions → safety → build information |

The bottom bar presents Chat, Overview, Tasks, Activity and Settings. Approvals is deliberately omitted from the bar but is reachable through the always-visible Safety header control. All six routes remain present.

---

## 6. Functionality preservation and current limits

The redesigned UI keeps the current M2 callback contract for local LiteRT-LM inference, bounded chat history, Nara SAR speech capture/transcription, Nara TTS voice selection and playback, NEXUS Core connection and task proposals, CameraX still capture, execution-gate state, Android access settings and emergency stop.

The photo picker is restored from the existing M1 implementation because it was absent from the current M2 source head. It accepts JPEG, PNG and WebP; bounds the source to 24 MiB; normalizes orientation and resizes via the current camera-image preparation path; enforces the 6 MiB model-input cap; and submits the temporary image to the local LiteRT-LM multimodal method. It is not a cloud upload. Source and model-input temporary files are deleted after use or cleanup. A selected photo remains available for retry when analysis fails.

The following remain unimplemented and must not be represented as available:
- General device-action dispatch or autonomous Android control.
- A connected exact-action approval queue / policy engine.
- A durable Activity journal.
- Continuous camera vision, live video understanding or screen sharing.
- Native HONOR Magic Capsule integration.

The in-app portal is a Compose surface only. No private HONOR API or unsupported notification-to-Capsule promotion is assumed. Native integration requires separate device verification against HONOR's supported task/notification behavior.

---

## 7. QA and acceptance matrix

The Android workflow currently performs JVM unit tests, Android lint, debug APK assembly, package/permission/signature checks and ARM64 ABI validation. Node CI remains a separate project-level regression workflow.

| Area | Required verification |
|---|---|
| All destinations | No clipped content, navigation labels readable, safety one tap away |
| Empty/populated chat | Single companion, no overlap, stable composer, transcript auto-follow |
| Text response | Send, stream, stop/cancel, error, empty output, history restore |
| Photo | Picker MIME rejection, 24 MiB source bound, EXIF normalization, 6 MiB output bound, local-only flow, temporary-file cleanup |
| Voice | Start/stop microphone, Nara installed/missing/download, opt-in cloud transcription, TTS setup and playback |
| Camera | Permission denial, preview, front/back switch, one still, local analysis, cancel |
| Model | Missing, imported, verified, initializing, ready, generation failure and low-memory states |
| Settings | Accordion state, password masking, save/test/forget, model import/cancel, safety controls |
| Accessibility | Burmese/English rendering, scalable text, semantics and 48dp controls |
| Device | HONOR ALI-AN00 install, keyboard/insets, font scales, real interaction, frame pacing and memory |

**Acceptance rule:** CI success is not physical-device acceptance. Screenshots and performance must be captured from the redesigned APK on the target HONOR device before those criteria can be marked as device-verified.

---

## 8. Primary research links

1. [OpenAI ChatGPT Android app](https://play.google.com/store/apps/details?id=com.openai.chatgpt)
2. [OpenAI Voice Mode FAQ](https://help.openai.com/en/articles/8400625-voice-mode-faq)
3. [Perplexity Android screen capture reference](https://uilane.com/apps/perplexity)
4. [Android Developers — Material 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)
5. [Nothing OS](https://nothing.tech/pages/nothing-os)
6. [HONOR MagicOS 9](https://www.honor.com/global/magic-os/)
7. [HONOR Support — Magic Capsule](https://www.honor.com/global/support/content/en-us15837542/)
