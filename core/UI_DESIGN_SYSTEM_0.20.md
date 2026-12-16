# NEXUS Core 0.20 — UI design system

## Direction

Obsidian Glass: near-black green-tinted surfaces, restrained emerald and teal highlights, cool off-white typography, and cinematic natural imagery. Glow is reserved for selected actions and status accents; it is not used as a substitute for contrast.

## Information architecture

Primary navigation: Home, Ask, Research, Memory, Studio. Mobile navigation is a floating five-item bottom bar with safe-area handling. Desktop uses a centered compact navigation rail.

Home priorities: (1) one primary Ask NEXUS action, (2) four real destinations, (3) the uploaded deterministic GridWorld benchmark with its rule-based disclaimer, and (4) native model research with an explicit experimental status. Legacy starters, detailed guidance, capabilities and the older adapter demonstration stay in an expandable section.

## Responsive behavior

The scenic hero is full-bleed within a rounded glass frame. At phone widths, text anchors to the lower third with a dark gradient for legibility. Workspace tiles become a 2×2 grid. The benchmark shows three equal compact result cards. Bottom navigation floats above the Android gesture area.

## Honesty constraints

No fictitious uptime, performance, model-health or completion percentages are displayed. The benchmark cards explicitly say they are rule-based baselines. The native model is labelled research in progress and not conversation-ready. AI connection status is driven by the existing Worker connection check.
