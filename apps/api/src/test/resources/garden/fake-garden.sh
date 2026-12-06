#!/bin/sh
# Test double for the Garden CLI (integration tests only). Emits recorded Garden 0.14.20 JSON
# and enforces the argv contract the adapter must follow (ADR-0002).
dir=$(cd "$(dirname "$0")" && pwd)
if [ -n "$GARDEN_UI_FAKE_HOME_LOG" ]; then echo "$HOME" >> "$GARDEN_UI_FAKE_HOME_LOG"; fi
fail() { printf '{"success":false,"errors":[{"type":"test","message":"%s"}]}\n' "$1"; exit 1; }
case " $* " in *" --root "*) ;; *) fail "missing --root" ;; esac
case "$1 $2" in
  "get config")
    case " $* " in *" --resolve partial "*) ;; *) fail "missing --resolve partial" ;; esac
    case " $* " in *" -o json "*) cat "$dir/config.json"; exit 0 ;; *) fail "missing -o json" ;; esac ;;
  "get actions")
    case " $* " in *" --detail "*) ;; *) fail "missing --detail" ;; esac
    case " $* " in *" --env local "*) ;; *) fail "missing --env" ;; esac
    cat "$dir/actions.json"; exit 0 ;;
  "get status")
    case " $* " in *" --skip-detail "*) ;; *) fail "missing --skip-detail" ;; esac
    if [ "$GARDEN_UI_FAKE_MODE" = "error" ]; then cat "$dir/error.json"; exit 1; fi
    cat "$dir/status.json"; exit 0 ;;
esac
case "$1" in
  deploy|build|test)
    case " $* " in *" --yes "*) ;; *) echo "missing --yes"; exit 2 ;; esac
    printf '\033[32mℹ garden\033[39m starting %s\n' "$1"
    for a in "$@"; do case "$a" in failing-*) echo "action $a failed" >&2; exit 1 ;; esac; done
    echo "done"; exit 0 ;;
esac
fail "unsupported command: $1"
