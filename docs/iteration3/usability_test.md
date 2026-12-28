# Usability test (T-15.4, EI-UI-5)

Requirement EI-UI-5: in a test with 5 first-time users, at least 4 shall complete game setup within
2 minutes without help.

Run by the product owner, Bothyna Hakroush, on the final jar. The participants agreed to have their first names in this file.

Participants: Noor, Lama, Aya, Ahmad and Mohammad.

## How

1. The user has never seen the game. Open it at the main menu.
2. Say only: "Start a game for 3 players on Medium. Choose names and colors for everyone."
3. Start a stopwatch when the user first touches the mouse. Stop it when the game screen opens.
4. Do not help. Write down where the user hesitated or what they asked.
5. Afterwards, ask: "What was the hardest part?"

A user passes if the game screen opens within 2:00 without help.

## Results

| User | Participant | Time (m:ss) | Help needed? | Passed? | Notes |
|---|---|---|---|---|---|
| U1 | Noor | 1:33 | No | Yes | Had never seen the game. Needed some time to figure the game out. |
| U2 | Lama | 1:10 | No | Yes | Had never seen the game. Hardest part: the player rows only appear after the number of players is chosen, so at first she was not sure where to enter the names. |
| U3 | Aya | 2:25 | No | No | Had never seen the game. Finished without help, but after the 2:00 limit. |
| U4 | Ahmad | 1:20 | No | Yes | Had never seen the game. Hardest part: a color another player chose is greyed out, and he was not sure why he could not click it or whether two players may share a color. |
| U5 | Mohammad | 1:05 | No | Yes | Had never seen the game. Hardest part: Start game is on the "Your game" card on the right; he looked for it at the bottom of the page first. |

Result: 4 of 5 passed (EI-UI-5 needs at least 4), so **EI-UI-5 is met**. Average time 1:31 (from 1:05 to 2:25).

The test was done remotely: each participant got the jar and a short test page that gave the task, timed them from Start until they reached the game screen, and asked whether anyone helped them and what was hardest. They sent the result back to the product owner.

What we changed after the test:

Each of three testers named a different hardest part of the New game screen, so we fixed all three (T-15.5, #79):

- Lama did not see where the names go, because the player rows appeared only after choosing the number of players.
  Now the rows for Player 1 and Player 2 are shown greyed out from the start, with "Choose the number of players first.
  Then type a name and pick a color for each player."
- Ahmad was not sure why some colors were greyed out, or whether two players may share one. Step 3 now says
  "Each player needs their own color. A color another player took is greyed out."
- Mohammad looked for Start game at the bottom of the page. There is now a second Start game button under the players,
  besides the one on the Your game card. (Since 28/12 it is the only one: two looked like a mistake.)

Aya passed the 2:00 limit without saying where she lost time; Noor needed some time to figure the game out.
Both match the same screen, so the fixes above should help them too. We did not run the test again after the fixes.
