#!/usr/bin/env bash
#
# Common build and verification commands for this repository.
#
# Every command runs from the repository root or the frontend, whatever the caller's working directory,
# and inside the nix environment of shell.nix, so the JDK and Node are the versions it pins.
#
# Usage: ./toolchain.sh <command> [args...]
#        ./toolchain.sh <group> <command> [args...]
#        ./toolchain.sh help

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
FRONTEND="$ROOT/frontend"

# Runs a command in the nix environment: through direnv when this checkout's .envrc is approved,
# otherwise through nix-shell, and directly where neither is installed, as on CI.
run() {
    if command -v direnv >/dev/null 2>&1 && direnv exec "$ROOT" true >/dev/null 2>&1; then
        direnv exec "$ROOT" "$@"
    elif command -v nix-shell >/dev/null 2>&1; then
        nix-shell "$ROOT/shell.nix" --run "$(printf '%q ' "$@")"
    else
        "$@"
    fi
}

# Runs a command from the repository root.
be() {
    cd "$ROOT"
    run "$@"
}

# Runs a command from the frontend.
fe() {
    cd "$FRONTEND"
    run "$@"
}

# Runs docker compose on the dev stack and creates the stack's config from its example on the first start.
dev_compose() {
    cd "$ROOT/docker"
    [ -f config/config.yml ] || cp config/config.example.yml config/config.yml
    docker compose -f compose.dev.yaml "$@"
}

# Starts the dev stack with the secrets of docker/dev.env resolved by 1Password when that file exists.
dev_up() {
    cd "$ROOT/docker"
    if [ ! -f dev.env ]; then
        dev_compose "$@"
    elif command -v op >/dev/null 2>&1; then
        [ -f config/config.yml ] || cp config/config.example.yml config/config.yml
        op run --env-file dev.env -- docker compose -f compose.dev.yaml "$@"
    else
        echo "docker/dev.env holds 1Password references, but the 1Password CLI (op) is not installed." >&2
        exit 1
    fi
}

# Starts the dev stack behind a Cloudflare quick tunnel and prints the address and the Discord redirect.
tunnel_up() {
    dev_compose --profile tunnel up -d --force-recreate tunnel
    local url="" waited=0
    while [ -z "$url" ] && [ "$waited" -lt 60 ]; do
        sleep 2
        waited=$((waited + 2))
        url=$(docker logs krile_dev_tunnel 2>&1 | grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' | tail -n 1 || true)
    done
    if [ -z "$url" ]; then
        echo "The tunnel shows no address after 60 seconds; see docker logs krile_dev_tunnel." >&2
        exit 1
    fi
    export KRILE_URL="$url" KRILE_REDIRECT_URI="$url/api/v1/auth/discord/callback"
    dev_up --profile full up -d --build "$@"
    echo "The web interface is at $KRILE_URL."
    echo "Add $KRILE_REDIRECT_URI as a redirect of the Discord application (OAuth2) before logging in."
}

usage() {
    cat <<'EOF'
Usage: ./toolchain.sh <command> [args...]
       ./toolchain.sh <group> <command> [args...]

The first hyphen of a name also reads as a space, so `fe test` and `fe-test` are the same command.
`./toolchain.sh fe` lists what is in a group.

All
  verify                Every check: be-verify, then fe-verify and fe-e2e
  api-types             be-api-spec, then fe-api-types: after changing an API route
  format                Apply the Java formatting

Backend
  be-verify             Formatting check, the null check, compile, every test and the javadoc
  be-build              Compile, test and package, without the formatting check and the null check
  be-compile            Compile main and test sources
  be-test [args]        Every test; arguments reach Gradle
  be-test1 <pattern>    One test class or method, e.g. `be-test1 '*TagParserTest*'`
  be-spotless           Apply the Java formatting
  be-spotless-check     Check the Java formatting, as CI does
  be-spotbugs           Check null use in the main classes; findings in build/reports/spotbugs
  be-javadoc            Build the javadoc
  be-jar                Build the runnable jar into build/libs, without tests
  be-api-spec           Rewrite src/main/resources/api/openapi.json from the route annotations
  be-wrapper <version>  Move the Gradle wrapper to a version

Frontend
  fe-verify             Type check, the linters, the unit tests and the production build
  fe-install            npm install: matches node_modules and the lock file to package.json
  fe-install-clean      npm ci: installs exactly what the lock file holds, as CI does
  fe-prepare            Write .nuxt, which the type check and the tests need
  fe-dev                Dev server; the backend has to run with the API on
  fe-build              Production build into .output
  fe-preview            Serve the last build
  fe-typecheck          vue-tsc over the frontend
  fe-lint [args]        The kit's linters; arguments reach them
  fe-api-types          Rewrite the frontend's API types from the committed API description

Frontend tests
  fe-test [args]        Unit and component tests (vitest run)
  fe-test1 <pattern>    One test file or name pattern, e.g. `fe-test1 tagFile`
  fe-test-watch         vitest in watch mode
  fe-e2e [args]         Build, then run the browser tests against that build and the stub backend
  fe-e2e1 <file> [args] One browser test file against a fresh build, e.g. `fe-e2e1 editor`
  fe-e2e-run [args]     The browser tests against the last build, as CI runs them on the build it kept
  fe-e2e-install [args] Download the Playwright chromium binary, outside the nix shell, as on CI;
                        add --with-deps where the system libraries are missing
  fe-e2e-list           List every browser test without running anything
  fe-e2e-report         Open the last browser test report, from e2e/report

Docker
  docker-image [args]   Build the backend image, as CI does
  docker-web [args]     Build the frontend image, as CI does
  docker-storage        Start the dev database alone, for a backend run from the IDE
  docker-storage-down   Stop it again; arguments reach `compose down`, e.g. -v
  docker-app            Start database, backend and frontend from the working tree, detached, with
                        demo data; the frontend takes port 3000, the API 8080. Fills
                        docker/config/config.yml from its example on the first start
  docker-app-tunnel     Like docker-app, reachable through a Cloudflare quick tunnel at a new
                        trycloudflare.com address each start; shows the redirect to register
  docker-app-down       Stop the stack; the data survives, add -v to throw it away
  docker-app-restart    Restart the containers, which is how a backend change is picked up;
                        arguments name the services, e.g. `docker-app-restart krile`
  docker-app-logs       Follow what the containers print
  dev-reset             Delete the demo data and seed it again; needs KRILE_SESSION, the value of the
                        krile_session cookie of a bot owner logged in at http://localhost:3000;
                        KRILE_URL sets another address
EOF
}

group_usage() {
    usage | awk -v group="$1" '
        /^[A-Z]/ { header = $0; shown = 0; next }
        $1 ~ "^" group "(-|$)" { if (!shown) { print header; shown = 1 } print }
    '
}

cmd="${1:-help}"
shift || true

case "$cmd" in
    be | fe | docker)
        if [ $# -eq 0 ]; then
            group_usage "$cmd"
            exit 0
        fi
        cmd="$cmd-$1"
        shift
        ;;
esac

case "$cmd" in
    verify)
        "$ROOT/toolchain.sh" be-verify
        "$ROOT/toolchain.sh" fe-verify
        "$ROOT/toolchain.sh" fe-e2e
        ;;
    api-types)
        "$ROOT/toolchain.sh" be-api-spec
        "$ROOT/toolchain.sh" fe-api-types
        ;;
    format) "$ROOT/toolchain.sh" be-spotless ;;

    be-verify)         be ./gradlew spotlessCheck spotbugsMain build javadoc "$@" ;;
    be-build)          be ./gradlew build -x spotlessCheck "$@" ;;
    be-compile)        be ./gradlew compileJava compileTestJava "$@" ;;
    be-test)           be ./gradlew test "$@" ;;
    be-test1)
        [ $# -ge 1 ] || { echo "Usage: ./toolchain.sh be-test1 <pattern>" >&2; exit 2; }
        pattern="$1"
        shift
        be ./gradlew test --tests "$pattern" "$@"
        ;;
    be-spotless)       be ./gradlew spotlessApply "$@" ;;
    be-spotless-check) be ./gradlew spotlessCheck "$@" ;;
    be-spotbugs)       be ./gradlew spotbugsMain "$@" ;;
    be-javadoc)        be ./gradlew javadoc "$@" ;;
    be-jar)            be ./gradlew shadowJar "$@" ;;
    be-api-spec)       be ./gradlew generateApiSpec "$@" ;;
    be-wrapper)
        [ $# -ge 1 ] || { echo "Usage: ./toolchain.sh be-wrapper <version>" >&2; exit 2; }
        be ./gradlew wrapper --gradle-version "$@"
        ;;

    fe-verify)        fe npm run verify "$@" ;;
    fe-install)       fe npm install "$@" ;;
    fe-install-clean) fe npm ci "$@" ;;
    fe-prepare)       fe npx nuxi prepare "$@" ;;
    fe-dev)           fe npm run dev -- "$@" ;;
    fe-build)         fe npm run build -- "$@" ;;
    fe-preview)       fe npm run preview -- "$@" ;;
    fe-typecheck)     fe npm run typecheck "$@" ;;
    fe-lint)          fe npx rainbow-lint "$@" ;;
    fe-api-types)     fe npm run api:types "$@" ;;
    fe-test)          fe npx vitest run "$@" ;;
    fe-test1)
        [ $# -ge 1 ] || { echo "Usage: ./toolchain.sh fe-test1 <pattern>" >&2; exit 2; }
        fe npx vitest run "$@"
        ;;
    fe-test-watch)    fe npx vitest "$@" ;;
    fe-e2e)
        fe npm run build
        fe npx playwright test "$@"
        ;;
    fe-e2e1)
        [ $# -ge 1 ] || { echo "Usage: ./toolchain.sh fe-e2e1 <file> [args]" >&2; exit 2; }
        fe npm run build
        fe npx playwright test "$@"
        ;;
    fe-e2e-run)       fe npx playwright test "$@" ;;
    fe-e2e-install)   fe npx playwright install chromium "$@" ;;
    fe-e2e-list)      fe npx playwright test --list "$@" ;;
    fe-e2e-report)    fe npx playwright show-report e2e/report "$@" ;;

    docker-image)     be docker build . -f docker/backend.Dockerfile "$@" ;;
    docker-web)       be docker build . -f docker/frontend.Dockerfile "$@" ;;
    docker-storage)      dev_compose --profile storage up -d "$@" ;;
    docker-storage-down) dev_compose --profile storage down "$@" ;;
    docker-app)          dev_up --profile full up -d --build "$@" ;;
    docker-app-tunnel)   tunnel_up "$@" ;;
    docker-app-down)     dev_compose --profile full --profile tunnel down "$@" ;;
    docker-app-restart)  dev_compose --profile full restart "$@" ;;
    docker-app-logs)     dev_compose --profile full logs -f "$@" ;;
    dev-reset)
        if [ -z "${KRILE_SESSION:-}" ]; then
            echo "Set KRILE_SESSION to the krile_session cookie of a bot owner logged in at http://localhost:3000." >&2
            exit 2
        fi
        status=$(curl -sS -o /dev/null -w '%{http_code}' -X POST -H "X-Krile-Client: web" \
            -b "krile_session=$KRILE_SESSION" "${KRILE_URL:-http://localhost:3000}/api/v1/dev/reset")
        case "$status" in
            204) echo "The demo data is seeded again." ;;
            401) echo "The session in KRILE_SESSION has expired; log in again and copy the new cookie." >&2; exit 1 ;;
            404) echo "Not found: the session is no bot owner's, or demo mode is off." >&2; exit 1 ;;
            *) echo "The reset failed with HTTP $status; the backend log shows why." >&2; exit 1 ;;
        esac
        ;;

    help | -h | --help) usage ;;
    *)
        echo "Unknown command: $cmd" >&2
        echo >&2
        usage >&2
        exit 2
        ;;
esac
