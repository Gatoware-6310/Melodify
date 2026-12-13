# Melodify
### Made in 2 days, by Gatoware and KoH for the hackpeel hackathon

## Eclipse setup

Use Eclipse IDE with Java Development Tools (JDT) and a JDK supported by your
Eclipse version. Open an Eclipse workspace outside the repository folder. Each
person uses their workspace's default Java installation.

1. From the repository root, create the local project files once.

   macOS, Linux, or Git Bash

   ```sh
   cp -n eclipse/project.xml .project
   cp -n eclipse/classpath.xml .classpath
   ```

   Windows PowerShell

   ```powershell
   if (!(Test-Path .project)) { Copy-Item eclipse/project.xml .project }
   if (!(Test-Path .classpath)) { Copy-Item eclipse/classpath.xml .classpath }
   ```

2. In Eclipse, choose **File > Import > General > Existing Projects into
   Workspace**. Select the repository root, leave **Copy projects into workspace**
   unchecked, and import **JWeave** (the Eclipse project name).
3. Open `src/xyz/gatoware/melodify/studio/MelodifyCanvas.java` and choose **Run As > Java Application**.
   Click or drag to draw notes, choose an **Instrument**, then click **Play**.
   You can also move through the grid with the arrow keys and toggle a note with
   Space. Columns play from left to right, with empty columns playing as rests.
   The lowest filled cell in each column also plays a bass note two octaves down.
   All grid sizes span the same playable pitch range; on taller grids, neighboring
   rows can play the same note. Note labels appear to the left of the grid.
   Choose a quick color or use **Tile color** for
   a custom color. Click an empty tile to add a note, a differently colored tile
   to recolor it, or a tile in the selected color to erase it. The Tool menu also
   offers outlined rectangles and ellipses, plus Fill to color a connected area.
   Use Select / move to drag a selection,
   then drag inside it to move its colored notes; moved notes replace notes at
   their destination. Undo reverses each edit; Ctrl+Y or Ctrl+Shift+Z redoes it. Saved PNGs retain
   tile colors and use transparency for empty cells. Opening an image that does
   not match the grid dimensions fits it into the center of the grid at up to 62.5% of its width and height, leaving
   room for Melodify; saved grids reopen exactly when their dimensions match.

Git ignores the local Eclipse files and compiled output. The templates in
`eclipse/` are shared so each collaborator can set up the project after cloning.

## Next steps

See the [hackathon roadmap](docs/roadmap.md) for owners, handoffs, and demo checkpoints.
