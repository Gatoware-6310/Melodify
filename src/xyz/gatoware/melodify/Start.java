package xyz.gatoware.melodify;

public class Start {
	public static void main(String[] args) {

		Board board = new Board(10, 10);
		board.getBoard();
		
		short [][] cells = board.getBoard();
		
		for (int h = 0; h < board.getHeight(); h++) {
			for (int w = 0; w < board.getWidth(); w++) {
				System.out.print(cells[h][w]);
			}
			
			System.out.println();
		}
	}
	

}
