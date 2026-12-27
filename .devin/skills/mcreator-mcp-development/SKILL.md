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
   - persistent evidence paths;
   - blockers;
   - prioritized backlog.
2. Read the newest relevant phases in `TEST_RESULTS.md` for verification details.
3. Perform a non-mutating release/baseline resume check before selecting feature work:
   - Read the installed `lib/mcreator.jar` manifest and compare the full version/build with the environment state recorded in `DEVIN_PROGRESS.md`.
   - Keep `gradle.properties` pointed at `../mcreator-current` and build the plugin against the currently pinned validated install. The build injects the installed MCreator major version into `plugin.json` `supportedversions`; do not hard-code that version back into the source file.
   - Do not interrupt an active feature branch/PR merely because a newer MCreator release exists.
   - At safe item boundaries (after merge and before selecting the next feature), check official MCreator GitHub releases through authenticated GitHub CLI/API as described in the controlled-migration rules below. Do not scrape mcreator.net or treat its HTTP 403 as evidence about releases.
   - If the recorded baseline already matches the authoritative latest stable release and evidence shows the release tag was checked, do not repeat the same release check or migration work merely because the skill was invoked again.
4. Resume from that recorded state. Never restart or duplicate completed work.
5. Inspect the current git branch/status before editing. If the requested state already exists and recorded evidence shows that verification, documentation, review, and merge are complete, make no changes and report that; otherwise resume the incomplete gate or PR step.
6. `devin-main` is the long-lived mainline. Never rebase it onto `master`, rewrite it, force-push it, or merge `master` into it unless the user explicitly instructs otherwise.

## 2. Controlled MCreator migration, redundancy, and approval rules

### Authoritative latest-release detection

1. Continue normal feature development on the currently pinned, validated MCreator installation and generator baseline. Do not interrupt an active feature branch/PR merely because a new MCreator release appears.
2. At safe item boundaries, such as after a PR merges and before selecting the next feature item, check official MCreator GitHub releases through authenticated GitHub CLI/API:

   ```bash
   gh api repos/MCreator/MCreator/releases/latest --jq '{tag_name,name,published_at,html_url}'
   ```

3. Treat the GitHub release as authoritative latest-stable. Record the checked tag, published date, URL, installed baseline version, and whether they match in persistent evidence. Check each release tag only once and use persistent documentation/evidence to avoid duplicate migration branches, PRs, installs, or workspaces.
4. Do not treat Cloudflare or mcreator.net HTTP 403 responses as a blocker or as evidence that no newer release exists. If the GitHub release check itself fails, disclose the failure and continue with the most recently verified baseline.
5. Use event-driven release detection at safe item boundaries, not a fixed monthly delay. Do not repeatedly check or report the same release tag when nothing has changed.

### Controlled side-by-side migration testing

When a newer stable release appears:

1. Do not replace, rename, mutate, or delete the currently validated MCreator installation while feature work depends on it.
2. Install or unpack the new release side by side in a separate directory and use isolated migration workspaces.
3. Start migration work only at a clean safe boundary, after the active feature item is merged or otherwise safely paused.
4. Verify the new release with a tiered regression pipeline:
   - plugin compilation/unit tests against the new stable generation environment where applicable;
   - plugin installation/startup and built-in/legacy MCP endpoint smoke tests;
   - the full legacy regression matrix, with exact comparison to the existing baseline where the tool surface is unchanged and transparent classification of intentional upstream surface changes;
   - built-in `mcpext_*` inventory/schema checks;
   - canonical generated-output/JAR validation for representative merged feature types;
   - the reusable audio-regression inventory/matrix for all `mcpext_*` tools;
   - representative synchronized NVIDIA GPU video/audio gameplay proofs for sound-producing and visually important paths.
5. Do not re-record exhaustive five-minute visual proofs for every historical feature on every release. Use the full API/schema matrix plus representative visual/audio gameplay coverage unless a specific feature is affected or its generated output changes.
6. Fix compatibility bugs in focused migration branches/PRs, separate from feature work. Do not mix version-migration fixes into unrelated feature PRs.
7. Keep feature development on the existing validated baseline while migration verification is incomplete, ambiguous, or failing.
8. Use `scripts/install_latest_mcreator.sh` for release installation. Its default behavior is non-mutating with respect to the pinned baseline: it resolves the authoritative GitHub release, installs a version/build-specific side-by-side directory, and leaves an existing `mcreator-current` baseline unchanged. If no baseline exists, it initializes `mcreator-current` once so a clean machine can build. Use `--tag <verified-tag> --set-current` only when the baseline-switch rules below permit that switch; `--set-current` without `--tag` fails closed so a newer upstream release cannot race the verified candidate. `--preserve-plugins` copies only non-bundled, non-extension plugin files when the prior install has a bundled-plugin manifest and fails closed when ownership cannot be distinguished.

### Rule-based autonomous baseline switching

You are authorized to decide when to switch the MCreator baseline without asking first only under all of these objective conditions:

1. The candidate is an official stable, non-prerelease GitHub release.
2. No feature branch/PR is active; the current item is merged or otherwise at a clean safe boundary.
3. The new release has been tested side by side without modifying the existing pinned installation.
4. Plugin build/unit tests, plugin startup, MCP endpoint inventory, full legacy regression matrix, built-in extension schema inventory, canonical generated-output/JAR checks, audio-regression matrix, and representative NVIDIA GPU video/audio gameplay verification all pass.
5. There are no unresolved intentional upstream changes in tool surface, generator behavior, generated output shape, datapack format, or resource semantics.
6. Compatibility fixes, if any, are merged into `devin-main` and reverified.
7. The prior MCreator installation and workspaces remain intact for rollback.

If all conditions pass and the release is a low-risk build/patch update within the same broad MCreator feature line, switch the baseline autonomously at that safe boundary, update persistent documentation/evidence, run a final post-switch smoke test, and report the switch afterward. If the post-switch smoke test fails, immediately restore the prior baseline and report the rollback.

If the release is a major/feature-line upgrade, changes generator versions or formats, drops/renames tools or element types, introduces intentional generated-output differences, or produces any ambiguous/flaky verification result, do not decide unilaterally: prepare the migration evidence and request approval under the approval workflow below. If uncertain whether a release is low-risk, treat it as requiring approval.

Do not switch merely because a release is newer. Staying on an older validated baseline is acceptable when verification is incomplete, ambiguous, or failing. Never mutate or delete the previous working installation as part of the switch.

### Upstream MCP capability/redundancy audit

During every MCreator version-migration check, audit upstream MCP capability growth. Compare the new release's built-in MCP `tools/list` names, schemas, descriptions, and—where necessary—upstream implementation/source changes against both `docs/MCP_TOOL_DISPOSITION.md` and the current `mcpext_*` catalog. Classify overlap for each relevant tool as exact duplicate, generic low-level overlap, partial overlap, or no overlap.

Do not treat an `mcpext_*` helper as redundant merely because upstream has generic raw element creation such as schema inspection plus element add/patch. Treat it as redundant only when upstream provides equivalent or superior typed validation, canonical generation behavior, generator-specific correctness, rollback/composition semantics, and error behavior. Persist the upstream-tool inventory and redundancy matrix as migration evidence.

### Automatic soft deprecation and controlled hard removal

Automatic deprecation means marking the tool deprecated in schemas/descriptions/docs, updating the tool-disposition/redundancy matrix, stopping new internal use of the helper, and recommending the upstream replacement. It does not mean deleting or unregistering the tool.

Automatically deprecate only when all of these are true:

1. The replacement exists in an official stable upstream MCreator release, not a prerelease.
2. The upstream capability is an equivalent or superior typed interface, not merely generic raw element creation.
3. It provides equivalent validation, canonical generation behavior, generator-specific handling, rollback/composition semantics, and error behavior.
4. Representative positive and negative probes pass against the upstream replacement.
5. The migration report identifies no user-facing feature loss.
6. The compatibility workspace and regression matrix remain green.
7. No active feature PR depends on changing that helper in the same round.

Document the exact replacement mapping and evidence. Keep the deprecated `mcpext_*` tool registered and functional for at least one full migration cycle unless the user explicitly approves immediate removal. After one full stable migration cycle with no reported regressions, hard removal may be proposed in a focused PR; do not mix removal into unrelated feature or migration work. If deprecation causes a regression, immediately restore normal documentation/registration behavior and report the rollback.

### Approval-aware independent work

When an action requires user approval, first classify whether continuing other work is safe. If the approval blocks the current line of work, pause that dependent line immediately at a safe checkpoint. Independent work may continue only when all of these are true:

1. it does not depend on the pending decision;
2. either approval outcome would leave the work useful;
3. continuing will not make rollback harder or increase the risk awaiting approval;
4. it does not mutate the same installation, workspace baseline, tool surface, repository settings, or feature area under approval;
5. the approval is not about whether that work should exist at all.

If those conditions are not met, pause all work safely and wait.

Because interactive approval cards block the Devin session, use this two-stage workflow when safe independent work remains: send a concise non-blocking notice that approval will be required, continue only safe independent work, and present the actual interactive approval card when no safe independent work remains, when continuing would become unsafe, or when the user asks to pause. If no safe independent work remains, or the decision is urgent/destructive/high-risk, present the interactive approval card immediately and wait.

Never stop halfway through a mutation. Before pausing or asking, complete or roll back any in-progress plugin/workspace/installation change, finish or safely stop captures/servers, commit or preserve branch state as appropriate, and persist evidence. Long non-mutating verification already in progress may finish when its results are needed for the approval decision.

Every approval request must state exactly what will change, why approval is required, the evidence, risks, rollback plan, and available options. Do not treat silence, elapsed time, or an old unanswered card as approval.

When told to pause for the night, first reach a safe checkpoint, then scan every pending approval item. Revalidate evidence, branch/PR revision, release version, workspace state, and risk profile. Present a concise fresh interactive approval digest/card for each still-current item, correct stale items with minimum necessary evidence, close irrelevant items briefly, or state that no approvals are pending. Then stop work and wait.

When told to resume after a pause, perform the pending-approval scan again before selecting or continuing autonomous work. Apply answered approvals only after confirming they are still current. Present fresh interactive cards for unanswered current approvals before dependent work continues. If unanswered approvals remain but safe independent work exists, continue only under the rules above; do not continue dependent work or start work invalidated by either approval outcome.

### Reporting and evidence

Do not ask periodically when no action is needed. Report release checks, migration results, automatic baseline switches, deprecations, rollbacks, approval requests, and cases requiring human approval concisely, with persistent evidence paths. Keep all final migration, redundancy, approval, regression, GPU/audio, and rollback evidence outside `/tmp` in persistent evidence directories such as `~/devin-evidence/`.

## 3. Idempotency requirements

Repeated invocation must be safe. Before creating or modifying anything, detect existing:

- feature branches and open/merged PRs;
- MCreator workspaces and generated mod elements;
- imported models, textures, animations, structures, and procedures;
- evidence videos/screenshots and matrix outputs;
- progress/test documentation entries.

Resume or reuse existing state where appropriate. Avoid duplicate PRs, branches, elements, workspaces, evidence scenarios, and work items. If the requested state already exists, all required evidence is present, and the PR/merge loop is complete, make no changes; if implementation exists but gates or review are incomplete, continue that existing branch/PR instead of restarting.

## 4. Evidence persistence

1. `/tmp` is only for scratch or intermediate files that do not need to survive VM sleep/restart.
2. Final evidence referenced by PRs, `DEVIN_PROGRESS.md`, or `TEST_RESULTS.md` must be written directly to, or copied before completion into, a persistent location such as the verification workspace's `run/logs/evidence/` directory or `~/devin-evidence/<phase-or-pr>/`.
3. Persistent evidence must include, when applicable: final regression-matrix JSON, exact matrix comparison output, matrix baselines, positive/negative/collision/cross-generator probe results, canonical/generated/JAR inspection outputs, workspace build logs, diagnostics output, plugin install hashes, MCreator launch logs, screenshots, videos, and video-capture logs.
4. Matrix baselines must be stored persistently so future VM restarts do not prevent exact per-tool regression comparisons. If an older baseline is unavailable, regenerate a new baseline when possible and transparently document any unavailable exact-comparison baseline.
5. PR bodies, `DEVIN_PROGRESS.md`, and `TEST_RESULTS.md` must reference persistent evidence paths rather than `/tmp` paths. `/tmp` may appear only when describing transient scratch commands, not as final evidence.
6. Before reporting completion or merging, verify that every final evidence path referenced in the documentation still exists in a persistent location. If evidence was lost because it only existed in `/tmp`, disclose that caveat or regenerate the evidence.
7. Do not commit videos or large binary evidence files to git; keep them as local persistent evidence and reference their paths.

## 5. Select and isolate one work item

1. Pick one backlog item or implement the user's specific requested item.
2. Check for an existing branch/PR and workspace artifacts for that item first. Reuse or resume them instead of creating duplicates.
3. Create one feature branch off current `origin/devin-main` for that item.
4. Keep changes focused. Avoid committing unrelated or generated local artifacts.
5. Do not commit secrets, API tokens, videos, or large binary evidence files.

## 6. Implementation rules

- Develop the MCP plugin and validate it through MCreator workspaces and in-game Minecraft runs.
- Prefer general-purpose fixes over scenario-specific hacks.
- Use RCON/server-side verification as the reliable pass/fail signal. GPU screenshots/video are visual proof, not the primary automation oracle.
- Keep display handling behind `MCP_DISPLAY` or existing display helpers so non-Linux ports remain isolated.
- Direct workspace Gradle commands must use `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` unless the environment state in `DEVIN_PROGRESS.md` says otherwise.

## 7. Execution loop

For each iteration:

1. Build the plugin with `./gradlew jar`.
2. Install the resulting plugin ZIP into the local MCreator plugins directory.
3. Restart MCreator on the GPU display and verify MCP is responsive on `:5175` and, when applicable, through the launcher on `:5176`.
4. Exercise the changed capability end-to-end through MCP tools.
5. Regenerate/build the target mod workspace.
6. Start the Minecraft server and verify behavior with RCON commands such as summon/place/inspect.
7. If the scenario launches a client, record at least 5 minutes of video (use `captureSeconds` of 300 or more where supported) and capture corroborating screenshots. Copy final videos, screenshots, logs, probe outputs, matrices, comparisons, hashes, diagnostics, and inspection outputs into the persistent evidence location before relying on them as final evidence.
8. Inspect failures and fix them on the same feature branch. Do not open a replacement PR for the same work item.

## 8. GPU visual verification requirements

- Use the real NVIDIA Xorg display, normally `:0`, through the existing display helper.
- Never use Xvfb, llvmpipe, or Wayland for Minecraft rendering verification.
- Every client-launching verification must produce an MP4 at 1920x1080 and 60 fps, at least 5 minutes long after the deterministic capture warmup, plus at least one corroborating screenshot.
- The video is passing only when it visibly shows the expected content rendering smoothly: correct entity/model/texture, animations playing, particles/procedures firing, or other expected visible feature.
- A black, frozen, obscured, or wrong-content video is a failure to diagnose, not a pass.
- Use the smoothness-aware realtime capture path: the dedicated NvFBC helper pipeline on NVIDIA Xorg displays (NV12 frames grabbed at fixed cadence by a realtime standalone JVM, honest CFR output timestamps backed by fail-closed pump statistics counting driver-level missed display frames) or the x11grab passthrough-timestamp fallback, adequate input queues, probed NVENC or deterministic zero-latency software fallback, best-effort capture priority, exact ffmpeg duplicate/drop/queue statistics, 1080p60 media-shape validation, full-video timestamp/gap/burst validation, and every-frame central-crop visual-motion validation across the entire proof. Decode validation frames with explicit passthrough timing so ffmpeg cannot synthesize frames absent from the saved artifact. Material capture duplication, dropped input, sustained frozen runs, unavailable metrics, or concentrated timing irregularities are failures; do not silently pad or duplicate frames into nominal 60 fps evidence.
- When recorded `verifyInWorld` proofs use post-join commands, those commands must execute just after the trimmed warmup boundary so short-lived effects are visible in the deliverable proof rather than discarded with warmup.

## 9. Merge gates — all seven must pass

Do not merge unless every gate passes:

1. **BUILD**: `./gradlew jar` completes with zero errors and zero new warnings relative to the `devin-main` baseline.
2. **PLUGIN LOAD**: MCreator starts on the GPU display with the built plugin installed; `tools/list` responds on `:5175` (and `:5176` through the launcher when applicable); no plugin exceptions appear in the MCreator log.
3. **REGRESSION**: run the full `scripts/mcp_test.py matrix` suite. Every scenario that passed on `devin-main` must still pass; compare exact per-tool statuses against the persistent baseline when one exists, and store the new matrix/baseline persistently for future comparisons.
4. **FEATURE VERIFICATION**: changed capability is exercised end-to-end in-game; mod builds to a JAR; server starts; RCON returns expected results; `generateTestReport` reports no errors.
5. **VISUAL PROOF**: 1080p60 GPU video at least 5 minutes long and screenshots corroborate the expected visible result, unless the change is strictly non-visual and the PR explains why prior visual evidence is sufficient.
6. **DIAGNOSTICS CLEAN**: `diagnoseBuildErrors` reports no errors; server logs contain no new mod/plugin exceptions or stack traces. Headless OpenAL audio errors are environmental and exempt only for non-audio proofs; they are failures or blockers when sound is the behavior under test.
7. **DOCS**: `DEVIN_PROGRESS.md`, `TEST_RESULTS.md`, user-facing tool documentation such as `MCP_FUNCTIONS.md` (when applicable), and beginner architecture docs such as `docs/ARCHITECTURE.md` (when behavior or request flow changes) are updated on the feature branch before merge.

For any new or changed sound-producing feature (custom `.ogg` import/generation, vanilla/custom sound references, or gameplay/procedure-triggered sounds), run the reusable audio regression harness before merge:

```bash
python3 scripts/audio_regression.py --dynamic --duration 315
```

Require static sound-wiring checks, vanilla-control audio, synchronized 1080p60 GPU video plus PulseAudio monitor audio, non-silent trigger windows, frequency matches where practical, and a persistent `~/devin-evidence/audio-regression/audio-regression-matrix.json` covering every `mcpext_*` tool. Do not merge sound-producing work with missing, silent, OpenAL-erroring, or unexplained blocked audio proof.

## 10. PR and merge procedure

1. Open exactly one PR per work item into `devin-main`.
2. The PR body must include:
   - what changed;
   - MCP tools exercised;
   - RCON verification output;
   - persistent evidence paths;
   - pass/fail for every merge-gate criterion.
3. Address review findings on the same feature branch. Commit each substantive fix separately, push the round, and re-run affected gates.
4. After any substantive fix, re-run the applicable verification and the full regression matrix before merge.
5. Squash-merge only when CI/review and all seven gates are green. Delete the remote feature branch. Never merge with a failing gate.
6. If the requested end state is already merged, close the loop without creating a duplicate branch, PR, element, or documentation entry. If it is implemented but not yet verified, reviewed, documented, or merged, resume the existing branch/PR and finish those steps.

## 11. Autonomous continuation

1. Finishing and merging one migration/feature PR does not end the overall development program. After merge, perform the pending-approval scan and the safe-boundary authenticated GitHub release check when due, then inspect `DEVIN_PROGRESS.md` and the prioritized backlog and select the next appropriate migration or gameplay-visible improvement item autonomously.
2. Before starting the next item, reuse the normal idempotency checks: inspect existing branches, PRs, workspaces, artifacts, evidence, and documentation; never duplicate an existing branch, PR, workspace element, or completed work item.
3. Work on only one focused feature/migration item at a time, using exactly one feature branch and one PR into `devin-main` for that item.
4. Continue across successive items until the backlog is exhausted, the user stops or redirects the work, a hard blocker is reached, or a genuinely major design/product decision requires user input. Do not stop merely because the previous PR merged.
5. Do not start items already known to be blocked by external permissions, such as repository rename/default-branch changes blocked by GitHub HTTP 403, unless the user explicitly reauthorizes or unblocks them.
6. When selecting a new item autonomously, briefly report which item was selected and why, then proceed without waiting unless the item involves a major design decision or contradicts prior user instructions.

## 12. Documentation and shutdown/resume

Before finishing, update and commit documentation on the feature branch:

- `DEVIN_PROGRESS.md`: current phase, completed PRs/SHAs, branch/PR state, persistent evidence paths, environment state, blockers, and prioritized backlog.
- `TEST_RESULTS.md`: append the current phase using the established format, including exact commands, persistent evidence paths, verification outputs, and gate results. Before completion or merge, verify that every referenced final evidence path exists in a persistent location.
- `MCP_FUNCTIONS.md`: document any new or changed MCP tools/parameters/behavior.
- `docs/ARCHITECTURE.md` and `README.md`: keep setup, request-flow, terminology, tool-count, and verification requirements synchronized when behavior changes.

If interrupted, leave the workspace safe and record enough state in those files for the next invocation to resume exactly. On the next invocation, start again at step 1.
