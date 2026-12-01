#!/usr/bin/env bash
# Usage: ./build.sh [build|test|run|clean] [program options]   (see Build.java)
cd "$(dirname "$0")" && exec java Build.java "$@"
