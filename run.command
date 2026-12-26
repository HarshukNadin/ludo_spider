#!/bin/sh
# Starts Spider Ludo on macOS (double click this file) or Linux (./run.command).
# Builds spider_ludo.jar first if it is not there yet (needs Java 17 or newer).
cd "$(dirname "$0")" || exit 1
if ! command -v java >/dev/null 2>&1; then
  echo "Java 17 or newer is needed to run Spider Ludo. Get it from https://adoptium.net"
  printf "Press Enter to close. "; read -r _
  exit 1
fi
[ -f spider_ludo.jar ] || sh build.sh || exit 1
java -jar spider_ludo.jar
