# Running delivery with fewer interruptions

Install the skill directories the session needs. The verifier in this collection
is named `verify-change`. Check the session's skill list for its advertised name
and location. The portable format defines a skill package and on-demand resources.
Invocation and permissions depend on the host. [Agent Skills specification](https://agentskills.io/specification)

## Codex CLI and IDE

- In the CLI or IDE composer, a user can select `$deliver-change` or
  `$verify-change` explicitly. Codex also selects relevant available skills. A
  mention written inside a skill body is prose. At verification time, use a
  supported invocation facility if offered, or read the selected verifier's
  trusted instructions in context when its policy permits implicit use.
  [Codex skills](https://learn.chatgpt.com/docs/build-skills)
- Use the existing plan facility for work that needs continuity. The CLI's
  `/plan` is available when the user wants a separate planning interaction.
  For end-to-end work, an in-context specification and a single batch of questions
  can avoid a plan-to-implementation transition. Use the structured question tool
  when the client exposes it, or ask in chat. Workspace edits and shell commands
  can implement and test the change in the same session.
  [CLI commands](https://learn.chatgpt.com/docs/developer-commands?surface=cli) ·
  [App-server questions](https://learn.chatgpt.com/docs/app-server#toolrequestuserinput) ·
  [Codex CLI](https://learn.chatgpt.com/docs/codex/cli)
- An operator can start the CLI with
  `codex --sandbox workspace-write --ask-for-approval on-request`. Routine edits
  and checks can run inside the workspace. Network access, protected paths and
  actions outside the sandbox remain subject to runtime policy. Inspect the
  effective permissions if a build needs an external cache or service.
  [Approvals and sandboxing](https://learn.chatgpt.com/docs/agent-approvals-security)

## Claude Code

- A user can start with `/deliver-change`. After implementation, Claude can call
  the `Skill` tool with the verifier's advertised name, normally `verify-change`.
  Supply the criteria and prior evidence in context or as arguments. Terminal
  slash-command stacking loads skills together. The Agent SDK and `claude -p`
  expand only the first leading skill, so stacking is unsuitable for a staged
  handoff. Honor disabled or user-only invocation.
  [Skills and invocation](https://code.claude.com/docs/en/skills)
- `AskUserQuestion` can collect choices in one interaction. Use `Read`, `Edit`
  and `Bash` for the implementation and project checks. If the user selected
  plan mode, follow its exit and approval flow before editing.
  [Built-in tools](https://code.claude.com/docs/en/tools-reference)
- For a trusted workspace the operator can select `--permission-mode acceptEdits`
  to reduce edit prompts. Use `/permissions` to inspect narrowly scoped command
  rules, such as one project's test command. Filesystem and network isolation for
  shell commands are configured separately through sandboxing. Retain the
  organization's restrictions and the normal approval path for exceptions.
  [Permissions](https://code.claude.com/docs/en/permissions) ·
  [Sandboxing](https://code.claude.com/docs/en/sandboxing)
