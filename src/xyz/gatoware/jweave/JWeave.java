package xyz.gatoware.jweave;

public class JWeave {
	private short[][] board;
	private int width;
	private int height;
	
	public JWeave(int width, int height) {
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

}
