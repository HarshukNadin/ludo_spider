@echo off
rem Builds spider_ludo.jar (Java 17+). Run from the project folder: build.bat
rem The SQLite driver from lib is packed into the jar, so a double click is enough to run it.
if exist out rmdir /s /q out
mkdir out\classes
dir /s /b src\*.java > out\sources.txt
javac --release 17 -encoding UTF-8 -cp "lib\*" -d out\classes @out\sources.txt || exit /b 1
pushd out\classes
for %%j in (..\..\lib\*.jar) do jar xf %%j
del /q META-INF\MANIFEST.MF META-INF\*.SF META-INF\*.RSA META-INF\*.DSA 2>nul
popd
echo Main-Class: Main> out\manifest.txt
jar cfm spider_ludo.jar out\manifest.txt -C out\classes .
echo built spider_ludo.jar, run it with: java -jar spider_ludo.jar
