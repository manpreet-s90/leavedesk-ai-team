# Tooling

This project uses two external integrations. Neither stores credentials in this repository.

## Jira

- Tool: the official Atlassian Rovo MCP server.
- Configured in `opencode.json` under `mcp.atlassian`.
- Endpoint: `https://mcp.atlassian.com/v2/mcp`.
- Site: `your-site.atlassian.net`.
- Jira project key: SCRUM.
- Sign-in happens through OAuth in the browser; no token or password is stored in the repo.

## GitHub

- Tool: the `gh` command line, already signed in on this machine.
- Configuration is local to the machine (keyring-backed login), not in this repo.
- No repository GitHub settings were changed.

## Secrets

- No tokens, passwords, or other secrets are stored in the repository.
