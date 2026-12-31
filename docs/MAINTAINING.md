# Working on Spider Ludo: a guide for new developers

This guide is for a developer who joins the project, for example the group that receives our code in
the Swap exercise. It says where things are and how a turn runs through the code. The rules themselves
are in the SRS (`docs/SRS_Spider.docx`, version 1.9); the requirement IDs below (FR-x.xx) point there.

Questions about the code: write to our contact person, who is listed in the Swap sheet.

## 1. Build, run, test

| What | macOS / Linux | Windows |
|---|---|---|
| Build the jar | `./build.sh` | `build.bat` |
| Run | `java -jar spider_ludo.jar` | the same, or double click |
| All tests | `./run_tests.sh` | Eclipse: right click `test`, Run As, JUnit Test |

Java 17 or newer. The jar looks for `data/` next to it; another folder can be given as the first argument.
In Eclipse: import as a Java project, mark `src` and `test` as source folders, add JUnit 5 and
all jars in `lib/` to the build path, and run `Main` with the project folder as working directory.

Every pull request runs the same build and tests on GitHub, plus PMD (rules and the reasons for each in
`config/pmd-rules.xml`). There are 367 tests.

## 2. Where things are (MVC)

```
src/Main.java          finds data/ and starts AppController
src/Model/             the rules and the files; no Swing at all
src/View/              Swing screens and the 3D board; they draw what the Model says and report clicks
                       models/ (3D models, OBJ), sounds/ (WAV) and fonts/ are packed into the jar
src/Controller/        connects the two: one controller per screen, AppController switches screens
tools/                 scripts that make the models (Blender) and the sounds (Python)
test/                  JUnit 5, in the same packages as the code they test
data/                  questions.csv (the starting questions), game_history.csv (course format)
```

Files the game makes in `data/` while it runs (git ignores them): `questions.db` (SQLite, made from
`questions.csv` on the first start), `admin.csv` (administrator login, salted hash), `question_log.csv`
(question changes, FR-6.10) and `saved_game.txt` (a saved game, FR-5.15).

## 3. The classes that matter most

| Class | What it does |
|---|---|
| `Model.Game` | One game: players, dice, legal moves, captures, Double Blocks, special squares, the finishing order. Every change ends in a `GameEvent` sent to the listeners. |
| `Model.GameState` and its subclasses | State pattern: what each phase of a turn allows (waiting for a roll, choosing a piece, answering, choosing an opponent, no move, paused, game over). A call that the phase does not allow throws `IllegalStateException`. |
| `Model.Board`, `OuterBoard`, `BoardFactory` | The squares of a level and each color's path through them. `BoardFactory` (Factory pattern) picks the board class; `Board` places the special squares at random. |
| `Model.Square`, `SquareType`, `Route` | One square: where it is (route and index) and what it is (normal, start, arrow, protection, question, surprise). |
| `Model.Piece` | A piece's position is one number, its progress along its own color's path (`IN_CASTLE` is -1). `getSquare()` turns it into a board square. |
| `Model.DiceStrategy` and subclasses | Strategy pattern: the dice of each level. |
| `Model.GameListener`, `GameEvent`, `HistoryRecorder` | Observer pattern: the screen and the history saver both listen to the game. |
| `Model.QuestionBank`, `QuestionDatabase` | The questions in SQLite, the administrator's changes and the answer statistics. |
| `Model.SavedGame` | Saves a running game to a file and loads it back. |
| `Controller.GameController` | Buttons and keys of the game screen call `Game`; game events update the screen and open dialogs. |
| `View.GameView`, `BoardPanel` | The game screen and the board drawing. `BoardPanel` maps every square to a cell of a 15 x 15 grid. |
| `View.GameWindow` | The JavaFX window. All Swing screens are inside it, and the 3D board lies over the place of `BoardPanel`. If JavaFX or 3D is missing, `start` returns false and the game uses the Swing window and the flat board. |
| `View.Board3D` | The 3D scene: squares, spiders, the die and the queen. `BoardPanel` tells it what to show (`cells3D`, `spots3D`); it knows nothing about the rules. |
| `View.Cel` | The anime colors: every color has a shadow, a middle and a light tone. `ObjModel.outline` makes the ink lines. |
| `View.Motion` | How feet step, bodies spring and things bounce, as plain numbers (`MotionTest`). |
| `View.ObjModel` | Reads the 3D models and joins copies into one. |
| `View.Drawing`, `Flat` | `Drawing` joins many models, colors and ink lines into one mesh with one picture, so the scene has few parts. `Flat` makes flat shapes such as webs and arrows. |
| `View.SetupBoard` | The 3D board on the setup screen. The setup and the game share one `Board3D`; `BoardPanel` keeps track of whose board it shows. |
| `View.Speed`, `SoundButton` | The speed of the game and the Mute button. Both keep their choice until the application closes. |
| `Model.ComputerPlayer` | Which piece the computer moves (every legal move gets a worth), how often its answers are right, and whom it pushes. `GameController.computerActs` plays its turn step by step. |
| `View.Walk` | Where each piece is drawn while it walks to its new square (the Model has already moved it). |

## 4. How one turn runs

1. The player clicks Roll dice (or presses R). `GameController` calls `game.roll()`.
2. `Game` asks its current `GameState` whether a roll is allowed, rolls with the level's `DiceStrategy`,
   finds the legal moves and fires `ROLLED` (or `NO_MOVE`).
3. `GameController.onGameChanged` gets the event: it redraws the screen (`GameView.render`) and plays
   the roll sound. With one legal piece it moves it by itself after 0.7 s (FR-3.14).
4. The player picks a piece; `game.move(piece)` sets its new progress, captures what is there
   (`captureAt`) and applies the square it landed on (`applySquare`): a question, a surprise or nothing.
5. `endMove` decides who plays next and fires `TURN`, or `GAME_OVER`. `HistoryRecorder` saves a finished game.
6. On the screen, `BoardPanel` sees that the piece's progress changed and walks it there one square at a
   time; a question or the end screen opens only after the walk (`GameView.afterMoves`).

## 5. Things to know before changing the code

- **The Model never calls the View.** It only fires events. Keep Swing out of `Model/`; the tests run the
  rules without any screen.
- **A piece's position is its progress.** To move a piece, set a new progress; the square follows.
  `Board.squareAt(color, progress)` gives the square of a progress.
- **A new kind of square** touches: `SquareType` (the type), `Board.placeSpecialSquares` (where it goes and
  how many per level, with the counts in `Difficulty`), `Game.applySquare` (what it does), `BoardPanel.square`
  and `getToolTipText` (how it looks), and `SavedGame` (special squares are saved; `isRandom` lists the
  types placed at random). The How to play text is in `RulesView.RULES`.
- **Moves on the screen are drawn as walks.** `Walk` walks a piece through every progress between its old
  and new one. A move that should look like a jump needs its own rule there (leaving the castle already
  has one).
- **Swing and JavaFX have one thread each.** Change Swing parts on the Swing thread and the 3D scene on the
  JavaFX thread (`Board3D.later`). Never make a JavaFX object in a static field of a class that is loaded before
  `GameWindow.start` has worked: without the 3D libraries that stops the game.
- **The number of parts costs more than their size.** 16 spiders with 16 leg parts each used twice the
  processor time, so a standing spider is drawn with its legs joined (`Board3D.still`). The board is redrawn
  only while something moves. The limits are in PERF-6.
- **Measure the memory with `footprint -p <pid>`** or Activity Monitor on a Mac, not with `ps`: `ps` leaves out the
  memory of the graphics card. JavaFX keeps 16 copies of a window in which something moves, so the light
  version (`-Dspider.light=true`) turns off the Retina resolution (`-Dprism.allowhidpi=false`).
- **New animations follow the speed.** In `Board3D` everything that belongs to a move gets `play` milliseconds, which
  run faster or slower; the embers and the camera get real ones. Timers use `Speed.scaled`. `Speed.actionBy`
  says whether a person or a computer made the last action, because both have their own speed. Instant computers play 24
  actions for one picture (`GameController.instantActions`).
- **To change a model or a sound,** change its script and run it; do not edit the files in `models/` or `sounds/`:
  `blender -b --factory-startup -P tools/blender/dark.py -- src/View/models` makes the spiders, the boards and the hall,
  `make_assets.py` the small things on the squares, `dice.py` the dice and their pictures, and `menu_picture.py` the picture of the menu (Blender 5.3.1).
  The light is part of the pictures. The places of the lanterns are also in `Board3D.LANTERNS`, and `boards.json` has the
  squares of each level. `python3 tools/sound/mix_sounds.py src/View/sounds` (needs numpy, scipy and a Mac) mixes the
  sounds from the ElevenLabs recordings in `tools/sound/takes`; `takes.json` has the text each one was made from.
- **The game's fonts** have only Latin letters. Text that players type goes through `Theme.styled`, which takes a font of the
  computer if the game's font cannot write it, for example a Hebrew name.
- **Load a big picture with `Board3D.picture`.** It keeps the picture, so a new board does not load it again.
- **Random things take a `Random`.** Pass a seeded `Random` in tests, and use `game.roll(new DiceResult(n, m))`
  to choose the dice.
- **Saved games have a version.** `SavedGame.VERSION` is written in the file; change it if the file format
  changes, so an old file is reported instead of misread.
- **Text compare ignores the computer's language.** Use `Locale.ROOT` for `toLowerCase` and
  `toUpperCase`; `LocaleTest` runs the game in Turkish to catch this.

## 6. Tests

The test classes are named after what they check. Useful ones to start with:

| Test | Covers |
|---|---|
| `MoveTest`, `RulesTest`, `TurnOrderTest` | moving, capturing, Double Blocks and whose turn it is |
| `GameStateTest` | what each phase allows |
| `QuestionSquareTest`, `PushOpponentTest` | question and surprise squares |
| `BoardTest`, `OuterBoardTest`, `BoardPanelTest` | the squares of each level and where they are drawn |
| `Board3DTest`, `ObjModelTest` | what the 3D board is told to draw, and reading the models |
| `SavedGameTest` | saving and loading a game |
| `GameControllerTest`, `KeyboardTest` | the game screen's buttons and keys |

Run them all before and after a change (`./run_tests.sh`). A change that breaks one of them changes a rule
of the SRS, so check the requirement before changing the test.

## Picture quality and memory of the 3D window

- `GameWindow.FINE`: on a display with normal resolution everything is drawn 1.5 times finer (1.25 in the light version) and made smaller at the end, so edges are smooth. It is set once at the start; changing it later makes JavaFX keep the old pictures too. More than 1.25 brings a maximized window of the light version over 500 MB.
- Measure memory on a Mac with `footprint -p <pid>`. `ps` leaves graphics memory out and shows far too little.
- The panel of the game screen draws on a finished part of the hall (`Scenery.Part`). An opaque or repainted Swing panel under the 3D board costs a lot and is never seen, so `BoardPanel` does not repaint in 3D.
- `Main.LIGHT` holds the memory options and `Main.limits` the limits for the Java heap and the graphics memory, which grow with the screen. With too little graphics memory (56 MB on a Retina display) the pictures were loaded again all the time and the board fell to 9 pictures a second, and with 112 MB the panel could turn white until something in it changed; with `-Xmx120m` an earlier version ran out of memory. Check a whole game in a maximized window after a change.
- The check on GitHub also runs on Windows (`tools/windows_start.ps1` starts the game there). The picture of its window is under Artifacts of the run, `windows-picture`.
- `Drama` draws the big words, bars and the flash over the scene; `Board3D.View` is the camera with zoom and turning.
- `RandomGamesTest` holds the rules a second time, on purpose without using `Game`. When a rule changes, change both.
