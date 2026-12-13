package xyz.gatoware.jweave.bitmap;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

import xyz.gatoware.jweave.Board;

public class BitmapToBoard {

	public static Board importBitmap(String path) throws IOException {
		BufferedImage image = ImageIO.read(new File(path));

		if (image == null)
			throw new IOException("Unsupported image format");

		int width = image.getWidth();
		int height = image.getHeight();

		short[][] board = new short[height][width];

		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int rgb = image.getRGB(x, y);

				int r = (rgb >> 16) & 0xFF;
				int g = (rgb >> 8) & 0xFF;
				int b = rgb & 0xFF;

				double brightness = 0.299 * r + 0.587 * g + 0.114 * b;

				board[y][x] = (short) (brightness < 128 ? 1 : 0);
			}
		}
		final Board theBoard = new Board(width, height);
		theBoard.setBoard(board);
		return theBoard;
	}

}