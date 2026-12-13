import java.awt.Color;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.studio.MelodifyCanvas;

public class FillToolTest {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                MelodifyCanvas canvas = new MelodifyCanvas();
                canvas.setSize(944, 454);
                Field toolsField = MelodifyCanvas.class.getDeclaredField("drawingTools");
                Field boardField = MelodifyCanvas.class.getDeclaredField("board");
                toolsField.setAccessible(true); boardField.setAccessible(true);
                JComboBox<?> tools = (JComboBox<?>) toolsField.get(canvas);
                Board board = (Board) boardField.get(canvas);
                Method colorId = MelodifyCanvas.class.getDeclaredMethod("colorId", Color.class);
                colorId.setAccessible(true);
                short barrier = (short)colorId.invoke(canvas, Color.RED);
                for (int y = 0; y < 15; y++) board.setPixel(1, y, barrier);
                tools.setSelectedIndex(4);
                canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0,
                        InputEvent.BUTTON1_DOWN_MASK, 43, 3, 1, false, MouseEvent.BUTTON1));
                short filled = board.getBoard()[0][0];
                if (filled == 0 || filled == barrier || board.getBoard()[14][0] != filled
                        || board.getBoard()[0][1] != barrier || board.getBoard()[0][2] != 0)
                    throw new AssertionError("fill crossed a boundary or missed a tile");
                Method undo = MelodifyCanvas.class.getDeclaredMethod("undo"); undo.setAccessible(true); undo.invoke(canvas);
                if (board.getBoard()[0][0] != 0 || board.getBoard()[0][1] != barrier)
                    throw new AssertionError("undo did not restore fill");
                for (KeyStroke key : new KeyStroke[] {
                        KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK),
                        KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK) }) {
                    Object action = canvas.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(key);
                    if (!"redo".equals(action)) throw new AssertionError("redo shortcut missing: " + key);
                    canvas.getActionMap().get(action).actionPerformed(null);
                    if (board.getBoard()[0][0] != filled) throw new AssertionError("redo did not restore fill");
                    undo.invoke(canvas);
                }
                Method fill = MelodifyCanvas.class.getDeclaredMethod("fillRegion", int.class, int.class, short.class);
                fill.setAccessible(true);
                fill.invoke(canvas, 2, 0, barrier);
                canvas.getActionMap().get("redo").actionPerformed(null);
                if (board.getBoard()[0][0] != 0) throw new AssertionError("new edit did not clear redo");
                System.out.println("Fill, undo, redo shortcuts, and redo branching passed");
            } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
        });
    }
}
