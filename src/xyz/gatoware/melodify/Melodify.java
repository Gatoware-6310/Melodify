package xyz.gatoware.melodify;

import java.util.Random;

import xyz.gatoware.jweave.Board;

public class Melodify {
	
	private final static Random random = new Random();

	public static double score(short[][] board) {
		int height = board.length;
		int width = board[0].length;

		double score = 0;

		// C major scale
		boolean[] scale = { true, false, true, false, true, true, false, true, false, true, false, true };

		// C major, G major, A minor, F major
		int[][] chords = { { 0, 4, 7 }, { 7, 11, 2 }, { 9, 0, 4 }, { 5, 9, 0 } };

		// Score for each interval between simultaneous notes
		double[] intervals = { 2.0, // Unison
				-5.0, // Minor second
				-2.0, // Major second
				3.0, // Minor third
				3.0, // Major third
				2.0, // Perfect fourth
				-5.0, // Tritone
				4.0, // Perfect fifth
				2.0, // Minor sixth
				2.0, // Major sixth
				-1.0, // Minor seventh
				-4.0 // Major seventh
		};

		int previousMelody = -1;
		int previousInterval = 0;
		int noteCount = 0;

		for (int x = 0; x < width; x++) {
			int chordIndex = Math.min(3, x * 4 / width);
			int[] chord = chords[chordIndex];

			int melody = -1;

			for (int y = 0; y < height; y++) {
				if (board[y][x] == 0)
					continue;

				int pitch = height - 1 - y;
				int note = pitch % 12;

				noteCount++;

				// 1. Reward notes belonging to the scale
				score += scale[note] ? 5.0 : -6.0;

				// 2. Reward notes belonging to the current chord
				for (int chordNote : chord) {
					if (note == chordNote) {
						score += 3.0;
						break;
					}
				}

				// 3. Evaluate simultaneous notes
				for (int otherY = y + 1; otherY < height; otherY++) {
					if (board[otherY][x] == 0)
						continue;

					int interval = (otherY - y) % 12;

					score += intervals[interval];
				}

				// 4. Reward sustained notes
				if (x > 0 && board[y][x - 1] == board[y][x])
					score += 1.5;

				// Highest note in the column becomes the melody
				melody = Math.max(melody, pitch);
			}

			// 5. Evaluate melodic movement
			if (melody != -1 && previousMelody != -1) {
				int movement = melody - previousMelody;
				int distance = Math.abs(movement);

				if (distance == 0)
					score += 0.5;
				else if (distance <= 2)
					score += 3.0;
				else if (distance <= 4)
					score += 2.0;
				else if (distance <= 7)
					score += 0.5;
				else
					score -= (distance - 7) * 1.5;

				// Reward repeated melodic intervals
				if (movement == previousInterval && movement != 0)
					score += 1.0;

				previousInterval = movement;
			}

			if (melody != -1)
				previousMelody = melody;
		}
		
		// Normalize the score by the number of notes
		double decidedScore = noteCount == 0 ? 0 : score / noteCount;
		
		return decidedScore += random.nextDouble();
	}
	
	public static Board melodify(Board board, int steps) {
	    short[][] theBoard = board.getBoard();

	    double bestScore = score(theBoard);

	    for (int i = 0; i < steps; i++) {
	        int x1 = random.nextInt(board.getWidth());
	        int y1 = random.nextInt(board.getHeight());

	        int x2 = random.nextInt(board.getWidth());
	        int y2 = random.nextInt(board.getHeight());

	        if (theBoard[y1][x1] == theBoard[y2][x2])
	            continue;

	        // Swap pixels
	        short temp = theBoard[y1][x1];
	        theBoard[y1][x1] = theBoard[y2][x2];
	        theBoard[y2][x2] = temp;

	        double newScore = score(theBoard);

	        if (newScore >= bestScore) {
	            // Keep the swap
	            bestScore = newScore;
	        } else {
	            // Undo the swap
	            theBoard[y2][x2] = theBoard[y1][x1];
	            theBoard[y1][x1] = temp;
	        }
	    }

	    System.out.println(bestScore);
	    
	    board.setBoard(theBoard);
	    return board;
	}
}
