#!/usr/bin/env bash
# Usage:  ./build.sh            compile the program into ./out
#         ./build.sh test       compile, run all 158 tests, write docs/test-results.md
#         ./build.sh run        compile and start the program (extra options are passed on, e.g. --demo)
#         ./build.sh clean      delete ./out
set -euo pipefail
cd "$(dirname "$0")"

compile_main() {
  mkdir -p out
  javac -Xlint:all -d out src/main/java/trivnix/*.java
}

case "${1:-build}" in
  build)
    compile_main
    echo "Built into ./out"
    ;;
  test)
    compile_main
    javac -Xlint:all -cp out -d out src/test/java/trivnix/*.java
    java -cp out trivnix.TestRunner docs/test-results.md
    ;;
  run)
    compile_main
    shift
    java -cp out trivnix.Main "$@"
    ;;
  clean)
    rm -rf out
    echo "Deleted ./out"
    ;;
  *)
    echo "Unknown option '$1'. Use: build | test | run | clean" >&2
    exit 1
    ;;
esac
