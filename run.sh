#!/usr/bin/env bash
# Starts the program. Example: ./run.sh --demo
exec "$(dirname "$0")/build.sh" run "$@"
