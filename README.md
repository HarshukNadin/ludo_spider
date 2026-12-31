# Spider Ludo

Educational Ludo game for 2–4 players on one computer, written in Java (Swing, with a 3D board in JavaFX). It works without the internet. Questions on the board are about Agile, MVC, design patterns, testing and software architecture. Group **Spider**, Software Engineering course, University of Haifa.

![The 3D board on Hard](docs/closure/figures/fig4_3d_board.png)

## Run

Java 17 or newer. Keep the `data/` folder next to the jar.

```bash
java -jar spider_ludo.jar
```

Double clicking the jar also works; the game finds `data/` next to it. A different data folder can be passed as the first argument.

Or double click the run file: `run.bat` on Windows, `run.command` on macOS (on Linux: `./run.command`). It says so if Java is missing, and builds the jar first if it is not there yet.

The 3D board needs nothing extra: JavaFX is in the jar for 64-bit Windows, Macs with Apple silicon and 64-bit Linux. On other computers, for example Intel Macs, the game opens with the flat board. To choose the flat board yourself:

```bash
java -Dspider.board=2d -jar spider_ludo.jar
```

The jar starts itself a second time with a memory limit, so the game stays under 1 GB; the first process ends after about two seconds. On a weaker computer, the light version stays under 500 MB; on a Retina display its picture is less sharp:

```bash
java -Dspider.light=true -jar spider_ludo.jar
```

Build the jar from the source:

```bash
./build.sh        # macOS / Linux
build.bat         # Windows
```

Run all JUnit tests (downloads the JUnit console launcher into `out/` the first time):

```bash
./run_tests.sh
```

Eclipse: import the folder as a Java project, mark `src` and `test` as source folders, add JUnit 5 and all jars in `lib/` to the build path and run `Main` with the project folder as working directory.

New to the code? Start with [`docs/MAINTAINING.md`](docs/MAINTAINING.md): where things are, how a turn runs through the classes, and what to know before changing them.

## Iteration 1 (submitted 15/11/2026)

Main menu, game setup with per-field messages, the board for all three difficulties, turns, the Normal die, leaving the castle on a 6, moving pieces, and turns with no legal move (US-01 to US-04). Rules from later iterations that are already in the Model (Boost dice, capture, Double Block, questions, surprises, game end and history) work and are unit tested.

Documents for this iteration are in `docs/iteration1/`: system report, acceptance test, class diagram and the architecture questions.

## Iteration 2 (due 06/12/2026)

All the rules on all three levels (US-05 to US-09):

- Medium adds a 64-square outer route and Hard adds a second one of 72 squares. A piece starts on the outer corner next to its castle and moves one route inward at its Arrow square (CR-20).
- Boost die (1–3) on Medium and UltraBoost die (1–6) on Hard. On a shared route a piece moves Normal × extra die; on the home path, the Normal die only.
- Every Question square has its own level, shown in green, yellow or red. A right answer moves 1, 2 or 3 squares forward, a wrong one the same back, and the right answer is shown.
- An end screen with the ranking, the level and the game time; the game is saved to `game_history.csv` in the course format.
- JUnit tests for the Model, with 96% line coverage (EclEmma).

Four design patterns, one per team member (approved by the TA):

| Pattern | Classes in `Model/` | Owner |
|---|---|---|
| Factory | `BoardFactory` | David Koliev |
| Strategy | `DiceStrategy`, `NormalDice`, `BoostDice`, `UltraBoostDice` | Mahmoud Mokary |
| Observer | `GameListener`, `GameEvent`, `HistoryRecorder` | Nadin Harshuk |
| State | `GameState` and one class for each phase of a turn | Bothyna Hakroush |

Documents for this iteration are in `docs/iteration2/`: plan, acceptance test, coverage, design patterns, system report and scrum report. The SRS is now version 1.2 (`docs/SRS_Spider.docx`).

## Iteration 3 (due 20/12/2026)

The full system (US-10 to US-15): the push surprise, the administrator login and question management in an SQLite database (add, edit, delete, search, import and export, change log), Pause, Quit to menu that asks first, history sorting, player statistics, a 30-second question timer, keyboard play and a 3D look. Documents are in `docs/iteration3/`.

## After Iteration 3 (project closure, 25/12 to 29/12/2026)

Three features from SRS 1.8 (CR-32 to CR-34) and two QA tasks:

- **Save and resume** (FR-5.15): leaving a game offers Save and leave; Resume game in the main menu continues it, with the same board, turn and game time.
- **Question statistics** (FR-6.14): Question management shows how often each question was asked and answered correctly, and can list the most missed questions first.
- **Animated moves and sound** (EI-UI-10): pieces walk square by square, with short sounds for the roll, a capture, answers, steps, a question and a win, in stereo; Mute button and the M key.
- **Locale fix**: on a computer set to Turkish, Medium games and questions failed to load; found by PMD and fixed, with tests that run the game in Turkish.
- **Automatic check**: every pull request builds the jar, runs all tests and runs PMD on GitHub (`.github/workflows/ci.yml`).

The acceptance test is `docs/closure/acceptance_test.md`. There are 426 JUnit tests; one of them plays 900 random games and checks the rules after every step.

**3D board** (CR-35 and CR-40, SRS 1.12, 30/12/2026): the board is a 3D scene of black stone in a dark hall full of spider webs, with realistic spiders as pieces and a die that bounces over the board. The spiders walk on eight legs and look around or threaten while they wait. The mother spider sits in her web in the corner; she leaps on a captured spider, lifts it up and throws it back into its castle. All screens have the same dark look and there is background music. The models and their light are made in Blender by scripts in `tools/`. The sounds and the music were generated with ElevenLabs and are mixed by `tools/sound/mix_sounds.py`. During play no thread uses more than 50% of a core and the game stays under 1 GB, or 500 MB in the light version (PERF-6, measured on a MacBook Air).

**Modes, characters and helpers** (CR-46 to CR-52, 31/12/2026): a short film opens the game (any key skips it, `-Dspider.opening=false` switches it off). A game can be Classic, Quick, Knockout or 2 against 2, and a computer player is a Spiderling, Hunter, Weaver or Black Widow. In the game: Spider Sense (V) shows the chances of the next roll, Step away (A) lets the computer play for you, and the clock (T) limits an action to 30 or 60 seconds. Watch a game in the menu lets the four characters play each other. After a game, The race shows it as a chart with awards, replays it on the board and estimates who would win from any moment (CR-53). Practice asks the questions people got wrong until they know them, with trophies (CR-54), and Settings has calm pictures and letters for the colors (CR-55).

**The queen and the story of a game** (CR-56 to CR-61, 31/12/2026): after a question the game explains the right answer (`data/explanations.csv`). While you choose a piece, Q asks the queen which one she would move and why. Captures make her angry. After a game the race names the best spiders, tells the queen's tale and shows a web map of the squares.

**Computer players, speed and a scene to touch** (CR-36 to CR-38, SRS 1.10, 28/12/2026): on the New game screen each player is a person or the computer, and a game can have only computers. The Speed button (or S) makes the game slow, normal, fast or very fast; computer players have their own speed (C), up to instant, and Pause opens a menu to continue, save or leave (CR-41 and CR-42, SRS 1.13, 30/12/2026). The setup screen shows the 3D board of the chosen level; drag to look around, zoom with the wheel, the + and − buttons or the + and − keys (0 shows the whole board), and click the die, the spiders, the mother spider or the lanterns. The Mute button is on the menu, the setup and the game screen. A six, the mother spider's attack, a spider that gets home and a winner get a short dramatic moment.

## Structure

```
src/
  Main.java
  Model/       game rules and CSV files, no Swing
  View/        Swing screens: menu, how to play, setup, game, board, question dialog, end screen, history,
               statistics, login, question management; Walk (moves on the screen) and Sound;
               GameWindow (the JavaFX window), Board3D, ObjModel, Cel (colors) and Motion (movement) for the
               3D board; models/, sounds/ and fonts/ (Cinzel, Rajdhani and Barlow, SIL Open Font License)
  Controller/  AppController and one controller per screen
test/          JUnit 5 tests
data/          questions.csv, game_history.csv (course format); the game adds questions.db, admin.csv, question_log.csv and saved_game.txt
lib/           sqlite-jdbc-3.42.0.0.jar (the SQLite driver) and JavaFX 21.0.5; the build packs them into the jar
tools/         blender/ makes the 3D models, sound/ makes the sounds; not needed to build or play
config/        PMD rules for the automatic check
docs/          SRS, iteration documents, the acceptance test after Iteration 3 and MAINTAINING.md
```

The packages follow MVC as the course requires. The Model has no Swing code; it tells the screen and the history saver about every change through typed `GameEvent`s (Observer).

## Team

Nadin Harshuk, David Koliev, Bothyna Hakroush, Mahmoud Mokary. Every task has its own branch and pull request; another member approves it and the Scrum Master merges.
