# JWeave hackathon roadmap

**Ship this first:** Draw a pattern → get instructions you can follow with
paper strips → play the same pattern as music. Music is the hook; the
physical weaving instructions are the main feature.

## Checkpoint 0 · On main

```text
WeaveCanvas clicks -> Board (0 = blank, 1 = filled)
                        |
                        +-> MusicGenerator -> Java Sound -> speakers [done]
                        |
                        +-> InstructionGenerator -> row steps -> UI  [next]
```

**Play Music** reads columns left to right. Filled cells are pentatonic
notes, higher rows give higher pitches, and the bottommost filled cell in
each column doubles as bass two octaves below. An empty column is a rest.
The drawing is unchanged. Run WeaveCanvas in Eclipse; draw a bottom-row
note, a blank column, then two stacked notes. Listen for a note with bass,
a pause, and a chord. Audio samples were tested without a speaker.

## Checkpoint 1 · Parallel work

| Owner | Start here | Done when |
| --- | --- | --- |
| **Ammar: backend** | Implement InstructionGenerator.java. Walk the grid top to bottom. For a first paper-weaving demo, read every row left to right, with a separate horizontal strip per row. Define 1 = strip over the vertical strip; 0 = under. Group neighboring identical moves into instructions like “over 2, under 1.” Keep Swing out of the generator. | A 3×2 grid with rows 110 and 001 yields “over 2, under 1” then “under 2, over 1.” Blank rows emit a full-width “under,” not no instruction. Test a rectangular grid, a checkerboard, and a row with one run. |
| **Teammate: studio** | Own studio/WeaveCanvas.java. Add a two-state legend and an Instructions button with a scrollable, read-only text area. Use the two example rows above as placeholder text so work can start before the engine is done. Keep Play Music accessible. | A new user can draw, tell what the colors mean, and open/close the instructions without losing the drawing. |

**Handoff:** Agree on `new InstructionGenerator(board).getInstructions()`
returning plain text. Regenerate when the button is clicked. Ammar edits
backend classes; teammate wires the API into the canvas. The music renderer
and the instruction generator should both read the same board, not each output.

## Checkpoint 2 · Weave one before adding features

- **Ammar:** Flag long over/under runs as loose spans, not invalid patterns.
  Explain what the app does not check; it is not a basket construction planner.
- **Teammate:** Add a small built-in checkerboard and Clear. Try the instructions
  on actual paper strips; mark the starting edge, then fix anything confusing.
- **Together:** On a fresh checkout, draw or load the checkerboard, generate
  instructions, weave at least two rows, and play the pattern on a machine with
  speakers. Record that flow for the submission. Cut stretch work if this
  is not ready.

## Checkpoint 3 · Stretch: Make It Musical

**Ammar owns the algorithm.** Build a second arrangement from a snapshot of
the board. Leave the original drawing, weave instructions, and original Play
button alone.

1. Convert active columns to note lists. Keep empty columns as rests.
2. Shuffle the active columns with a seed. Try a handful of permutations
   (e.g. 16) and score them: prefer smaller jumps between adjacent melody
   notes and a closing move toward C if the pattern contains a C. Use the
   existing pentatonic pitches and compute bass from each rearranged step.
3. Test that the same board and seed produce the same result, that no notes
   are lost, that rests stay put, and that the board is unchanged. Test a
   blank and a one-column pattern too. This is a musical heuristic, not a
   guarantee every drawing sounds great.

**Teammate owns the control.** Add a separate **Make It Musical** button once
the backend is ready. It should play the new arrangement without recoloring
the canvas. If there is time, add a playhead or a tiny before/after preview.
