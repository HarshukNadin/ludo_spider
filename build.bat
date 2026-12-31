@echo off
rem Builds spider_ludo.jar (Java 17+). Run from the project folder: build.bat
rem The SQLite driver and JavaFX (Windows, Linux, Mac with Apple silicon) are packed into the jar,
rem so a double click is enough to run it. The 3D models lie next to the classes that load them.
if exist out rmdir /s /q out
mkdir out\classes
dir /s /b src\*.java > out\sources.txt
javac --release 17 -encoding UTF-8 -cp "lib\*" -d out\classes @out\sources.txt || exit /b 1
xcopy /e /i /q /y src\View\models out\classes\View\models >nul || exit /b 1
xcopy /e /i /q /y src\View\sounds out\classes\View\sounds >nul || exit /b 1
xcopy /e /i /q /y src\View\opening out\classes\View\opening >nul || exit /b 1
xcopy /e /i /q /y src\View\fonts out\classes\View\fonts >nul || exit /b 1
pushd out\classes
for %%j in (..\..\lib\*.jar) do jar xf %%j
del /q META-INF\MANIFEST.MF META-INF\*.SF META-INF\*.RSA META-INF\*.DSA module-info.class 2>nul
popd
echo Main-Class: Main> out\manifest.txt
jar cfm spider_ludo.jar out\manifest.txt -C out\classes .
echo built spider_ludo.jar, run it with: java -jar spider_ludo.jar
