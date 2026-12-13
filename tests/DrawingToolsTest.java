import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.studio.MelodifyCanvas;

public class DrawingToolsTest {
    private static void event(MelodifyCanvas canvas, int id, int x, int y, int button) {
        int modifiers = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
        canvas.dispatchEvent(new MouseEvent(canvas, id, System.currentTimeMillis(), modifiers, x, y, 1, false, button));
    }
    private static void drag(MelodifyCanvas c, int x1, int y1, int x2, int y2) {
        event(c, MouseEvent.MOUSE_PRESSED, x1, y1, MouseEvent.BUTTON1);
        event(c, MouseEvent.MOUSE_DRAGGED, x2, y2, MouseEvent.NOBUTTON);
        event(c, MouseEvent.MOUSE_RELEASED, x2, y2, MouseEvent.BUTTON1);
    }
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                MelodifyCanvas canvas = new MelodifyCanvas();
                canvas.setSize(944, 454); // 30-pixel cells, grid begins at (42, 2).
                Field toolsField = MelodifyCanvas.class.getDeclaredField("drawingTools");
                Field boardField = MelodifyCanvas.class.getDeclaredField("board");
                toolsField.setAccessible(true); boardField.setAccessible(true);
                JComboBox<?> tools = (JComboBox<?>) toolsField.get(canvas);
                Board board = (Board) boardField.get(canvas);
                tools.setSelectedIndex(1);
                drag(canvas, 43, 3, 103, 63); // 3x3 outline
                short color = board.getBoard()[0][0];
                if (color == 0 || board.getBoard()[1][1] != 0 || board.getBoard()[2][2] != color)
                    throw new AssertionError("rectangle outline");
                tools.setSelectedIndex(3);
                drag(canvas, 43, 3, 103, 63); // select rectangle
                drag(canvas, 43, 3, 73, 3); // overlap by two columns
                if (board.getBoard()[0][0] != 0 || board.getBoard()[0][1] != color || board.getBoard()[2][3] != color)
                    throw new AssertionError("selection move");
                java.lang.reflect.Method undo = MelodifyCanvas.class.getDeclaredMethod("undo"); undo.setAccessible(true);
                undo.invoke(canvas);
                if (board.getBoard()[0][0] != color || board.getBoard()[0][3] != 0)
                    throw new AssertionError("undo move");
                tools.setSelectedIndex(2);
                drag(canvas, 193, 3, 253, 63);
                if (board.getBoard()[0][6] == 0 || board.getBoard()[1][6] != 0)
                    throw new AssertionError("ellipse outline");
                System.out.println("Drawing, overlapping move, and undo passed");
            } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
        });
    }
}
