#!/bin/bash
# PreToolUse hook: blocks agent edits under spec/features.

# Exit code 2 blocks the tool call and shows stderr to the agent.
deny() { echo "$1" >&2; exit 2; }

input=$(cat)
path=$(jq -r '.tool_input | .file_path // .notebook_path // empty' <<<"$input") &&
  command=$(jq -r '.tool_input.command // empty' <<<"$input") ||
  deny "Blocked: the spec/features guard could not read the tool input."

# The macOS filesystem is case-insensitive.
shopt -s nocasematch

# Shell commands cannot be reliably split into reads and writes,
# so any command that mentions the folder is blocked.
if [[ $path == "$CLAUDE_PROJECT_DIR"/spec/features/* || $command == *spec/features* ]]; then
  deny "Blocked: spec/features is read-only for agents. Read files with the Read tool; ask the user to make any changes. Do not work around this."
fi
