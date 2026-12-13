import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.imageio.ImageIO;
import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.bitmap.BitmapToBoard;

/** Run with assertions enabled or directly; failures throw AssertionError. */
public class BitmapColorRoundTripTest {
    public static void main(String[] args) throws Exception {
        Path path = Files.createTempFile("melodify-color-test", ".png");
        try {
            Color[] colors = {Color.BLACK, Color.WHITE, new Color(0x1234AB), new Color(0xD8B4FE)};
            for (boolean full : new boolean[] {false, true}) {
                Board original = new Board(5, 2);
                for (int y = 0; y < 2; y++) for (int x = 0; x < 5; x++) {
                    if (full || x != 4) original.setPixel(x, y, (short)(1 + (x + y) % colors.length));
                }
                BitmapToBoard.exportPng(original, path.toFile(), id -> colors[id - 1]);
                // Reconstruct a fresh palette, as when loading in a new app session.
                List<Color> loadedColors = new ArrayList<>();
                Function<Color, Short> register = color -> {
                    int index = loadedColors.indexOf(color);
                    if (index < 0) { loadedColors.add(color); index = loadedColors.size() - 1; }
                    return (short)(index + 1);
                };
                Board loaded = BitmapToBoard.importImage(path.toFile(), 5, 2, register);
                for (int y = 0; y < 2; y++) for (int x = 0; x < 5; x++) {
                    short before = original.getBoard()[y][x], after = loaded.getBoard()[y][x];
                    if (before == 0 ? after != 0 : after == 0 || !colors[before - 1].equals(loadedColors.get(after - 1)))
                        throw new AssertionError("Color or empty tile changed at " + x + "," + y);
                }
            }
            BufferedImage legacy = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
            legacy.setRGB(0, 0, Color.BLACK.getRGB()); legacy.setRGB(1, 0, Color.WHITE.getRGB());
            ImageIO.write(legacy, "png", path.toFile());
            Board imported = BitmapToBoard.importImage(path.toFile(), 2, 1, color -> (short)42);
            if (imported.getBoard()[0][0] != 1 || imported.getBoard()[0][1] != 0)
                throw new AssertionError("Legacy monochrome import changed");
            System.out.println("Color PNG round trips and legacy import passed");
        } finally {
            Files.deleteIfExists(path);
        }
    }
}
