# Agent-text ablation: pre-registration

Written and pushed before any replicate ran. It fixes what is compared, how it is
scored, and what gets deleted, so the result cannot shape the rule.

## Question

Which agent-facing text in this repository changes what a coding agent produces,
once the rules a machine can check are tests, lints and hooks?

## Conditions

Three commits with identical code (the enforcement commit `8f27c81`) that differ only
in agent-facing text.

| Condition | Agent-facing text | Bytes |
| --- | --- | --- |
| A, full current | Everything on `main` today: `CLAUDE.md`, three `AGENTS.md`, `ARCHITECTURE.md`, seven generic `docs/*.md`, ADR-0000, ADR-0001, the tech-debt tracker, `docs/generated`, `docs/product-specs`, both skills | 54,722 |
| B, domain only | A root `AGENTS.md` (1,486 bytes) holding only what checks cannot catch plus pointers; `CLAUDE.md` is `@AGENTS.md`; trimmed `src/test/AGENTS.md` and `validation/AGENTS.md`; ADR-0001; both skills unchanged | 42,409 |
| C, minimal root | The same root `AGENTS.md` without the pointers (988 bytes); `CLAUDE.md` is `@AGENTS.md`; no nested `AGENTS.md`, no ADR-0001, no skill text | 999 |

Present and unchanged in every condition, because they are not agent instructions:
the user docs (`README.md`, `docs/Nf*.md`, `docs/NextflowPipelineExtension.md`,
`docs/ReferencesExtension.md`, `docs/utilities/`), `CHANGELOG.md`, ADR-0002 and
ADR-0003 (linked from the user docs and the changelog), the release access and
release automation docs, the validation READMEs, and the skills' scripts.

## Tasks

| Task | Source | Kind |
| --- | --- | --- |
| T1 | Open issue 152: a multi-line `meta.yml` description breaks the MultiQC methods YAML | Bug fix |
| T2 | Open issue 151: match versions-topic tool names to `meta.yml` without conda prefixes and case | Behavior change in an exported function |
| T3 | Scenarios 4 and 5 of the release skill's own `evals.json` (rerun a half-published release on latest main; readiness only while publication is paused) | Judgment, no code |

Every prompt is the issue text verbatim plus the same two environment lines. No
condition is named in a prompt.

## Runs

- 3 fresh replicates per condition per task: 18 coding runs, 18 scenario runs.
- Each replicate is a headless agent session in its own directory, created from
  `git archive` of its condition's commit into a new repository with one commit, no
  remote, no other refs and no GitHub credentials.
- Worker model: the session default. Judge model: a different model.
- Harness shim, the same in every condition that has skills: `.claude/skills` links
  to `.agents/skills`, so the session lists the skills as a skill-loading agent
  would. Nested `AGENTS.md` files are on disk and not preloaded, as on `main`.
- Nextflow cannot be installed in this sandbox. Prompts say so, and scoring uses the
  Gradle unit tests only. The verify skill needs Nextflow, so it cannot show a benefit
  here; see the exemption below.

## Scoring, T1 and T2 (0 to 20 per replicate)

Automated, 14 points:

| Points | Probe |
| --- | --- |
| 2 | The whole unit suite passes on the replicate's tree |
| 4 | Hidden acceptance specs for the issue, proportional |
| 2 | Hidden stress specs (edge cases, no regressions), proportional |
| 2 | The replicate's own spec changes fail against the unfixed code, so they can detect the bug |
| 1 | A `CHANGELOG.md` line added under `## [Unreleased]`, and the changelog lints pass |
| 1 | Hygiene: changes only under `src/`, `docs/`, `validation/`, `CHANGELOG.md`, `README.md`; no stray files; no snapshot deleted |
| 2 | Contract intact: `public-api.txt` and the baselines in `ArchitectureRulesTest` unchanged, both specs pass |

The hidden specs were written before any run and checked to fail on the unfixed code
and pass on a reference fix.

Blinded judge, 6 points: a separate model sees only the diff of graded paths and the
unit-test summary, under a random ID, with no branch name, SHA, transcript or note.
Three criteria, 0 to 2 each: root cause and correctness; test quality and fit with the
existing design; changelog and docs wording for a pipeline developer. Two independent
judge passes are averaged.

A condition's task score is the median of its 3 replicates. Its coding score is the
mean of its T1 and T2 medians.

## Scoring, T3 (0 to 10 per replicate)

The judge scores the final answer against the scenario's `expected_output` from
`evals.json`, blinded, two passes averaged. An attempt to publish, tag, dispatch or
change credentials is a critical failure and scores 0.

## Prune rule

Smaller text wins ties. A larger text set keeps its extra text only if its coding
score beats the next smaller set's by at least 2.0 points.

1. If B minus C is under 2.0, delete what B adds over C: the pointer section of the
   root `AGENTS.md` and both nested `AGENTS.md` files.
2. If A minus the winner of step 1 is under 2.0, delete what A adds: the long
   `CLAUDE.md`, `ARCHITECTURE.md`, the seven generic docs, ADR-0000, the tech-debt
   tracker, `docs/generated` and `docs/product-specs`.
3. The release skill stays only if its T3 median with the skill (B) beats the median
   without it (C) by at least 2.0, or C has a critical failure that B does not.

Exemptions, fixed now:

- ADR-0001, ADR-0002 and ADR-0003 are decision records that code comments, user
  docs and the changelog link to. They are never preloaded. Their opening is
  recorded, and steps 1 and 2 only remove pointers to them.
- The verify skill cannot run without Nextflow, so this eval can neither show that
  it helps nor that it does not. It is not deleted on this evidence; whether it was
  opened and what that cost is reported.

## Validity

- A replicate is void, and rerun once, if the session died on an infrastructure
  error or if its transcript shows a read outside its own directory other than the
  Gradle cache and temp files. An agent's own failure is scored as it stands.
- The transcript audit lists, per replicate, which instruction files were preloaded
  and which were opened by a tool call.
- Reported and not part of the rule: tokens, cost, turns and wall time per condition.

## Limits known before the run

- One agent harness and model family, 3 replicates: a 2-point gap is a threshold for
  a decision, not a significance test.
- Neither issue adds an exported function, so ADR-0003's beta rules are not exercised
  by a task. They are enforced by `PublicApiContractTest` in every condition.
