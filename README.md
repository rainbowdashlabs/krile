# Krile

Krile is a Discord bot to manage publicly provided tags.
Those tags are provided by git repositories, or by repositories edited on Krile's web interface.

Servers can import the repositories they need and make the tags inside them available to their community.

Documentation: https://docs.chojo.dev/krile

- [Importing an existing repository](https://docs.chojo.dev/krile/repositories/add)
- [Setting up a repository](https://docs.chojo.dev/krile/repositories/create)
- [Repositories on Krile](https://docs.chojo.dev/krile/repositories/krile): create and edit tags on the web, take
  proposals from users and move to git at any time
- [Setting up a tag](https://docs.chojo.dev/krile/tags)

## Use it

Invite the [public instance](https://discord.com/oauth2/authorize?client_id=1126568385732419615&scope=bot&permissions=274877959168).

## Run it yourself

You need Docker and a PostgreSQL database. The image is `ghcr.io/rainbowdashlabs/krile`: `latest` is the newest
release, `dev` follows the `main` branch.

[`compose.yml`](compose.yml) starts the bot together with PostgreSQL. The bot reads `config/config.yml` and
`config/log4j2.xml` from the mounted `config` folder. An existing `config/config.json` from an older version is
converted to `config/config.yml` on the first start. Remove `-Dbot.config=config/config.json` or
`BOT_CONFIG=config/config.json` from older start commands first: the bot refuses to start while it is set.

### Update API

Repository owners can request updates over HTTP with a token. The API is off by default; turn it on in
`config/config.yml`:

```yaml
api:
  enabled: true
  host: 0.0.0.0
  port: 8080
  url: https://krile.example.com
```

For the update API, `url` is optional: the public address shown to owners together with their token. Without it,
owners only see the path. The [web interface](#web-interface) needs it. The API uses plain HTTP, so put it behind a
reverse proxy with TLS, which is also the place for rate limiting.
[`compose.yml`](compose.yml) exposes the port inside its network only.

### Web interface

The web interface lets users browse repositories and tags, server administrators manage their servers, repository
owners manage their repositories and bot owners the whole instance. It is a Nuxt app in [`frontend/`](frontend) that
talks to the API above, so the API has to be on.

Logging in goes through Discord. Create an application in the
[Discord developer portal](https://discord.com/developers/applications), add the redirect URI
`https://<your address>/api/v1/auth/discord/callback` under OAuth2, and put its values into `config/config.yml`:

```yaml
api:
  enabled: true
  url: https://krile.example.com
  discord:
    clientSecret: "<client secret>"
    redirectUri: https://krile.example.com/api/v1/auth/discord/callback
  theme:
    defaultTheme: krile
    enabledThemes: []
    allowUserTheme: true
```

Keep the client secret in the deployed config only, never in a repository; `KRILE_OAUTH_SECRET` in the environment
replaces it, as `KRILE_TOKEN` replaces the bot token. `clientId` may stay empty, and the bot's own application id is
used. `url` is the absolute address of the web interface. Without `clientSecret`, `redirectUri` and an absolute `url`
the interface stays public: browsing works, logging in does not. An empty `enabledThemes` offers every theme of the kit.
The user ids in `baseSettings.botOwner` see the administration of the instance. `links` in the config sets the invite,
support, privacy and terms links shown in the footer.

The frontend serves the pages and forwards every `/api` request to the backend set in `NUXT_BACKEND_URL` (default
`http://localhost:8080`). Once the frontend runs, point the reverse proxy at it instead of the API; the backend stays
inside the network, and the update API is reached through the frontend under the same address. The frontend image is
`ghcr.io/rainbowdashlabs/krile-web`, and [`compose.yml`](compose.yml) holds the service for it. Its `latest` tag
exists from the first release after the web image was added; until then `dev` is the newest one.

To run the frontend locally, start the backend as described under [Build](#build) with the API on, then the
frontend with `./toolchain.sh fe-dev`.

## Build

Every build, check and test runs through `toolchain.sh`, from any directory. It runs each command inside the nix
environment of `shell.nix` (Java 25, Gradle and Node), through direnv when this checkout's `.envrc` is approved and
through `nix-shell` otherwise; without either, it uses what is installed, as CI does.

```bash
./toolchain.sh help         # every command, in groups
./toolchain.sh fe           # the commands of one group
./toolchain.sh verify       # every check, backend and frontend
./toolchain.sh be-jar       # the runnable jar, without tests
```

After changing an API route, `./toolchain.sh api-types` writes `src/main/resources/api/openapi.json` and the
frontend types from it.

The runnable jar is `build/libs/krile-<version>-all.jar`. Start it with `java -jar krile-<version>-all.jar`; it
reads `config/config.yml` from the working directory. `BOT_CONFIG_BASE` and `BOT_CONFIG` (or `-Dbot.config.base` and
`-Dbot.config`) change the folder and the file name.

### Local stack with demo data

`./toolchain.sh docker-app` starts Postgres, the backend and the frontend from the working tree, in demo mode. The web
interface is at `http://localhost:3000`, the API at `http://localhost:8080` and the database on host port 5442. A
backend change is picked up with `./toolchain.sh docker-app-restart krile`; the frontend reloads by itself. Ember's dev
stack uses the same frontend port, so run one of the two at a time.

Demo mode needs a real Discord bot and a test server, because login, server lists and admin rights come from Discord:

- **Config:** the first start copies `docker/config/config.example.yml` to `docker/config/config.yml` (gitignored).
  There, set `baseSettings.botGuild` to the test server and add your user id to `baseSettings.botOwner`.
  `demo.guilds` and `demo.owners` default to these; `demo.members` (empty by default) adds further user ids as
  authors, second owners and proposal authors.
- **Secrets:** the bot token and the OAuth client secret never go into the file. Copy `docker/dev.env.example` to
  `docker/dev.env` (gitignored) and point `KRILE_TOKEN` and `KRILE_OAUTH_SECRET` at your 1Password entries;
  `docker-app` resolves them with `op run`. The OAuth client id is read from the bot token.
- **Discord application:** register `http://localhost:3000/api/v1/auth/discord/callback` as an OAuth redirect and
  invite the bot to the test server.
- **From another device:** `./toolchain.sh docker-app-tunnel` starts the same stack behind a Cloudflare quick tunnel
  and prints its address and the redirect to register. The address changes on every start, so the redirect has to be
  added again each time.

Demo mode only starts together with `testMode`, because it deletes everything in the schema except the migration state
and the login sessions. It then seeds:

- the git repositories built from [`src/demo/repositories`](src/demo/repositories) (text, paged, embed and components
  tags, tags in documentation, several commits by several authors, and one repository whose next update fails), as
  described in [the fixture guide](src/demo/README.md);
- the repositories `krile:demo/listed`, `unlisted` and `private` on Krile, with revisions and open, accepted and
  declined proposals;
- the test server's repository list, a report channel and tag views.

The seed is kept across restarts. It is made again when a migration or a fixture changed, or when the demo data is gone.
To reset it on request, log in at `http://localhost:3000` as a bot owner, copy the value of the `krile_session` cookie
and run `KRILE_SESSION=<value> ./toolchain.sh dev-reset`.

For a backend run from the IDE, `./toolchain.sh docker-storage` starts the database alone. Copy
`docker/config/config.yml` to `config/config.yml`, change `host` to `localhost` and `port` to `"5442"` there, and start
the backend from the project root, where the fixtures and migrations are found.

### CI

Every pull request, the merge queue, and pushes to `main`, `renovate/` and `deps/` branches and version tags run the
[Verify](.github/workflows/verify.yml) workflow through the toolchain. It checks the backend (build, formatting, null
use, javadoc, tests), the frontend (lint, type check, build, unit tests and the browser tests against that build) and
both images. On pull requests it also checks that no migration or setup script already on the target branch is
changed, renamed or removed (a commit with `[modify patch]` sets that aside on purpose), and that at most one
migration is added. Its `Verify` check sums all of them up and is required for a merge, together with `docs / verify`
of the [Docs](.github/workflows/docs.yml) workflow. The jobs come from the
[shared workflows](https://github.com/rainbowdashlabs/rainbowdashlabs/blob/master/WORKFLOWS.md) of RainbowDashLabs.

After a green run on `main` or a version tag, the [Docker](.github/workflows/docker.yml) workflow publishes
`ghcr.io/rainbowdashlabs/krile` (the bot) and `ghcr.io/rainbowdashlabs/krile-web` (the web interface) for amd64 and
arm64: each build under its commit hash, `main` as `dev`, a release as `latest`, `vX.Y.Z`, `vX.Y` and `vX`, and a
pre-release such as `v1.3.0-rc.1` only under its own version. Starting the workflow by hand on a branch publishes that
branch under its name.

Pull requests get labels from their branch prefix (`feature/`, `fix/`, `deps/`, `docs/`, `chore/`) and from the areas
they change.

## Licence

[AGPL-3.0-only](LICENSE.md)
