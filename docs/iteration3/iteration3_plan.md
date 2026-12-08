# Iteration 3 plan

Iteration 3 runs from 07/12/2026 to 20/12/2026 (Exercise 6). It is the last iteration: every screen has to work, and the jar has to run.

## Roles

Roles rotate every iteration (SDP 5.2.1). Everyone still writes code.

| Role | Iteration 1 | Iteration 2 | Iteration 3 |
|---|---|---|---|
| Scrum Master | Nadin Harshuk | Bothyna Hakroush | Mahmoud Mokary |
| Product Owner | David Koliev | Mahmoud Mokary | Bothyna Hakroush |

Hand-over (risk R-06) at the planning meeting on 08/12: Bothyna passes the scrum report and the merge routine to Mahmoud. Mahmoud passes the SRS change log and the acceptance checklist to Bothyna.

Change from the SDP: the SDP named Nadin as Product Owner for Iteration 3. Bothyna takes the role instead, because she has never been Product Owner and Nadin already had a role in Iteration 1. Nadin agreed at the planning meeting. The scrum report records the change.

What each role does in Iteration 3:

| Job | Iteration 2 | Iteration 3 |
|---|---|---|
| Keeps the scrum report and commits its updates | Bothyna | Mahmoud |
| Merges every approved PR on GitHub | Bothyna | Mahmoud |
| Runs the scrum meetings | Bothyna | Mahmoud |
| Writes the SRS changes (SRS 1.3) | Mahmoud | Bothyna |
| Acceptance check of the user stories | Mahmoud | Bothyna |
| Usability test (EI-UI-5) | – | Bothyna |

The scrum report's Role column follows this: Mahmoud's role rows say "Scrum master", Bothyna's say "Product owner", and coding tasks say "Developer".

## Goal

Full system (SDP, Iteration 3): US-10 to US-13 and US-15.

- US-10: Surprise squares. The "push an opponent" surprise (CR-06) still does nothing in the code.
- US-11: Secure administrator login (FR-6.01 to 6.03, 6.09, SEC-1).
- US-12: Question management with validation and a change log (FR-6.04 to 6.08, 6.10).
- US-13: Pause, quit with confirmation, history sorting (FR-5.10 to 5.12; CR-11, CR-12).
- US-15: System tests (the tests file) and a usability test with 5 users (EI-UI-5).
- US-14 (design patterns) was done in Iteration 2.

Exercise 6 also asks for:

- The questions in a database.
- A new tests file with white-box, black-box and unit tests.
- The questions file finished at 40 questions.

## Where we start

- Already in the code:
  - every game rule on all three levels;
  - questions, the end screen and history;
  - the four design patterns;
  - PausedState in the Model;
  - 140 JUnit tests.
- Missing:
  - Login and question management. The menu button shows "comes in Iteration 3".
  - The push-opponent surprise.
  - A Pause button, and a confirmation before quitting or closing the window.
  - History sorting.
- The questions are in `data/questions.csv`. This has to become a database.
- The SRS (DC-4) says "local files, no database server". An embedded database (one file, no server) fits that. The PO records this in the SRS as CR-22.

## Tasks

| ID | Story | Task | SRS | Owner | Review |
|---|---|---|---|---|---|
| T-10.1 | US-10 | Push an opponent: ChoosingOpponentState, pick the opponent on the screen, half the Normal die rounded up, backward-move rules | FR-4.08, Table 3.2.4-A, CR-06 | Bothyna Hakroush | L2 |
| T-11.1 | US-11 | Administrator model: first-time setup, hashed password, 5 failed logins block for 5 minutes, session ends on logout or after 10 minutes | FR-6.01–6.03, SEC-1 | Mahmoud Mokary | L2 |
| T-11.2 | US-11 | Login screen and first-time "create administrator" screen, opened from Question Management | FR-6.01, 6.02, EI-UI-1 | David Koliev | L1 |
| T-12.1 | US-12 | Questions database: embedded database, QuestionRepository, move the CSV questions in, a failed save leaves the bank unchanged | FR-6.08, DC-4 (CR-22) | David Koliev | L2 |
| T-12.2 | US-12 | Question management screen: list all fields, filter by difficulty, add, edit, cancel, delete with confirmation | FR-6.04, 6.05, 6.09 | Nadin Harshuk | L1 |
| T-12.3 | US-12 | Question validation and change log: invalid questions rejected, at least 10 per level, every add/edit/delete logged | FR-6.06, 6.07, 6.10 | Mahmoud Mokary | L2 |
| T-13.1 | US-13 | Pause and Resume button (uses PausedState), confirmation for Quit to menu and for closing the window | FR-5.11, 5.12, CR-11, CR-12 | Nadin Harshuk | L1 |
| T-13.2 | US-13 | Sort the history by date or difficulty | FR-5.10 | David Koliev | L1 |
| T-15.1 | US-15 | White-box tests: 2 per member, with the code, control flow graph, coverage type, one test case and its path | Exercise 6, 2a | Each member | – |
| T-15.2 | US-15 | Black-box tests: 2 per member, with the full requirement, equivalence classes and one test case | Exercise 6, 2b | Each member | – |
| T-15.3 | US-15 | Unit tests: each member picks one class and writes at least 10 JUnit tests, plus the results table | Exercise 6, 2c | Each member | L1 |
| T-15.4 | US-15 | Usability test with 5 first-time users: at least 4 finish setup within 2 minutes | EI-UI-5 | Bothyna Hakroush (PO) | – |
| T-0.9 | – | Questions file: 7 new questions each, 40 in total, covering development methods, requirements, surveys, architecture, testing and maintenance; also added to the game database | Exercise 6, 5 | Each member | L1 |
| T-0.3 | – | Scrum meetings, scrum report, merges | – | Mahmoud Mokary (SM) | – |
| T-0.4 | – | Acceptance check for US-10 to US-13 | – | Bothyna Hakroush (PO) | L1 |
| T-0.5 | – | SRS 1.3: CR-22 (questions in an embedded database), CR-06 wording matches the code, the change of Product Owner | – | Bothyna Hakroush (PO) | L1 |
| T-0.6 | – | Tests file (iteration3_tests_Spider): each member writes their own tests, put together by Nadin | – | All, put together by Nadin | L1 |
| T-0.7 | – | System report: add login, question management, pause and quit, sorting; how we tested | – | David Koliev | L1 |
| T-0.8 | – | Run the JAR on two computers (R-03, DC-6) | – | Mahmoud Mokary | – |

### Who tests what (T-15)

Each member tests their own code, so the personal grade matches the work:

| Member | White-box (2) | Black-box (2) | JUnit class (10+) |
|---|---|---|---|
| Bothyna Hakroush | the push-opponent steps (half the die, rounded up); `Surprise.draw` | FR-4.08 push-opponent outcome; FR-1.04 player names | `GameHistory` |
| Mahmoud Mokary | the login lockout check; the password check | FR-6.02 failed logins; FR-6.06 question validation | `AdminAuth` (new) |
| David Koliev | `Route` next square on the ring; the database save that keeps the old bank on failure | FR-5.10 history sorting; FR-6.08 saving questions | `OuterBoard` |
| Nadin Harshuk | the question filter by difficulty; question picking without repeats (FR-4.07) | FR-5.11 pause; FR-6.07 at least 10 per level | `QuestionBank` |

The course suggests code or requirements with at most 5 logical operations (conditions, choices or loops), so every pick above is a single method or a single requirement.

## Open question for the TA

Which database is expected? Our plan is SQLite: one file in `data/`, no server, and the driver goes inside the jar. If the course expects another one (for example MS Access), we only change T-12.1. Bothyna (PO) asks the TA on 08/12.

## Dates

| Date | Milestone |
|---|---|
| 08/12 | Planning meeting, hand-over, ask the TA about the database |
| 11/12 | Model tasks merged (T-10.1, T-11.1, T-12.1) |
| 14/12 | Screens merged (T-11.2, T-12.2, T-12.3, T-13.1, T-13.2); 40 questions |
| 16/12 | Code freeze; tests pass; tests file drafted |
| 18/12 | Acceptance check, usability test, jar on two computers, reports ready |
| 20/12 | Submit before 23:59 |

## Everyone commits every week (DC-5)

The SRS (DC-5) says every member commits to GitHub every week. In Iteration 2 that slipped: Nadin and Mahmoud had no commits after 22/11, and Bothyna had 21 of the 49 commits. In Iteration 3 every member has their own branch and PR in both weeks, and every commit is made under that member's own GitHub account:

| Member | Week 1 (07–13/12) | Week 2 (14–20/12) |
|---|---|---|
| Bothyna Hakroush | T-0.5 SRS 1.3, T-10.1 push opponent | 7 questions, JUnit `GameHistory`, white/black-box tests, acceptance and usability test |
| Mahmoud Mokary | Scrum report rows, T-11.1 administrator model, T-12.3 validation and log | 7 questions, JUnit `AdminAuth`, white/black-box tests, final scrum report |
| David Koliev | T-12.1 questions database, T-11.2 login screen | T-13.2 history sorting, 7 questions, JUnit `OuterBoard`, white/black-box tests, system report |
| Nadin Harshuk | T-13.1 pause and quit, T-12.2 question management screen | 7 questions, JUnit `QuestionBank`, white/black-box tests, tests file |

The Scrum Master checks this every Sunday in the scrum meeting: `git shortlog -sn --since=<last Sunday>` on main.

## Way of working

Same as Iterations 1 and 2:

- One branch per task in HarshukNadin/ludo_spider.
- One PR per task, with the task ID in the title.
- Another member approves. L2 tasks need two reviewers.
- The Scrum Master (Mahmoud) merges, from his own GitHub account.
- Definition of Done: SDP 5.3.4, including Javadoc on public methods.

## What we submit

One zip, like Iteration 2:

- `iteration3_Spider/`: the code, the JUnit tests, the questions database and the jar.
- `iteration3_scrumReport_Spider.xlsx`: the same file, continued.
- `iteration3_report_Spider.docx`: the same system report, continued.
- `iteration3_tests_Spider.docx`: new.
