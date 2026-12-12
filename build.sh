#!/bin/sh
# Builds spider_ludo.jar (Java 17+). Run from the project folder: ./build.sh
# The SQLite driver from lib/ is packed into the jar, so a double click is enough to run it.
set -e
rm -rf out
mkdir -p out/classes
CP=$(ls lib/*.jar | tr '\n' ':')
javac --release 17 -encoding UTF-8 -cp "$CP" -d out/classes $(find src -name '*.java')
(cd out/classes && for j in ../../lib/*.jar; do jar xf "$j"; done && rm -f META-INF/MANIFEST.MF META-INF/*.SF META-INF/*.RSA META-INF/*.DSA)
printf 'Main-Class: Main\n' > out/manifest.txt
jar cfm spider_ludo.jar out/manifest.txt -C out/classes .
echo "built spider_ludo.jar, run it with: java -jar spider_ludo.jar"
