# Acceptance test after Iteration 3: CR-32 to CR-39 (T-0.9, T-21.6, T-22.13)

Product owner: Bothyna Hakroush. SRS version 1.8 (PR #96) added three change requests after the
Iteration 3 submission. This list checks them against the SRS, together with the two QA tasks of the
same days (T-19.1 and T-19.2). CR-35, the 3D board, was added on 28/12/2026 in SRS version 1.9, CR-36 to CR-38 on the same day in version 1.10, and CR-40, the dark look, on 30/12/2026 in version 1.12.

How we ran it: like the Iteration 3 acceptance test. Each check is kept as a JUnit test, so the automatic
check (GitHub Actions, T-19.2) runs it again on every pull request. Screens were checked at 1280 x 720, the
smallest window the game supports; the figures are in `docs/closure/figures/`. Where a check needs a fixed
roll or position, it is set in the Model, so the result does not depend on luck.

Checks that only a person can do are marked **By hand**, with who does them. Until they are done they
are **Open**, not Pass.

## CR-32: save a game and resume it later (FR-5.15, T-20.1, PR #97)

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| CR32-1 | Quit to menu, Esc and closing the window offer Save and leave, Leave without saving and Cancel | FR-5.12, FR-5.15 | `SaveAndLeaveTest`; Esc is Quit to menu (`KeyboardTest`); closing the window calls the same `confirmLeave` (code review, `AppController`) | Pass |
| CR32-2 | Cancel keeps the players in the game; Leave without saving saves nothing | FR-5.12 | `SaveAndLeaveTest` | Pass |
| CR32-3 | The save keeps the level, players, every piece, the special squares, the questions already asked, whose turn it is and the game time | FR-5.15 | `SavedGameTest` SG01 to SG03, SG06 | Pass |
| CR32-4 | A game saved in the middle of a turn, or while paused, comes back at the start of that turn and running | FR-5.15 | `SavedGameTest` SG04, SG05 | Pass |
| CR32-5 | Names in Hebrew or Arabic and names with commas come back the same | FR-5.15 | `SavedGameTest` SG07 | Pass |
| CR32-6 | Resume game is in the main menu only while a game is saved, with its level, players and save time | FR-5.15 | Figure 1; `SavedGameTest` SG08 | Pass |
| CR32-7 | Saving over an older save asks first; a failed save is reported and the players stay in the game | FR-5.15 | `SaveAndLeaveTest` | Pass |
| CR32-8 | A damaged save file is reported with the reason, removed, and not used | FR-5.15 | `SavedGameTest` SG09 | Pass |
| CR32-9 | A saved, unfinished game never goes into the history | FR-5.12, FR-5.15 | `SaveAndLeaveTest` | Pass |
| CR32-10 | Save a game, close the application, open it again and resume: the board is the same | FR-5.15 | **By hand** on the final jar (Mahmoud, 30/12) | Open |

## CR-34: question statistics for the administrator (FR-6.14, T-20.2, PR #98)

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| CR34-1 | Every answer in a game counts once for its question; running out of time counts as wrong | FR-6.14, FR-4.10 | `QuestionStatsTest` QS02, QS08, QS09 | Pass |
| CR34-2 | The counts stay after a restart; a database from the Iteration 3 version gets the new table by itself | FR-6.14, FR-6.08 | `QuestionStatsTest` QS03, QS05 | Pass |
| CR34-3 | Deleting a question deletes its counts in the same transaction | FR-6.14 | `QuestionStatsTest` QS04 | Pass |
| CR34-4 | A count that cannot be saved does not stop the game | FR-6.14 | `QuestionStatsTest` QS06 | Pass |
| CR34-5 | Question management shows Asked and Right for every question; "-" when it was never asked | FR-6.14 | Figure 2; `QuestionStatsViewTest` | Pass |
| CR34-6 | Most missed first puts the questions answered correctly least often on top, never-asked last, and works with Show and Search | FR-6.14 | Figure 2; `QuestionStatsViewTest` | Pass |

## CR-33: animated moves and sound (EI-UI-10, T-20.3, PR #99)

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| CR33-1 | A moved piece walks square by square; no move takes more than 2 s; a push back walks backwards | EI-UI-10 | Figure 3; `WalkTest`, `AnimatedMoveTest` | Pass |
| CR33-2 | A captured piece goes back to its castle only when the other piece arrives | EI-UI-10 | `WalkTest` | Pass |
| CR33-3 | The rules do not wait for the drawing: the Model has the new square at once | EI-UI-10 | `AnimatedMoveTest` | Pass |
| CR33-4 | A question opens only after the piece has walked onto the Question square | EI-UI-10 | `QuestionAfterWalkTest` | Pass |
| CR33-5 | Pause stops a walk where it is; Resume lets it go on | EI-UI-10, FR-5.11 | `AnimatedMoveTest` | Pass |
| CR33-6 | Mute and the M key turn the sound off and on; How to play lists M | EI-UI-10, FR-5.14 | Figure 3; `AnimatedMoveTest` | Pass |
| CR33-7 | Every sound is short, starts and ends quietly, and never holds up the game | EI-UI-10 | `SoundTest` | Pass |
| CR33-8 | The sounds can be heard for the roll, a capture, a right and a wrong answer and a win, and Mute silences them | EI-UI-10 | **By hand** on the final jar with speakers (Nadin, 30/12) | Open |

## CR-35: a 3D board in the spider theme (EI-UI-9 to EI-UI-11, PERF-6, T-21.1 to T-21.5, PR #104 and #106)

JUnit checks what the 3D board is told to draw. The drawing itself cannot run on the automatic check, which
has no screen, so it was checked on 28/12 with the real jar on a MacBook Air (M2, 60 Hz display): test
programs played the game on all three levels, measured it and took pictures of the window.

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| CR35-1 | Every square is drawn once, with the right number of webs, egg sacs and drops; every piece has its own place in its castle | EI-UI-9 | Figure 4; `Board3DTest` | Pass |
| CR35-2 | The whole board, the queen and the side panel fit in a 1280 x 720 window on all three levels | EI-UI-2, EI-UI-9 | Figure 4; pictures of all three levels | Pass |
| CR35-3 | A click on a spider finds that spider, for all 16 spiders on every level | EI-UI-9 | Test program: the place of each spider on the screen is looked up in the 3D scene, 16 of 16 on each level | Pass |
| CR35-4 | The die ends with the rolled number on top | EI-UI-9 | `Board3DTest` | Pass |
| CR35-5 | The mother spider jumps to a captured piece, lifts it, throws it into its castle and goes back to her corner (changed by CR-40 and CR-44) | EI-UI-11 | Figure 5; `Board3DTest` checks that she is told which pieces are in their castles; the movement was also looked at picture by picture | Pass |
| CR35-6 | While she sits, the queen covers no square, and she does not stop clicks | EI-UI-11 | Figure 4; CR35-3 | Pass |
| CR35-7 | During play no thread uses more than 50% of a core on average | PERF-6 | 30 s of play on each level: the busiest thread used 20%, 22% and 24% | Pass |
| CR35-8 | The application uses less than 1 GB, and the light version (`-Dspider.light=true`) less than 500 MB | PERF-6 | Measured on 29/12 with `footprint`, which also counts graphics memory, on Hard with four computer players in a maximized window, 45 s each. Normal version on a Retina display: 918 and 926 MB at most. A whole game to its end at the highest speed: 783 MB at most; the busiest thread used 24% of a core. An earlier run of the whole game with the display off and locked reached 1060 MB. Light version: 489, 491, 493 and 495 MB at most. The first figures of this test (413 and 448 MB) left graphics memory out and were wrong | Pass |
| CR35-9 | The board stands still while the game is paused, and after two minutes in which nobody does anything | PERF-6 | Paused: 0.2% of a core. After two minutes without the mouse: 0.2% in a game, 0.1% on the setup screen. Between turns the living board uses 28% of a core, all threads together | Pass |
| CR35-10 | The board keeps up with the display | PERF-6 | 12 s of play on each level: about 60 pictures per second on a 60 Hz display | Pass |
| CR35-11 | The board reaches 120 pictures per second on a 120 Hz display | PERF-6 | **By hand** on a computer with a 120 Hz display (nobody assigned yet) | Open |
| CR35-12 | The main menu appears within 5 s, although the jar starts a second time with a memory limit | PERF-2 | Five starts of the jar: 3.2 to 3.8 s until the window exists; the newest version on 29/12, five starts: 3.8 to 4.9 s; on the MacBook Air, not on the reference machine | Pass |
| CR35-13 | The game opens no network connection | EI-CM-1, AVL-1 | `lsof` on the running game, in the main menu: none. The models and sounds are in the jar | Pass |
| CR35-14 | Without the 3D libraries the game opens and can be played on the flat board | EI-UI-9, EI-SW-1 | The jar without its Mac libraries. Failed first: the game stopped at the start; fixed in T-21.5 | Pass |
| CR35-15 | The 3D board runs on Windows, started with `run.bat` | EI-SW-1 | **By hand** on Windows 10 or later (nobody assigned yet) | Open |
| CR35-16 | The new sounds are short, start and end quietly and never hold up the game | EI-UI-10 | `SoundTest`; how they sound is CR33-8 | Pass |
| CR35-17 | The feet of a walking spider stand still on the board while they carry it, a spring comes to rest, and a bouncing thing ends at its goal | EI-UI-9 | `MotionTest` | Pass |
| CR35-18 | Up to 16 spiders on one square stand next to each other and get smaller, so each can be seen (found in the review of PR #106) | EI-UI-9 | `Board3DTest`; pictures of two, three and four on a square | Pass |
| CR35-19 | The mouse on a special square of the 3D board shows what it does, as on the flat board (found in the review of PR #106) | EI-UI-9 | `Board3DTest`; test program: every kind of square on Medium | Pass |
| CR35-20 | After the game opens and after the window changes its size, everything is drawn without a click on Windows (found in the review of PR #106) | EI-UI-9 | **By hand** on Windows (Nadin) | Open |
| CR35-21 | All screens use the same framed buttons and titles; the New game screen fits in the normal window without scrolling; the button with the keyboard focus can be told from the others | EI-UI-9 | Pictures of the menu, New game, game and How to play screens; `KeyboardTest` | Pass |
| CR35-22 | The questions before leaving and saving a game, the end screen, the login title and the drop-down lists have the style of the game; a winner's name in Hebrew or Arabic can be read; the order lists open and choose | EI-UI-9 | `DialogsTest`; pictures of the end screen, Game history, Question management, login and the leave question | Pass |

## CR-36 to CR-38: computer players, speed and a scene to touch (T-22.1 to T-22.12)

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| CR36-1 | Each player is a person or the computer; a game of four computers plays by itself to the end | FR-1.09, FR-3.15 | `ComputerPlayerTest`; a whole game on Hard in the real window | Pass |
| CR37-1 | The speed changes at any time with the button or S; the 30 seconds stay the same | FR-5.16 | `SpeedTest`, `KeyboardTest` | Pass |
| CR38-1 | The + and − buttons and keys, the wheel and 0 zoom; the wheel zooms towards the mouse; the whole board comes back | EI-UI-12 | Test program in the real window; `KeyboardTest` for the keys | Pass |
| CR38-2 | Pinching on a trackpad zooms | EI-UI-12 | **By hand** (nobody assigned yet) | Open |
| CR38-3 | A six, the queen's attack, a spider that gets home and a winner are shown with a word, bars or lines, and never stop a click | EI-UI-14 | Test program, looked at picture by picture; `DramaTest` | Pass |

## CR-39: sounds and depth (T-23.1, T-23.2)

| ID | Check | Requirement | How | Result |
|---|---|---|---|---|
| CR39-1 | The sounds are in stereo, a step is heard from the side where the spider walks, and the sounds of the capture come when the mother spider takes the piece and when it hits the ground | EI-UI-10 | `SoundTest`, `SpeedTest` | Pass |
| CR39-2 | The new sounds (steps, a question, Final Home) sound good with speakers and headphones, and Mute silences them | EI-UI-10 | **By hand** | Open |
| CR39-3 | Pieces and the die throw shadows, also in a castle; the squares stay easy to read | EI-UI-9 | `Depth3DTest`; pictures of the board on Hard and of the New game screen | Pass |
| CR39-4 | The board is not slower: busiest thread below 50% of a core, memory below 1 GB | PERF-6 | Four computer players for 150 s: 30%, 489 MB | Pass |

## CR-41 and CR-42: pause menu and speed of the computer players (T-24.4)

| ID | Check | Requirement | How | Result |
|---|---|---|---|---|
| CR41-1 | Pause stops the game and offers Continue, Save, Save and leave and Leave without saving; the keys 1 to 4 and P work | FR-5.11, FR-5.17 | `SaveAndLeaveTest`; a test program in the real window: no event while paused | Pass |
| CR41-2 | Save keeps the players in the game; saving the same game again does not ask, replacing another saved game does | FR-5.15, FR-5.17 | `SaveAndLeaveTest` | Pass |
| CR41-3 | A saved game that is then finished is not offered by Resume game any more | FR-5.15 | Test program: no saved file after the end | Pass |
| CR42-1 | Computer players have their own speed, slow to instant; the turns of people keep theirs | FR-5.16 | `SpeedTest`, `GameControllerTest` | Pass |
| CR42-2 | With Instant four computers finish a game in about 10 s | FR-5.16 | Test program: Hard 6 s, Easy 10 s | Pass |
| CR42-3 | Instant games stay below 50% of a core for the busiest thread | PERF-6 | 42% on Hard, 34% on Easy. Failed first with 81%: the background was drawn again for every text; fixed | Pass |
| CR42-4 | The panel of the game screen is always drawn | EI-UI-9 | Failed first with 112 MB of graphics memory: it could stay white until something changed. The limit is now 192 MB or more; test program with extra big pictures. Memory: 737 MB, light version 430 MB | Pass |
| CR42-5 | No word of the 3D board stays over the end screen | EI-UI-14 | Failed first with an instant game; fixed; picture of the end screen | Pass |
| CR42-6 | The Speed button goes through all speeds and back to Normal, also after a computer played | FR-5.16 | Failed first: it stayed on Very fast, because it started from the speed of the computers; fixed. `SpeedTest` | Pass |

## CR-40: a dark, realistic look, new sounds and a new capture (EI-UI-9 to EI-UI-12, T-24.1)

| ID | Check | Requirement | How it was checked | Result |
|---|---|---|---|---|
| CR40-1 | All screens have the same dark look: menu, New game, game, questions, history, statistics, question management, pop-ups and the end screen | EI-UI-9 | Pictures of every screen | Pass |
| CR40-2 | Protection, Question and Surprise Squares, arrows, castles and the way home can be told apart on the dark board | EI-UI-6, EI-UI-9 | Figure 4. Failed first: the webs of the Protection Squares could not be seen; fixed | Pass |
| CR40-3 | A captured piece is lifted, thrown and lands in its castle | EI-UI-11 | Figure 5, a test program that takes nine pictures of one capture | Pass |
| CR40-4 | The sounds of the capture fit the moments in which the piece is taken and hits the ground | EI-UI-10, EI-UI-11 | `SoundTest` | Pass |
| CR40-5 | The music goes round without a gap and Mute stops it | EI-UI-10 | `MusicTest` | Pass |
| CR40-6 | A name in Hebrew can be read on the game screen, in the pop-ups and on the end screen | EI-UI-9 | Pictures with a Hebrew name | Pass |
| CR40-7 | Below 50% of a core for the busiest thread, below 1 GB, and below 500 MB in the light version | PERF-6 | Four computer players on Hard, 30 s: 40%, 748 MB and 434 MB. Failed first with 1096 MB and 527 MB: the big pictures were loaded again for every new board; fixed | Pass |
| CR40-8 | The new sounds and the music sound good and are not too loud | EI-UI-10 | **By hand** | Open |
| CR40-9 | No word is cut off and the letters have clean edges on a sharp display | EI-UI-9 | Pictures of the real window on a Retina display: menu screens, game and pop-ups. Failed first: "Back to me..." and colored edges; fixed | Pass |
| CR40-10 | The main menu shows the mother spider; she breathes and taps with her front legs, and the options light up with the mouse and the arrow keys | EI-UI-1, EI-UI-9 | Pictures of the real window; `DesignPolishTest`; `KeyboardTest` | Pass |
| CR40-11 | The game opens in a window that fills the screen and keeps its title bar | EI-UI-2 | Test program on a Mac: maximized, not full screen | Pass |
| CR40-12 | The moving menu needs little: below 10% of a core | PERF-6 | 8 s in the menu: 6% for the busiest thread at 60 pictures per second | Pass |
| CR40-13 | The game builds with `build.bat`, opens its window and passes all tests on Windows | EI-SW-1 | Automatic check on GitHub for every pull request (Windows, Java 17); a picture of the window is kept with the run | Pass |
| CR40-14 | A double click on the jar opens the game, also from a folder with a space in its name | EI-SW-1 | Opened on a Mac the way Finder does it | Pass |
| CR40-15 | Memory and speed with limits that follow the size of the screen | PERF-6 | Four computer players on Hard, maximized, Retina: 753 MB at most, light version 426 MB. 60 pictures per second on a 60 Hz display with 27% for the busiest thread; about 250 without the limit of the display | Pass |
| CR40-16 | The spider of the menu does not cover the options in a small window | EI-UI-1 | Failed first on Windows with 1024x768; fixed; `DesignPolishTest` | Pass |
| CR40-17 | Game history, statistics and the question list show every line as a card with places, levels and win rates as small pictures; an empty list says so | EI-UI-9, FR-5.07 | `CardTableTest`; pictures of all three screens, also in the smallest window | Pass |
| CR40-18 | A long history stays quick: with 10,000 games only the rows on the screen are drawn | EI-UI-9 | `CardTableTest` | Pass |
| CR40-19 | How to play has a picture for every rule and nothing is cut off in the smallest window | EI-UI-9 | Failed first: the right edge and one key text were cut; fixed. `CardTableTest`; pictures at 1180x692 | Pass |
| R-1 | Movement, captures, Double Blocks, safe squares and turns follow Features 3 and 4 | FR-3.01 to FR-4.10 | `RandomGamesTest`: 300 random games on each level, compared after every step with rules written separately from `Game`. It found one fault: after a question, a push or "3 steps back" the message told the full number of steps although the piece was stopped earlier. Fixed in T-22.12 | Pass |
| R-2 | Two players are on one square only if it is safe, and the message says so | FR-3.08, FR-4.02 | `RandomGamesTest`; on the 3D board a captured spider stays on the square until the mother spider takes it, 0.7 s at most at normal speed | Pass |
| R-3 | 10,000 saved games open within 2 s and a new one is saved within 1 s; 500 questions are read and changed within 1 s and one is chosen within 500 ms | PERF-1, PERF-4, PERF-5 | `LimitsTest` | Pass |
| R-4 | Each surprise comes as often as Table 3.2.4-A says | FR-4.08 | `LimitsTest`: 100,000 draws, each within 0.6 percentage points | Pass |
| R-5 | The newest jar opens no network connection | EI-CM-1, AVL-1 | `lsof` on the running game in the main menu, three starts: none | Pass |
| R-6 | The SRS agrees with itself and with the game | - | Read through on 29/12. Corrected: FR-4.02 now names the Start Square as protected, as the glossary and the game already did; EI-UI-1 names Resume Game | Pass |
| R-7 | Leaving a game while a piece walks to a Question square asks nothing over the menu | FR-5.12, FR-4.10 | Failed first: the question opened over the main menu; fixed. `QuestionAfterWalkTest` | Pass |
| R-8 | A pause at the moment a piece arrives keeps the question for later | FR-5.11, FR-4.10 | Failed first: the question opened in the paused game, which refuses the answer; fixed. `QuestionAfterWalkTest` | Pass |

## QA beyond the requirements (T-19.1, T-19.2)

| ID | Check | How | Result |
|---|---|---|---|
| QA-1 | On a computer set to Turkish, Medium games and questions load, and "ALI" and "Ali" count as the same name | `LocaleTest` (fails on the code before PR #94) | Pass |
| QA-2 | Every pull request and every change on `main` builds the jar, runs all JUnit tests and runs PMD | `.github/workflows/ci.yml`; green on #94 to #99 | Pass |

## CR-43: the dice (T-24.9)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR43-1 | Both dice are solid models with carved dots and real light; every value ends on the side the player sees | EI-UI-9 | `Board3DTest`, `DepthRenderTest`, pictures of a throw | Pass |
| CR43-2 | The dice fly past the player into a web over the board and show their values and the sum | EI-UI-9 | Filmed picture by picture, 6 x 4 on Hard and 5 on Easy | Pass |
| CR43-3 | No piece moves by itself before the dice have stopped | FR-3.14 | Failed first: the move began after 0.7 s and the dice need 0.95 s; fixed | Pass |

## CR-44: the mother spider catches with a web (T-24.10)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR44-1 | On a capture she stays in her corner, shoots a web, lifts the piece in it and throws it into its castle | EI-UI-11 | Two captures from different squares, filmed picture by picture | Pass |
| CR44-2 | The sounds still fit the moment of the catch and of the landing | EI-UI-10 | `SoundTest` | Pass |

## CR-45: who starts first (T-24.11)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR45-1 | Every player has the same chance to start | FR-1.10 | `TurnOrderTest`: 600 draws with 3 players, each starts between 150 and 250 times | Pass |
| CR45-2 | The others follow in their usual order, and nobody is drawn after the first roll | FR-1.10, FR-3.01 | `TurnOrderTest` | Pass |
| CR45-3 | The draw is shown on the board, and a computer that starts waits until it is over | FR-1.10 | Hard game with 4 computers in the real window: "Computer 4 starts!", first roll after 4.2 seconds | Pass |

## CR-46: the film when the game starts (T-24.12)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR46-1 | The mother spider comes up to the screen, then the menu appears | EI-UI-15 | Played in the real window: 7 seconds and a short fade; the film stays with its sound, a slow computer leaves pictures out | Pass |
| CR46-2 | Any key ends the film | EI-UI-15 | Key after 3.5 seconds, menu after 4.4 seconds | Pass |
| CR46-3 | Without the pictures the game still starts | EI-UI-15 | Started a build without them: the menu came up at once | Pass |
| CR46-4 | The film is sharp on a big screen (1920 x 1080) and no picture is left out | EI-UI-15 | Failed first: loading took 76 ms for a picture, there are 41. Corrected in T-24.20; 168 of 168 pictures shown. `OpeningTest` | Pass |

## CR-47 to CR-52: modes, characters and helpers (T-24.13)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR47-1 | A click on Computer takes the next of four characters | FR-1.11 | SetupViewTest; names and hint seen in the real window | Pass |
| CR47-2 | The characters play differently | FR-1.11 | Many simulated games: Spiderling almost never wins, the other three are close, Black Widow a little ahead | Pass |
| CR48-1 | Quick, Knockout and 2 against 2 end by their own rule | FR-1.12 | GameModeTest | Pass |
| CR48-2 | A mode that needs more players cannot be chosen | FR-1.12 | SetupViewTest: with 2 players it goes back to Classic | Pass |
| CR49-1 | Spider Sense counts the chances of the next roll | FR-5.18 | VisionTest | Pass |
| CR50-1 | The computer plays only for the person who stepped away | FR-5.19 | GameControllerTest | Pass |
| CR51-1 | When the time is over the computer does one action | FR-5.20 | GameControllerTest: nothing after 29 seconds, a roll after 30 | Pass |
| CR52-1 | Watch a game has all four characters | FR-1.13 | GameControllerTest | Pass |

## CR-53: the report of a game (T-24.14)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR53-1 | Every moment is shown again exactly as it was, and the game itself does not change | FR-5.21 | ChronicleTest compares every piece over 60 actions | Pass |
| CR53-2 | Chart, awards and replay | FR-5.21 | Real window with a game of 898 moments, four players, one Hebrew name | Pass |
| CR53-3 | Who would win? answers without stopping the screen | FR-5.21 | 200 games in 0.6 seconds, beside the screen; an answer for another moment is dropped | Pass |

## CR-54 and CR-55: practice and settings (T-24.15)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR54-1 | A mistake comes back until it was answered right twice in a row | FR-1.14 | ProgressTest and PracticeControllerTest | Pass |
| CR54-2 | Games that people only watched do not count for trophies | FR-1.14 | ProgressTest | Pass |
| CR54-3 | A broken progress file does not stop the game | FR-1.14 | ProgressTest with four broken files | Pass |
| CR55-1 | The choices are still there after a restart | FR-1.15 | SettingsTest | Pass |
| CR55-2 | Color letters stand beside the numbers | FR-1.15 | Seen in the real window: R1 to B4 | Pass |

## Explanations (T-24.17)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR56-1 | All 70 questions of the game have an explanation that fits the window | FR-4.11 | Automatic test | Pass |
| CR56-2 | A changed question or another right answer hides the old explanation | FR-4.11 | Automatic test | Pass |
| CR56-3 | Without the file, or with a broken one, the game goes on and only names the right answer | FR-4.11 | Automatic test | Pass |
| CR56-4 | The practice shows the reason only after the answer | FR-4.11, FR-6.09 | Automatic test | Pass |

## The queen's advice and mood (T-24.17)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR57-1 | The advice names a capture, the way out of the castle and the way home | FR-5.22 | AdviceTest | Pass |
| CR57-2 | The advice is always a legal move, and asking changes nothing in the game | FR-5.22 | AdviceTest, 6 games on Hard | Pass |
| CR57-3 | The button is there only while a person has a choice of pieces | FR-5.22 | Seen in the real window | Pass |
| CR58-1 | Captures make her angry step by step, and 30 quiet events calm her | FR-5.23 | AdviceTest | Pass |
| CR58-2 | The red light under her grows with her anger | FR-5.23 | Failed first: the light could not be seen. Corrected in T-24.19 and seen in the real window | Pass |

## Titles, tale and web map (T-24.18)

| ID | What was checked | Requirement | Result | Status |
|---|---|---|---|---|
| CR59-1 | The spider that captured most is the Fang; no title and no spider is named twice | FR-5.24 | TaleTest, 6 whole games | Pass |
| CR59-2 | A Hebrew name stands in front of its title | FR-5.24 | Failed first: the name went behind the title. Corrected | Pass |
| CR60-1 | The tale names the right winner and the right number of captures | FR-5.25 | TaleTest, 6 whole games | Pass |
| CR61-1 | The map counts every arrival; standing still, the castle and the home path do not count | FR-5.26 | TaleTest | Pass |
| CR61-2 | Choosing a moment brings the spiders back | FR-5.26 | ReportViewTest | Pass |
| R-9 | The Rules screen explains the ways to win, the helpers, the queen and the new keys | EI-UI-5 | Seen on the screen | Pass |

## Unusual input (T-24.8)

Every limit in the SRS was tried at its edge, one below and one above it, and with input nobody expects. The limits themselves held; these cases did not, and were fixed.

| ID | What was tried | Requirement | Result | Status |
|---|---|---|---|---|
| IN-1 | Names with vowel marks (Arabic shadda, Hebrew niqqud, Hindi) | FR-1.04 | Failed first: refused, although letters of any language are allowed; fixed. `SetupValidationTest` | Pass |
| IN-2 | A fraction or an emoji in a name, and a mark without a letter | FR-1.04 | Failed first: the fraction counted as a digit; fixed. `SetupValidationTest` | Pass |
| IN-3 | The same name with an accent typed in two ways | FR-1.04 | Failed first: two players could have the same name; fixed. `SetupValidationTest` | Pass |
| IN-4 | 15 and 16 rare letters, which Java stores in two places each | FR-1.04 | Failed first: 8 letters were already too long; fixed. `SetupValidationTest` | Pass |
| IN-5 | The widest names, 15 times W, Hebrew and Arabic, on the setup, game, end, history and statistics screens | FR-1.04 | Failed first: the end screen, the turn card and the list of players cut them; fixed. The history list still shortens them. `DialogsTest`, pictures | Pass |
| IN-6 | A computer set to Arabic or Persian writes the game time | FR-5.04 | Failed first: Arabic digits in the CSV file; fixed. `HistoryFileTest` | Pass |
| IN-7 | A question of 300 characters and answers of 100 without a single space | FR-6.06 | Failed first: a window up to 5829 pixels wide; fixed. `DialogsTest` | Pass |
| IN-8 | Import of a question file that is not saved as UTF-8 | FR-6.13 | Failed first: a technical message; now it says how to save the file. `QuestionManagementControllerTest` | Pass |

## Regression

The checks of Iterations 1 to 3 were run again through their JUnit tests: all 355 tests pass on `main`
(8ddb0e2), on the automatic check and on a Mac. The jar built from `main` with `build.sh` starts from
another folder and creates `data/questions.db` from `data/questions.csv` on the first start.

After CR-35 all 374 tests pass on the branch `feature/T-21.7-alive` on a Mac. The tests of the game screen use the flat board.

After CR-36 to CR-38 all 421 tests pass on the branch `feature/T-22.1-computer-players` on a Mac.

After CR-39 all 427 tests pass on the branch `feature/T-23.1-sound-depth` on a Mac.

## Figures

Figures 1 to 3 were taken before CR-35, so they show the earlier colors and the flat board.

- Figure 1: the main menu with Resume game (`figures/fig1_resume_game.png`).
- Figure 2: Question management, Most missed first, with the Asked and Right columns (`figures/fig2_question_stats.png`). The counts in this figure come from answers recorded by a test program, not from real players.
- Figure 3: the game screen during a walk, with the Mute button, here showing Sound on (`figures/fig3_walk_and_mute.png`).
- Figure 4: the 3D board on Hard, with the zoom buttons (1249 x 800 picture) (`figures/fig4_3d_board.png`).
- Figure 5: the mother spider throws a captured red spider home, from left to right and top to bottom (`figures/fig5_capture.png`). The position was set up by a test program.
