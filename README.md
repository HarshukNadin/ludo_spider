# Spider Ludo

Educational Ludo game for 2–4 players on one computer, written in Java (Swing). Questions on the board are about Agile, MVC, design patterns, testing and software architecture. Group **Spider**, Software Engineering course, University of Haifa.

## Run

Java 17 or newer. Keep the `data/` folder next to the jar.

```bash
java -jar spider_ludo.jar
```

Double clicking the jar also works; the game finds `data/` next to it. A different data folder can be passed as the first argument.

Build the jar from the source:

```bash
./build.sh        # macOS / Linux
build.bat         # Windows
```

Eclipse: import the folder as a Java project, mark `src` and `test` as source folders, add JUnit 5 and `lib/sqlite-jdbc-3.42.0.0.jar` to the build path and run `Main` with the project folder as working directory.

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

## Structure

```
src/
  Main.java
  Model/       game rules and CSV files, no Swing
  View/        Swing screens: menu, how to play, setup, game, board, question dialog, end screen, history
  Controller/  AppController, SetupController, GameController, HistoryController
test/          JUnit 5 tests
data/          questions.db (the question database, made from questions.csv on the first start), game_history.csv (course format)
lib/           sqlite-jdbc-3.42.0.0.jar, the SQLite driver; the build packs it into the jar
docs/          iteration documents
```

The packages follow MVC as the course requires. The Model has no Swing code; it tells the screen and the history saver about every change through typed `GameEvent`s (Observer).

## Team

Nadin Harshuk, David Koliev, Bothyna Hakroush, Mahmoud Mokary. Every task has its own branch and pull request; another member approves it and the Scrum Master merges.
