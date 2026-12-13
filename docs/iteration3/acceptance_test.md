# Iteration 3 acceptance test (T-0.4)

Product owner: Bothyna Hakroush. Goal of Iteration 3 (SDP): the full system. This list checks
US-10 to US-13, and the features added in SRS 1.4 to 1.7 (CR-24 to CR-31), against the SRS. US-15 (system tests) is the tests file, `iteration3_tests_Spider.docx`.

How we ran it: the real screens and controllers of the application, with a new questions database
filled from `data/questions.csv` and an empty `data` folder for the administrator. Each check was
done on the screen (the figures are in the system report) and is also kept as a JUnit test, so it is
run again on every change. Where a check needs a fixed roll or position (for example "the die shows 5"),
it is set in the Model, so the result does not depend on luck.

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| US-10.1 | A surprise square picks exactly one outcome, with the chances of Table 3.2.4-A | FR-4.08 | `Surprise.draw` over 0-99 (WB-02, BB-01) | Pass |
| US-10.2 | Push an opponent: the player chooses an opponent on the screen | CR-06 | Figure 19; `PushOpponentTest` | Pass |
| US-10.3 | The opponent's leading piece goes back half the Normal die, rounded up (5 gives 3) | CR-06 | `PushOpponentTest` (1 to 6) | Pass |
| US-10.4 | Going back stops at the start square, a Double Block stops it, landing on a piece captures it | CR-10, CR-02, FR-3.08 | `PushOpponentTest`; going back past a Double Block in `MoveTest` | Pass |
| US-10.5 | No opponent piece on the board: the message says so and the turn passes | CR-06 | `PushOpponentTest` | Pass |
| US-11.1 | The first time, Question management asks to create the administrator | FR-6.01 | Figure 21; `LoginControllerTest` | Pass |
| US-11.2 | A password needs 8 characters with a letter and a digit, typed twice the same | FR-6.01 | `AdminAuthTest`, `LoginControllerTest` | Pass |
| US-11.3 | The password is not in the file in readable form | FR-6.03 | `data/admin.csv` holds a salt and a PBKDF2 hash | Pass |
| US-11.4 | Wrong name and wrong password get the same message | FR-6.02 | Figure 22; `LoginControllerTest` | Pass |
| US-11.5 | The fifth wrong login blocks for 5 minutes, also for the right password | FR-6.02 | `AdminAuthTest` with a test clock | Pass |
| US-11.6 | Log out, or 10 minutes without activity, ends the session | FR-6.03 | `QuestionManagementControllerTest` with a test clock | Pass |
| US-11.7 | Players have no way to list or change the questions without logging in | FR-6.09 | The only way in is the login; the question dialog never shows the answer first | Pass |
| US-12.1 | Question management shows every field of every question | FR-6.04 | Figure 23 | Pass |
| US-12.2 | Show filters by level | FR-6.04 | `QuestionManagementControllerTest` | Pass |
| US-12.3 | Add, edit, cancel an edit, and delete after confirmation | FR-6.05 | Figure 24; `QuestionManagementControllerTest` | Pass |
| US-12.4 | Every rule of FR-6.06 is checked and each problem is listed | FR-6.06 | Figure 24; `QuestionRulesTest` | Pass |
| US-12.5 | A delete that leaves a level with 9 questions is refused | FR-6.07 | `QuestionLogTest`, `QuestionManagementControllerTest` | Pass |
| US-12.6 | The bank has at least 40 questions, 10 per level, on the six course topics | FR-6.07, CR-23 | 70 questions: 24 easy, 24 medium, 22 hard; `CsvFilesTest` | Pass |
| US-12.7 | A change is saved in the database, stays after a restart, and a failed save changes nothing | FR-6.08, CR-22 | `QuestionDatabaseTest` | Pass |
| US-12.8 | Each add, edit and delete is in the change log with time, administrator, id, before and after | FR-6.10 | `data/question_log.csv`; `QuestionLogTest` | Pass |
| US-13.1 | Pause stops the timer and turns down every action until Resume | FR-5.11 | Figure 20; `GameStateTest.aPausedGameAcceptsNothingButResume`, `GameViewTest` | Pass |
| US-13.2 | Quit to menu and closing the window ask first; a left game is not saved | FR-5.12 | Code review of #53, then by hand on the final jar on Windows 11 (Mahmoud): Quit to menu and closing the window both ask first, and No keeps the game | Pass |
| US-13.3 | The history can be sorted by date (both ways) and by difficulty (both ways) | FR-5.10 | Figure 25; `HistoryOrderTest` | Pass |

Added after SRS 1.4 to 1.7 (Product Owner approval of CR-24 to CR-27 in #69, CR-28 and CR-29 in #75, CR-30 in #83 and CR-31 in #88):

| ID | Check | SRS | How | Result |
|---|---|---|---|---|
| NF-1 | Player statistics shows games, wins, win rate, top-3 places and fastest win for each player, most wins first | FR-5.13 | Figure 27; `PlayerStatsTest`, `StatsViewTest` | Pass |
| NF-2 | The same name with other capitals counts as one player; an empty history says so | FR-5.13 | `PlayerStatsTest`, `StatsViewTest` | Pass |
| NF-3 | Search keeps only the questions with every word typed, in the text, an answer or the topic, together with Show | FR-6.11 | Figure 28; `QuestionManagementControllerTest` | Pass |
| NF-4 | Change password needs the right current password, the FR-6.01 rule and a different password; after it, only the new one logs in | FR-6.12 | `AdminAuthTest` (AA-13 to AA-15), `QuestionManagementControllerTest` | Pass |
| NF-5 | A question shows the time left from 0:30; at 0:00 it counts as wrong and the piece moves back | FR-4.10 | Figure 29; `QuestionTimerTest`, `QuestionSquareTest` | Pass |
| NF-6 | Answering before 0:00 stops the countdown, and only the first answer counts | FR-4.10 | `QuestionTimerTest` | Pass |
| NF-7 | Export saves every question in the columns of `data/questions.csv` and asks before replacing a file | FR-6.13 | Figure 30; `QuestionTransferTest`, `QuestionManagementControllerTest` | Pass |
| NF-8 | Import adds valid rows with new IDs, skips repeated texts, and lists each skipped row with its line and reason; a wrong file adds nothing | FR-6.13 | `QuestionTransferTest`, `QuestionManagementControllerTest` | Pass |
| NF-9 | Esc goes back on every screen; in a game it asks first, like Quit to menu | FR-5.14 | `KeyboardTest` | Pass |
| NF-10 | The push dialog numbers the opponents and the number keys choose them; the menu works with the arrows and Enter; How to play lists the keys | FR-5.14 | Figure 31; `KeyboardTest` | Pass |
| NF-11 | The board, pieces and dice look 3D; the layout is the same, pieces are picked by clicking their square or with the keys 1 to 4 as before | EI-UI-9 | Figures 32 and 33; `DepthRenderTest` | Pass |
| NF-12 | With exactly one movable piece it moves by itself after the roll; with a choice nothing moves until the player picks; Pause stops it | FR-3.14 | `GameControllerTest` | Pass |

The Iteration 1 and Iteration 2 checks (`docs/iteration1`, `docs/iteration2/acceptance_test.md`) were run
again through their JUnit tests; all 301 tests pass.

The final jar was started by double click on Windows 11 and from another folder on macOS (T-0.8).
