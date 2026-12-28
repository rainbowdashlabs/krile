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

    help | -h | --help) usage ;;
    *)
        echo "Unknown command: $cmd" >&2
        echo >&2
        usage >&2
        exit 2
        ;;
esac
