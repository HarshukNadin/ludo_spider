#!/bin/sh
# Builds spider_ludo.jar (Java 17+). Run from the project folder: ./build.sh
# The SQLite driver and JavaFX (Windows, Linux, Mac with Apple silicon) are packed into the jar,
# so a double click is enough to run it. The 3D models lie next to the classes that load them.
set -e
rm -rf out/classes
mkdir -p out/classes
CP=$(ls lib/*.jar | tr '\n' ':')
javac --release 17 -encoding UTF-8 -cp "$CP" -d out/classes $(find src -name '*.java')
mkdir -p out/classes/View && cp -R src/View/models src/View/sounds src/View/fonts src/View/opening out/classes/View/
(cd out/classes && for j in ../../lib/*.jar; do jar xf "$j"; done && rm -f META-INF/MANIFEST.MF META-INF/*.SF META-INF/*.RSA META-INF/*.DSA module-info.class)
printf 'Main-Class: Main\n' > out/manifest.txt
jar cfm spider_ludo.jar out/manifest.txt -C out/classes .
echo "built spider_ludo.jar, run it with: java -jar spider_ludo.jar"
