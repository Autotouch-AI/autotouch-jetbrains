# Autotouch AI for JetBrains IDEs

[Autotouch](https://www.autotouch.ai) is the AI-first sales engagement platform that brings all the right outbound context into one place for growing sales teams. Account research, buying signals, verified emails and mobiles, multichannel sequences, a parallel dialer, and CRM history live together so AI agents and reps work from the full picture, whether you automate outreach or have reps review and approve drafts.

This official JetBrains Marketplace plugin connects **IntelliJ IDEA, PyCharm, WebStorm, GoLand, Rider, PhpStorm, CLion, RubyMine, and DataGrip** (IntelliJ Platform `2024.2+`) to your Autotouch workspace through the Autotouch REST API.

## Features

- **Autotouch AI Tool Window**: Search leads (`POST /leads/query`) and companies (`POST /companies/query`), inspect formatted JSON records, and create leads (`POST /leads/`) or companies (`POST /companies/`) directly from your IDE.
- **Secure Credential Storage**: Stores your scoped Developer API Key (`stk_...`) in JetBrains `PasswordSafe` — never written to project files or plain-text XML settings.
- **Built-in Connection Check**: Verify credentials and inspect granted API key scopes via `GET /auth/check` from Settings or the Tools menu.
- **Quick Actions**: Access `Check Autotouch Connection`, `Search Autotouch Leads`, `Search Autotouch Companies`, and `Open Autotouch Docs` from **Tools | Autotouch AI** or **Search Everywhere** (`Shift+Shift`).
- **Universal JetBrains Compatibility**: Depends only on `com.intellij.modules.platform` (`sinceBuild = 242`) with zero external runtime dependencies beyond JDK 21.

## Setup

1. Generate a scoped Developer API Key (`stk_...`) in Autotouch Settings (see the [API Quickstart](https://www.autotouch.ai/docs/api/quickstart)).
   - Recommended scopes: `leads:read`, `companies:read` (add `leads:write` and `companies:write` to create records from Quick Create).
2. In your JetBrains IDE, open **Settings / Preferences | Tools | Autotouch AI**.
3. Paste your Developer API Key and confirm the API Base URL (default: `https://app.autotouch.ai/api`).
4. Click **Test Connection** to verify your credentials against `GET /auth/check`, then click **OK**.
5. Open the **Autotouch AI** tool window on the right sidebar, or use **Tools | Autotouch AI**.

### Using Autotouch with AI Coding Agents (MCP)

If you use an MCP-compatible coding assistant alongside your JetBrains IDE, Autotouch also provides a hosted Streamable HTTP MCP server with OAuth sign-in:

- **MCP Server URL:** `https://app.autotouch.ai/api/connected-apps/mcp`
- **Setup Guide:** [Connect ChatGPT, Claude & MCP Clients](https://www.autotouch.ai/docs/api/connect-chatgpt-claude)

## Actions

| Action | Description |
| --- | --- |
| `Check Autotouch Connection` | Verify your Developer API Key and display workspace and granted scopes (`GET /auth/check`). |
| `Search Autotouch Leads` | Prompt for a query and search leads in the Autotouch AI tool window (`POST /leads/query`). |
| `Search Autotouch Companies` | Prompt for a query and search companies in the Autotouch AI tool window (`POST /companies/query`). |
| `Open Autotouch Docs` | Open the Autotouch Developer API Quickstart in your browser. |

## REST API Contract

| Operation | Method & Path |
| --- | --- |
| Verify API key & scopes | `GET /auth/check` |
| Search & paginate leads | `POST /leads/query` |
| Search & paginate companies | `POST /companies/query` |
| Create a lead | `POST /leads/` |
| Create a company | `POST /companies/` |

All requests authenticate with `Authorization: Bearer <apiKey>` against `https://app.autotouch.ai/api` (or your configured Base URL).

## Development & Verification

Requires **JDK 21**.

```bash
# Run unit tests
./gradlew test

# Build the JetBrains Marketplace plugin archive
./gradlew buildPlugin

# Validate plugin.xml, icons, and archive structure
./gradlew verifyPluginStructure

# Run JetBrains Plugin Verifier against IntelliJ Platform 2024.2
./gradlew verifyPlugin
```

The built plugin `.zip` archive is written to `build/distributions/autotouch-jetbrains-0.1.0.zip` and can be installed locally via **Settings | Plugins | Gear icon | Install Plugin from Disk...**.

## Links & Documentation

- [Autotouch AI](https://www.autotouch.ai) — AI-first sales engagement platform
- [API Quickstart](https://www.autotouch.ai/docs/api/quickstart) — Developer API keys, scopes, and endpoints
- [Connect via MCP](https://www.autotouch.ai/docs/api/connect-chatgpt-claude) — OAuth MCP server setup
- [CLI Documentation](https://www.autotouch.ai/docs/api/cli) — `pipx install autotouch-cli`
- [Integrations](https://www.autotouch.ai/integrations) — Attio, HubSpot, Salesforce, CLI, MCP, and developer tools

## License

[MIT](LICENSE)
