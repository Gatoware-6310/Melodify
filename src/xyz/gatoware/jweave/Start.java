package xyz.gatoware.jweave;

public class Start {
	public static void main(String[] args) {

		JWeave weave = new JWeave(10, 10);
		weave.getBoard();
		
		short [][] board = weave.getBoard();
		
		for (int h = 0; h < weave.getHeight(); h++) {
			for (int w = 0; w < weave.getWidth(); w++) {
				System.out.print(board[h][w]);
			}
			
			System.out.println();
		}
	}
	

}
