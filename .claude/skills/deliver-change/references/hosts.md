# Team invocation

Use the trusted project-local profile by name and wait for the result before
the next dependent stage.

- **Codex CLI.** In 0.174.0, select the profile through the spawn tool's
  agent type and request a non-forked Reviewer. Check the tools exposed in
  the running client. Subagents inherit the parent's sandbox and approvals.
  [Codex subagents](https://learn.chatgpt.com/docs/agent-configuration/subagents)
- **Claude Code.** Invoke the named profile with the Agent tool. Interactive
  sessions can wait with fork mode disabled (`CLAUDE_CODE_FORK_SUBAGENT=0`).
  Headless sessions can wait directly. The Architect and Reviewer profiles
  exclude file-edit tools. Bash still follows the session's permissions.
  [Claude Code subagents](https://code.claude.com/docs/en/sub-agents)
