package xyz.gatoware.melodify.bitmap;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.function.Function;

import javax.imageio.ImageIO;

import xyz.gatoware.melodify.Board;

public class BitmapToBoard {

	public static Board importImage(String path) throws IOException {
		BufferedImage image = readImage(new File(path));
		return toBoard(image, image.getWidth(), image.getHeight());
	}

	public static Board importImage(File file, int width, int height) throws IOException {
		return toBoard(readImage(file), width, height);
	}

	public static void exportPng(Board board, File file) throws IOException {
		BufferedImage image = new BufferedImage(board.getWidth(), board.getHeight(), BufferedImage.TYPE_INT_RGB);
		short[][] notes = board.getBoard();
		for (int y = 0; y < board.getHeight(); y++) {
			for (int x = 0; x < board.getWidth(); x++) {
				image.setRGB(x, y, notes[y][x] == 0 ? 0xFFFFFF : 0x000000);
			}
		}
		if (!ImageIO.write(image, "png", file)) {
			throw new IOException("PNG writer unavailable");
		}
	}

	/** Export colored tiles with transparent empty cells for lossless round trips. */
	public static void exportPng(Board board, File file, Function<Short, Color> colorForTile) throws IOException {
		BufferedImage image = new BufferedImage(board.getWidth(), board.getHeight(), BufferedImage.TYPE_INT_ARGB);
		short[][] notes = board.getBoard();
		for (int y = 0; y < board.getHeight(); y++) {
			for (int x = 0; x < board.getWidth(); x++) {
				short tile = notes[y][x];
				image.setRGB(x, y, tile == 0 ? 0 : colorForTile.apply(tile).getRGB());
			}
		}
		if (!ImageIO.write(image, "png", file)) throw new IOException("PNG writer unavailable");
	}

	/** Import transparent images as colored tiles; retain monochrome image import behavior. */
	public static Board importImage(File file, int width, int height, Function<Color, Short> colorId) throws IOException {
		BufferedImage image = readImage(file);
		if (!image.getColorModel().hasAlpha()) return toBoard(image, width, height);
		Board board = new Board(width, height);
		for (int y = 0; y < height; y++) {
			int sourceY = (int) ((y + 0.5) * image.getHeight() / height);
			for (int x = 0; x < width; x++) {
				int sourceX = (int) ((x + 0.5) * image.getWidth() / width);
				int argb = image.getRGB(sourceX, sourceY);
				if ((argb >>> 24) > 127) board.setPixel(x, y, colorId.apply(new Color(argb)));
			}
		}
		return board;
	}

	private static BufferedImage readImage(File file) throws IOException {
		BufferedImage image = ImageIO.read(file);
		if (image == null) {
			throw new IOException("Unsupported image format.");
		}
		return image;
	}

	private static Board toBoard(BufferedImage image, int width, int height) {
		Board board = new Board(width, height);
		for (int y = 0; y < height; y++) {
			int sourceY = (int) ((y + 0.5) * image.getHeight() / height);
			for (int x = 0; x < width; x++) {
				// Sample the nearest source pixel to the center of this cell.
				int sourceX = (int) ((x + 0.5) * image.getWidth() / width);
				int argb = image.getRGB(sourceX, sourceY);
				int alpha = argb >>> 24;
				int red = (argb >> 16) & 0xFF;
				int green = (argb >> 8) & 0xFF;
				int blue = argb & 0xFF;
				double brightness = 0.299 * red + 0.587 * green + 0.114 * blue;
				if (alpha > 127 && brightness < 128) {
					board.setPixel(x, y, (short) 1);
				}
			}
		}
		return board;
	}
}
