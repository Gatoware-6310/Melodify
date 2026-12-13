import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.bitmap.BitmapToBoard;

public class BitmapFitTest {
    public static void main(String[] args) throws Exception {
        Path path = Files.createTempFile("melodify-fit", ".png");
        try {
            for (int type : new int[] {BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB}) {
                BufferedImage image = new BufferedImage(120, 60, type);
                for (int y = 0; y < 60; y++) for (int x = 0; x < 120; x++)
                    image.setRGB(x, y, (x < 60 ? Color.RED : Color.BLUE).getRGB());
                ImageIO.write(image, "png", path.toFile());
                List<Color> colors = new ArrayList<>();
                Board board = BitmapToBoard.importImage(path.toFile(), 30, 15, color -> {
                    int i = colors.indexOf(color);
                    if (i < 0) { colors.add(color); i = colors.size() - 1; }
                    return (short)(i + 1);
                });
                int count = 0;
                for (short[] row : board.getBoard()) for (short cell : row) if (cell != 0) count++;
                if (count != 18 * 9 || colors.size() != 2 || board.getBoard()[0][0] != 0
                        || board.getBoard()[7][8] == board.getBoard()[7][20])
                    throw new AssertionError("Image was not centered, fitted, and colored");
            }
            System.out.println("Image fitting and colors passed");
        } finally {
            Files.deleteIfExists(path);
        }
    }
}
