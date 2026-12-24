---
name: review
description: Run a spaced-repetition review session on the cards that are due (short-answer, multiple-choice and coding cards from lessons). Use when the learner says /review, asks what is due, or wants to practise or refresh earlier topics.
argument-hint: [topic-slug] [--limit N] [--budget MIN]
---

# Review session

Reviews test recall of prepared cards, grade honestly against the committed key, and reschedule. They do not teach new material. Keep it brisk and conversational.

## Start

1. `python3 scripts/srs.py due --json` (add `--topic <slug>`, `--limit N` or `--budget MIN` if asked). The default selection fits the configured time budget (`reviewMinutes`, 10 by default), oldest due first; deferred cards keep their due dates and are listed. Do not ask the learner for a budget. Long coding cards are placed last: offer them if time allows.
2. If nothing is due: say so, show `python3 scripts/srs.py forecast --days 7`, offer to review ahead of schedule (an early success does not accelerate the schedule) or stop.
3. Mirror to a dated review note: `python3 scripts/state.py log-target "<reviewsDir>/<today> review.md"` (reviewsDir from `learn.config.json`).
4. Say how many cards, which topics, roughly how long. Paused topics are out of the reviews: do not offer them unless the learner asks (`python3 scripts/srs.py unpause <slug>` brings one back). If the learner wants to put a topic aside: `python3 scripts/srs.py pause <slug> --reason "..."`.

## For each card, one at a time

Use the `ask_text` the `due --json` output gives you: it already picks the variant asked least recently, puts code in a fenced block and letters the options with "I don't know" last. If a card builds on an earlier question, `ask_text` starts with a *Builds on an earlier question:* line; keep it, and the earlier card is ordered first. If you notice a card that only makes sense after another question and has no such line, link it: `python3 scripts/srs.py link <id> --follows <earlier id> [--context "one-line recap"]`. Before pasting, reread it for a term the learner could read two ways or a part whose expected form is unclear ("block 3", "the launch line"); make that wording exact in what you paste (the teach skill's "Writing" rules) without changing what is asked. If the setup is packed into one long sentence, split it the same way: setup first in short sentences, then one thing per numbered part. Paste it, end the turn, wait.

- **short**: grade against the stored answer and required points. Quality: 5 complete and precise, 4 correct with a small gap or hesitation, 3 core present and every required point met but a minor point missing, 2 wrong or missing a required point, 1 wrong, 0 blank or "I don't know". Give feedback as below.
- **why** (a short card whose `kind` is `why`): grade the idea, not the details. Pass = the problem it solves and what goes wrong without it, in the learner's own words. Missing syntax, names or numbers cost no grade; mention them as extras at most.
- **mcq**: 5 if right, 2 if wrong, 0 for "I don't know". Give feedback as below: why the right option is right and, if they picked a wrong one, what flaw in that option makes it wrong.
- **code**: show the task summary and folder. Ask for a fresh file inside that folder (`retry-<today>.c`) or, if time is short, an explanation of the approach (that is different evidence; grade it as an explanation, at most 4). When they say done: `python3 scripts/exercise.py check <folder> --file retry-<today>.c`. Passing runs do not prove race-freedom: ask what synchronizes what.

**Feedback after each answer** (short and mcq; for code, after the check). Aim for about 4-8 lines, never a re-lesson:

1. **Verdict** in a few words plus the 0-5 grade you will record, on one line: "Mostly right · 3/5". Always show the number; the learner wants to see it and dispute it with `regrade`. Say the grade before running `grade`, and use the same number.
2. **What you got right**: name the specific points their answer hit, quoting their own words where it helps.
3. **What was missing or off**: each gap in one sentence with *why it matters* (what goes wrong or gets confused without it). Separate gaps the question asked for from useful extras it did not ask for; label extras as extras, they cost no grade.
4. **Model answer**: the key's answer, condensed to two or three sentences.
5. If the answer showed a likely misconception, name it in one line ("this mixes up X and Y").

Then one command: `python3 scripts/srs.py grade <id> <q> --kind review --variant <variant> [--assisted] [--missing-required] [--note "..."]`. `--assisted` when you had to hint; `--missing-required` when a required point was missing; either caps the quality at 2, which is the documented meaning of 3+. A card whose key was corrected (`needs a fresh check` in `due`) is asked normally; its old attempts no longer count.

If the learner thinks a grade was too harsh ("make that a 4"), use the `regrade` skill: `python3 scripts/state.py regrade 4 --reason "..."` corrects the last grade and replays the card's schedule.

Never reveal the answer before the learner answers or gives up. If a wrong answer exposes a misconception likely to recur, append one dated line to `<stateDir>/learner-notes-archive.md` (stateDir from `learn.config.json`; create it if missing). `LEARNER.md` "Standing notes" holds only about 10 recurring patterns: reword one if it no longer fits, add one when the same thing has gone wrong in at least three places, remove one that has gone right several reviews in a row, and tell the learner when you do. The 0-5 grade is shown; flags, card ids, intervals and scheduling are not.

## Finish

1. Summarise: cards reviewed, what to revisit. Suggest a re-teach only when a card scored 0-2 twice in a row (`python3 scripts/srs.py history <id>`).
2. `python3 scripts/srs.py stats`: when the next batch is due.
3. `python3 scripts/state.py log-target --clear`, or `python3 scripts/state.py resume <slug>` if a lesson topic is active.
