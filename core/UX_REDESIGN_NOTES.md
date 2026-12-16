# NEXUS UX redesign history — Core 0.6 onward

## Problem observed in Core 0.5

- Seven top-level destinations exposed internal engineering concepts before a novice user had completed a first task.
- The Home screen led with a long product thesis, technical mission form, and a five-stage agent architecture explanation.
- Connecting the model and deploying the Worker were presented beside the planner rather than as one-time setup.
- The Ask form exposed task type, success criteria and context even though the user only needed to provide an objective.
- The research page explained retrieval/security internals before the user knew where to find source links.
- Memory backup/import/delete controls competed visually with the everyday task of finding and reusing notes.

## Decisions in Core 0.6

1. **Five destinations:** Home, Ask, Research, Memory, More.
2. **Home is action-oriented:** three clear jobs plus setup status and a short first-use explanation.
3. **Ask starts with one prompt:** optional context is in a disclosure section.
4. **Connection setup is one-time and hidden until needed:** Home's Connect AI action opens it; failed/missing setup routes the user to it.
5. **Research states its actual boundary:** up to three supplied URLs from approved hosts, not general web search.
6. **Memory emphasizes browse/reuse:** backup/import/delete and limitations are available in a disclosure.
7. **Advanced work is not deleted:** provider registry, hypotheses, notes, tests and roadmap stay in More.
8. **Offline demo is kept but de-emphasized:** the old mission sandbox is collapsed on Home.
9. **App-like mobile interaction:** five-item fixed bottom navigation, larger inputs/buttons, safe-area padding, keyboard focus and reduced-motion support.
10. **Progressive enhancement:** PWA installation on HTTPS; local `file://` use remains possible but does not support PWA install/service worker.

## Acceptance checks

- Existing Core 0.4 Worker contract remains unchanged.
- Existing Core 0.5 memory store and review rules remain unchanged.
- Primary navigation has five simple labels and each destination exists.
- No duplicate HTML IDs.
- Required features and app controls remain present.
- PWA manifest includes Android Chromium install fields and 192px/512px icons.
- Service worker ignores non-GET and `/api/` requests; only static shell is cached.
- Missing Worker setup guides the user to connection setup instead of leaving the user at a dead-end alert.
- Mobile screenshot checks are done at 390×844 and 412×915; final use still requires a physical Android device check.


## Core 0.7 — starter and learning layer

- Added eight task starters on Home; choosing one prefills an editable Ask or Research form and never submits automatically.
- Added a local user-template vault with save, load, update and delete operations (20-record cap).
- Added an allowlist check on saved research starter URLs; backend validation remains authoritative.
- Added plain-language capability labels and an expandable guide explaining how to edit prompts, connect AI, review results and use Memory.
- Added explicit clear-draft controls and form length limits.
- Kept the five primary navigation destinations unchanged.


## Core 0.8 — Task Lab usability and boundaries

- Added a Home shortcut called **Run a task** without changing the five main navigation destinations.
- Task Lab is a collapsible work area with an editable objective, task profile and finish line.
- Included a sample task so first-time users can see how the workflow works.
- Each of the four fixed local preparation operations requires a separate approval.
- Saved runs can be reopened, paused/resumed, checked, exported or deleted. Interrupted steps are shown for manual review and are never silently retried.
- The interface labels package verification and human review carefully: neither means the real-world goal is finished.
- Technical runtime details and action scope are documented in `TASK_RUNTIME.md`; normal use is described in `TASK_LAB_GUIDE.md`.
- Existing Ask, Research, Memory, starter templates, five-tab navigation, Core 0.4 Worker contract and Core 0.5 memory schema remain in place.
