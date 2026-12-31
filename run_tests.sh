#!/bin/sh
# Runs all JUnit tests (Java 17+). Run from the project folder: ./run_tests.sh
# The JUnit console launcher is downloaded once into out/, which git ignores.
# The same steps run on every pull request (.github/workflows/ci.yml).
set -e
JUNIT=1.10.0
mkdir -p out
[ -f out/junit.jar ] || curl -sSfL -o out/junit.jar \
  "https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/$JUNIT/junit-platform-console-standalone-$JUNIT.jar"
rm -rf out/test && mkdir -p out/test
CP="out/junit.jar:$(ls lib/*.jar | tr '\n' ':')"
javac --release 17 -encoding UTF-8 -cp "$CP" -d out/test $(find src test -name '*.java')
mkdir -p out/test/View && cp -R src/View/models src/View/sounds src/View/fonts src/View/opening out/test/View/
java -jar out/junit.jar -cp "out/test:$CP" --scan-classpath --fail-if-no-tests --disable-banner --details=summary
