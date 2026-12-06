---
name: mcreator-mcp-development
description: Resume and continue autonomous MCreatorMCP development using devin-main, persistent progress docs, full merge gates, RCON verification, and NVIDIA GPU visual proof.
---

# MCreatorMCP Development

Use this skill whenever continuing MCreatorMCP development in this repository. Work in the invoking session only: do not create child sessions or subagents.

The ongoing product goal is iterative improvement of MCreatorMCP until it can generate impressive visible in-game results: boss entities/battles, custom geometry/animations, particles, procedures, structures, dimensions, blocks/items, overlays/GUIs, and projectile/ability effects. Prefer work items that produce demonstrable gameplay-visible outcomes.

## 1. Startup and resume

1. Before doing anything else, read `DEVIN_PROGRESS.md` completely enough to reconstruct:
   - current phase and goal;
   - completed PRs, squash commits, and feature commits;
   - environment state and endpoints;
   - evidence paths;
   - blockers;
   - prioritized backlog.
2. Read the newest relevant phases in `TEST_RESULTS.md` for verification details.
3. Perform the latest-stable MCreator compatibility gate before selecting feature work:
   - Run `scripts/install_latest_mcreator.sh`. It resolves `https://github.com/MCreator/MCreator/releases/latest` without the rate-limited GitHub API, installs the current Linux release under `/home/ubuntu/repos/MCreatorYYYYM`, and refreshes `/home/ubuntu/repos/mcreator-current`. If it refuses because MCreator is running, stop MCreator safely and rerun it.
   - Read the installed `lib/mcreator.jar` manifest and compare the full version/build with the environment state recorded in `DEVIN_PROGRESS.md`.
   - Keep `gradle.properties` pointed at `../mcreator-current` and build the plugin against that install. The build injects the installed MCreator major version into `plugin.json` `supportedversions`; do not hard-code that version back into the source file.
   - If the latest stable version is newer than the verified version, or `DEVIN_PROGRESS.md` does not record a passing compatibility verification for it, treat MCreator migration/compatibility as the first work item before any feature work: install the plugin ZIP into the current install, verify MCP on `:5175` and launcher `:5176`, verify default `createWorkspace` selects the newest available NeoForge generator, regenerate/build a probe workspace, run the full regression matrix, fix all compatibility bugs, and update docs/blueprint evidence before resuming feature backlog work.
   - If the recorded version already matches the latest stable release and its matrix verification passed, do not repeat the migration matrix merely because the skill was invoked again; continue the normal resume flow.
4. Resume from that recorded state. Never restart or duplicate completed work.
5. Inspect the current git branch/status before editing. If the requested state already exists and recorded evidence shows that verification, documentation, review, and merge are complete, make no changes and report that; otherwise resume the incomplete gate or PR step.
6. `devin-main` is the long-lived mainline. Never rebase it onto `master`, rewrite it, force-push it, or merge `master` into it unless the user explicitly instructs otherwise.

## 2. Idempotency requirements

Repeated invocation must be safe. Before creating or modifying anything, detect existing:

- feature branches and open/merged PRs;
- MCreator workspaces and generated mod elements;
- imported models, textures, animations, structures, and procedures;
- evidence videos/screenshots and matrix outputs;
- progress/test documentation entries.

Resume or reuse existing state where appropriate. Avoid duplicate PRs, branches, elements, workspaces, evidence scenarios, and work items. If the requested state already exists, all required evidence is present, and the PR/merge loop is complete, make no changes; if implementation exists but gates or review are incomplete, continue that existing branch/PR instead of restarting.

## 3. Select and isolate one work item

1. Pick one backlog item or implement the user's specific requested item.
2. Check for an existing branch/PR and workspace artifacts for that item first. Reuse or resume them instead of creating duplicates.
3. Create one feature branch off current `origin/devin-main` for that item.
4. Keep changes focused. Avoid committing unrelated or generated local artifacts.
5. Do not commit secrets, API tokens, or video files.

## 4. Implementation rules

- Develop the MCP plugin and validate it through MCreator workspaces and in-game Minecraft runs.
- Prefer general-purpose fixes over scenario-specific hacks.
- Use RCON/server-side verification as the reliable pass/fail signal. GPU screenshots/video are visual proof, not the primary automation oracle.
- Keep display handling behind `MCP_DISPLAY` or existing display helpers so non-Linux ports remain isolated.
- Direct workspace Gradle commands must use `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` unless the environment state in `DEVIN_PROGRESS.md` says otherwise.

## 5. Execution loop

For each iteration:

1. Build the plugin with `./gradlew jar`.
2. Install the resulting plugin ZIP into the local MCreator plugins directory.
3. Restart MCreator on the GPU display and verify MCP is responsive on `:5175` and, when applicable, through the launcher on `:5176`.
4. Exercise the changed capability end-to-end through MCP tools.
5. Regenerate/build the target mod workspace.
6. Start the Minecraft server and verify behavior with RCON commands such as summon/place/inspect.
7. If the scenario launches a client, record at least 5 minutes of video (use `captureSeconds` of 300 or more where supported) and capture corroborating screenshots.
8. Inspect failures and fix them on the same feature branch. Do not open a replacement PR for the same work item.

## 6. GPU visual verification requirements

- Use the real NVIDIA Xorg display, normally `:0`, through the existing display helper.
- Never use Xvfb, llvmpipe, or Wayland for Minecraft rendering verification.
- Every client-launching verification must produce an MP4 at 1920x1080 and 60 fps, at least 5 minutes long, plus at least one corroborating screenshot.
- The video is passing only when it visibly shows the expected content rendering smoothly: correct entity/model/texture, animations playing, particles/procedures firing, or other expected visible feature.
- A black, frozen, obscured, or wrong-content video is a failure to diagnose, not a pass.

## 7. Merge gates — all seven must pass

Do not merge unless every gate passes:

1. **BUILD**: `./gradlew jar` completes with zero errors and zero new warnings relative to the `devin-main` baseline.
2. **PLUGIN LOAD**: MCreator starts on the GPU display with the built plugin installed; `tools/list` responds on `:5175` (and `:5176` through the launcher when applicable); no plugin exceptions appear in the MCreator log.
3. **REGRESSION**: run the full `scripts/mcp_test.py matrix` suite. Every scenario that passed on `devin-main` must still pass; compare exact per-tool statuses where a baseline exists.
4. **FEATURE VERIFICATION**: changed capability is exercised end-to-end in-game; mod builds to a JAR; server starts; RCON returns expected results; `generateTestReport` reports no errors.
5. **VISUAL PROOF**: 1080p60 GPU video at least 5 minutes long and screenshots corroborate the expected visible result, unless the change is strictly non-visual and the PR explains why prior visual evidence is sufficient.
6. **DIAGNOSTICS CLEAN**: `diagnoseBuildErrors` reports no errors; server logs contain no new mod/plugin exceptions or stack traces. Headless OpenAL audio errors are environmental and exempt.
7. **DOCS**: `DEVIN_PROGRESS.md`, `TEST_RESULTS.md`, user-facing tool documentation such as `MCP_FUNCTIONS.md` (when applicable), and beginner architecture docs such as `docs/ARCHITECTURE.md` (when behavior or request flow changes) are updated on the feature branch before merge.

## 8. PR and merge procedure

1. Open exactly one PR per work item into `devin-main`.
2. The PR body must include:
   - what changed;
   - MCP tools exercised;
   - RCON verification output;
   - evidence paths;
   - pass/fail for every merge-gate criterion.
3. Address review findings on the same feature branch. Commit each substantive fix separately, push the round, and re-run affected gates.
4. After any substantive fix, re-run the applicable verification and the full regression matrix before merge.
5. Squash-merge only when CI/review and all seven gates are green. Delete the remote feature branch. Never merge with a failing gate.
6. If the requested end state is already merged, close the loop without creating a duplicate branch, PR, element, or documentation entry. If it is implemented but not yet verified, reviewed, documented, or merged, resume the existing branch/PR and finish those steps.

## 9. Documentation and shutdown/resume

Before finishing, update and commit documentation on the feature branch:

- `DEVIN_PROGRESS.md`: current phase, completed PRs/SHAs, branch/PR state, evidence paths, environment state, blockers, and prioritized backlog.
- `TEST_RESULTS.md`: append the current phase using the established format, including exact commands, evidence paths, verification outputs, and gate results.
- `MCP_FUNCTIONS.md`: document any new or changed MCP tools/parameters/behavior.
- `docs/ARCHITECTURE.md` and `README.md`: keep setup, request-flow, terminology, tool-count, and verification requirements synchronized when behavior changes.

If interrupted, leave the workspace safe and record enough state in those files for the next invocation to resume exactly. On the next invocation, start again at step 1.
