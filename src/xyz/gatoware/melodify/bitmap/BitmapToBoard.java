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
		writePng(image, file);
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
		writePng(image, file);
	}

	/** Restore same-size saved grids, or fit other images into the center of the grid. */
	public static Board importImage(File file, int width, int height, Function<Color, Short> colorId) throws IOException {
		BufferedImage image = readImage(file);
		boolean sameSize = image.getWidth() == width && image.getHeight() == height;
		if (sameSize && !image.getColorModel().hasAlpha() && isBlackAndWhite(image)) {
			return toBoard(image, width, height);
		}

		// Saved colored grids have an alpha channel and one pixel per tile.
		// Restore those exactly; fit other images into five eighths of the available width and height.
		int fittedWidth = width;
		int fittedHeight = height;
		if (!sameSize || !image.getColorModel().hasAlpha()) {
			double scale = Math.min((width * 0.625) / image.getWidth(), (height * 0.625) / image.getHeight());
			fittedWidth = Math.max(1, (int) Math.floor(image.getWidth() * scale));
			fittedHeight = Math.max(1, (int) Math.floor(image.getHeight() * scale));
		}
		int left = (width - fittedWidth) / 2;
		int top = (height - fittedHeight) / 2;
		Board board = new Board(width, height);
		for (int y = 0; y < fittedHeight; y++) {
			int sourceY = sourceCoordinate(y, fittedHeight, image.getHeight());
			for (int x = 0; x < fittedWidth; x++) {
				int sourceX = sourceCoordinate(x, fittedWidth, image.getWidth());
				int argb = image.getRGB(sourceX, sourceY);
				if ((argb >>> 24) > 127) {
					board.setPixel(left + x, top + y, colorId.apply(new Color(argb)));
				}
			}
		}
		return board;
	}

	private static boolean isBlackAndWhite(BufferedImage image) {
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y) & 0xFFFFFF;
				if (rgb != 0 && rgb != 0xFFFFFF) return false;
			}
		}
		return true;
	}

	private static void writePng(BufferedImage image, File file) throws IOException {
		if (!ImageIO.write(image, "png", file)) {
			throw new IOException("PNG writer unavailable");
		}
	}

	// Sample the source pixel nearest the center of the destination cell.
	private static int sourceCoordinate(int cell, int cells, int pixels) {
		return (int) ((cell + 0.5) * pixels / cells);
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
			int sourceY = sourceCoordinate(y, height, image.getHeight());
			for (int x = 0; x < width; x++) {
				int sourceX = sourceCoordinate(x, width, image.getWidth());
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
