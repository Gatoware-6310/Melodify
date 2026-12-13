package xyz.gatoware.melodify;

public class Board {
	private short[][] board;
	private final int width;
	private final int height;

	public Board(int width, int height) {
		this.board = new short[height][width];
		this.width = width;
		this.height = height;
	}

	public short[][] getBoard() {
		return board;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public void setPixel(int x, int y, short color) {
		this.board[y][x] = color;
	}

	public void setBoard(short[][] board) {
		this.board = board;
	}
}
