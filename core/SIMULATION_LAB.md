# NEXUS Core 0.9 — Simulation Lab

## Purpose

Simulation Lab is a deterministic, browser-local environment for learning how to define states, observations, actions, rewards, policies and evaluation metrics before NEXUS is allowed to affect external systems.

## Environment

The initial environment is a small 7×7 grid world with walls, hazards, a start location, a goal location, a step limit and an energy budget. The agent receives a bounded observation. Every action changes only an immutable JavaScript state object.

Available environments:

- `starter-maze`: walls and hazards;
- `open-field`: more open navigation with obstacles;
- `detour-maze`: the shortest route initially moves away from the goal, exposing a greedy local-choice failure.

Allowed actions: north, east, south, west and wait.

Baseline policies:

- `shortest_path`: breadth-first shortest-path planner using the complete map;
- `greedy`: chooses a locally attractive nearby move using Manhattan distance and visit counts;
- `random`: deterministic pseudo-random direction selection from the environment seed and step count.

## Measures

Each episode records success, terminal state, steps, energy used, collisions, hazard visits, cumulative reward, action trace and final position. Benchmarks run multiple policies across the same explicit seed list and return mean statistics and per-episode outcomes.

The detour maze is intentionally useful because the shortest-path policy succeeds while the greedy local policy gets trapped. This is a constructed demonstration of a known planning distinction, not a discovery by an AI model.

## Reproducibility

A benchmark records scenario ID, seed list, step limit, policy IDs and every episode result. Same scenario, policy and seed produce the same action sequence. Use the JSON export to preserve experiment results.

## Safety boundary

The simulation module has no network, file, shell, arbitrary code or phone-control access. It operates only on an in-memory simulation state. The UI's local save stores the latest state and benchmark in browser localStorage; storage is not encrypted or synced.

## Acceptance criteria

- State creation rejects invalid scenarios, seeds and budgets.
- Transitions reject unknown actions and terminal-state changes.
- Walls/boundaries block movement and record collisions.
- Energy and step budgets produce terminal states.
- Shortest-path baseline reaches the goal in every included scenario.
- Greedy and random baselines expose different failure profiles in the detour scenario.
- Fixed scenario/policy/seed runs are exactly reproducible.
- Benchmark output includes the full seed set and per-run results.

## Limitations and next research

This is a small fully specified grid-world. The shortest-path policy has full map access while the other policies use local information; results are therefore comparisons of named baselines under explicit assumptions, not a fair comparison between trained models. Future experiments should add partial observability, unknown maps, multi-objective resource collection and learned policies only after a clearly defined benchmark and independent evaluation exist.

## Recorded release benchmark

`benchmarks/nexus-gridworld-0.9-detour-10-seeds.json` records a reproducible ten-seed detour-maze comparison (seeds 1–10, 48-step cap). In this constructed scenario, shortest-path completed 10/10 runs in 18 mean steps with mean reward 8.3 and zero collisions; greedy completed 0/10, with mean reward -4.8; seeded-random completed 0/10, with mean reward -16.5 and 13 mean collisions. These measurements describe only this environment and these hand-written baselines. The artifact is tested against the simulator implementation to ensure the recorded results can be reproduced exactly.
