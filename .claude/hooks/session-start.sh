#!/usr/bin/env bash
# Claude Code SessionStart hook: https://mise.jdx.dev/agents.html#claude-code
set -uo pipefail

mise=$(command -v mise || echo "$HOME/.local/bin/mise")
[[ -x $mise ]] || exit 0
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0

# Every Bash command gets the tools and [env] of mise.toml, following cd.
if [[ -n ${CLAUDE_ENV_FILE:-} ]]; then
    printf 'eval "$(%q hook-env -s bash)"\n' "$mise" >>"$CLAUDE_ENV_FILE"
fi

"$mise" install --quiet >&2 || true

# Tell the agent up front what this machine can't run. Stdout goes into its context.
if ! report=$("$mise" doctor project 2>&1); then
    echo "mise doctor project: some checks fail on this machine."
    grep -v -e '^PASS ' -e '^  Command exited' <<<"$report"
fi
exit 0
