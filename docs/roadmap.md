# Melodify roadmap: turn pixel art into music

**Ship this:** Draw pixel art, press **Play Music** to hear a literal version,
then press **Make It Musical** to hear an arranged version of the same drawing.

```text
Pixel canvas -> Board -> note steps -> Play Music (original)
                                   -> arranger -> Make It Musical
```

## 0. Working baseline

Run `MelodifyCanvas` in Eclipse. Each column is a step in time. Higher lit pixels
play higher notes in a pentatonic scale, the lowest lit pixel adds bass two
octaves down, and empty columns are rests. The existing Play Music button
leaves the drawing untouched.

## 1. Work in parallel

| Owner | Start here | Done when |
| --- | --- | --- |
| **Ammar: music backend** | In `MusicGenerator`, separate “read the board into note steps” from “turn the steps into sound.” Then implement the arranger. Make it deterministic for a given seed and keep the original Play path. | Tests show both play modes use the same notes, the same seed gives the same output, rests remain in place, and neither path changes the drawing. |
| **Teammate: canvas and controls** | In `studio/MelodifyCanvas.java`, add click-and-drag drawing, Clear, and a built-in demo pattern. Add a separate Make It Musical button once the backend is ready. | A first-time user can load or draw a pattern and switch between both play modes without the art changing. |

**Handoff:** Keep `MusicGenerator.play(Board)` for the existing button.
Ammar adds `MusicGenerator.playArranged(Board, long seed)` with the same return
type and error handling. Teammate wires it into the canvas and stops the previous
clip before either mode starts.

## 2. Make It Musical

1. Keep each nonempty column's notes together as a chord, and leave rests where
   they are. Try the original order plus 16 seeded shuffles of the active steps.
2. Pick the candidate with fewer big jumps between adjacent top notes and
   smoother bass motion. Give a small bonus for ending on C if the drawing
   contains a C. Reuse the same synthesizer.
3. Test a blank grid, one chord, and a pattern with rests and big leaps. A good
   original can win. Aim for a smoother result, not a promise that every drawing
   sounds great.

## 3. Demo checkpoint

On a clean checkout with speakers, load the demo pattern, play it raw, then play
the arranged version without editing the canvas. Show the difference in one
short recording. Only add tempo, a moving playhead, or WAV export after that
works.
