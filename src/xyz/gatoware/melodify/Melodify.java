package xyz.gatoware.melodify;

import java.util.Random;

import xyz.gatoware.jweave.Board;

public class Melodify {
	
	private final static Random random = new Random();

	public static double score(short[][] board) {
		if (board == null || board.length == 0 || board[0].length == 0)
			return 0.0;

		int height = board.length;
		int width = board[0].length;

		int[] hits = new int[height];
		long total = 0;

		// 1. Measure the board's actual density and vertical distribution
		for (int i = 0; i < height; i++) {
			for (short cell : board[height - 1 - i]) {
				if (cell != 0)
					hits[i]++;
			}

			total += hits[i];
		}

		if (total == 0)
			return 0.0;

		// Match MusicGenerator's pentatonic scale
		int[] scale = { 0, 2, 4, 7, 9 };

		// C -> Am7 -> Gsus2 -> C
		int[] roots = { 0, 9, 7, 0 };

		double[][] harmony = {
			// C    D    E    G    A
			{ 2.0, 0.7, 2.0, 1.9, 1.0 },
			{ 1.9, 0.6, 2.0, 1.3, 2.0 },
			{ 0.6, 2.0, 0.9, 2.0, 1.6 },
			{ 2.0, 0.7, 2.0, 1.9, 1.0 }
		};

		double[] intervals = {
			1.0, -4.0, 0.5, 1.5, 1.8, 1.1,
			-3.0, 2.2, 1.1, 1.5, 0.2, -2.0
		};

		double score = 0.0;

		// 2. Dynamically adapt the pitch range to the board's height
		double rowMean = (double) total / height;

		// Preserve the original 15-row sound while opening up taller boards
		double base = Math.min(1.0, 15.0 / height);
		double pitchCost = 0.8 * base * base * base;

		int[] pitch = new int[height];

		for (int i = 0; i < height; i++) {
			int p = 12 * (i / 5) + scale[i % 5];
			pitch[i] = p;

			// Discourage excessive concentration in individual rows
			score -= 0.65 * (1.0 - base)
					* hits[i] * (hits[i] - 1) / (1.0 + rowMean);

			// Gradually soften the preference for lower pitches
			score -= hits[i] * (pitchCost * Math.max(0, p - 19)
					+ 0.12 * Math.max(0, p - 36));

			// MusicGenerator's 22050 Hz sample rate causes aliasing above E9
			if (p > 64)
				score -= 8.0 * hits[i];
		}

		// 3. Calculate ideal spacing based on available space and note count
		double density = (double) total / width;

		double rate = Math.min(1.0,
				Math.max(1, total - 1) / (double) Math.max(1, width - 1));

		// Sparse boards need stronger incentives to spread out
		double gapWeight = 0.55 + 12.0 * (1.0 - rate)
				* (1.0 - rate) / Math.max(0.25, rate);

		// 4. Dynamically generate as many musical phrases as needed
		int phrases = (int) Math.max(1, (Math.min(total, width) + 16) / 32);

		int echoLength = Math.max(1,
				(int) Math.round(width / (2.0 * phrases)));

		int[] melody = new int[width];
		int[] voices = new int[5];

		int lastX = -1;
		int lastBass = -1;
		int lastMove = 0;
		int repeats = 0;
		int barStart = 0;

		long played = 0;

		for (int x = 0; x < width; x++) {
			long tick = (long) x * phrases % width;
			double phase = (double) tick / width;

			int section = (int) (4 * phase);
			int beat = x - barStart;

			boolean strong = beat % 4 == 0;

			int count = 0;
			int bass = -1;
			int top = -1;

			double blend = 0.0;

			java.util.Arrays.fill(voices, 0);

			// 5. Evaluate harmony in linear time
			for (int i = 0; i < height; i++) {
				if (board[height - 1 - i][x] == 0)
					continue;

				int p = pitch[i];
				int degree = i % 5;

				score += harmony[section][degree];

				if (count == 0)
					bass = p;
				else if (p - top == 2)
					score -= 4.5;

				// Evaluate all previous voices using pitch-class counts
				for (int j = 0; j < 5; j++) {
					int interval = (scale[degree] - scale[j] + 12) % 12;

					blend += voices[j] * intervals[interval];
				}

				voices[degree]++;
				count++;
				top = p;
			}

			// 6. Balance note distribution across every musical bar
			played += count;

			if (4 * (tick + phrases) >= (long) (section + 1) * width) {
				double expected = (beat + 1) * density;
				double drift = played - expected;

				score -= 0.5 * drift * drift / Math.max(1.0, density);

				played = 0;
				barStart = x + 1;
			}

			melody[x] = top;

			if (count == 0)
				continue;

			// 7. Penalize clustering and disproportionately large gaps
			double gap = (x - lastX) * rate;
			double error = lastX < 0 ? 2.0 * x * rate : gap - 1.0;

			score -= gapWeight * error * error;

			// Encourage horizontal expansion when empty space is available
			score -= 6.0 * (1.0 - rate) * (count - 1);

			if (x == 0)
				score += 5.0;

			// 8. Establish rhythmic accents
			double accent = strong ? 1.0 : beat % 2 == 0 ? 0.5 : 0.0;

			score += accent * (4.0 + Math.min(count, 3));

			// 9. Reward consonant chords
			if (count > 1)
				score += 2.0 * blend / count / (count - 1);

			// Adapt acceptable chord sizes to the board's density
			double extra = Math.max(0, count - Math.max(2.5, density));

			score -= 1.8 * extra * extra;

			// 10. Create a rising and falling melodic contour
			double arc = 1.0 - Math.abs(1.0 - 2.0 * phase);

			double target = 7.0 + Math.min(38.0, height * 1.3) * arc;

			score += (1.0 - base)
					* (10.0 - 0.55 * Math.abs(top - target));

			// 11. Bass harmony
			score -= pitchCost * Math.max(0, bass - 9);

			if (bass % 12 == roots[section])
				score += strong ? 4.0 : 1.8;

			// 12. Smooth melodic movement across adaptive time intervals
			if (lastX >= 0 && gap <= 4.0) {

				if (count > 1 && beat != 0)
					score += bass == lastBass
							? 1.0 : -0.2 * Math.abs(bass - lastBass);

				int move = top - melody[lastX];
				int distance = Math.abs(move);

				repeats = distance == 0 ? repeats + 1 : 0;

				if (distance == 0)
					score += repeats == 1 ? 0.2 : -2.0;
				else if (distance <= 3)
					score += 1.8;
				else if (distance <= 5)
					score += 1.0;
				else
					score -= Math.min(3.5, 0.45 * (distance - 5))
							+ 0.1 * Math.max(0, distance - 12);

				// Resolve large leaps with gentle opposite movement
				if (Math.abs(lastMove) >= 5 && distance <= 3
						&& move * lastMove < 0)
					score += 0.8;

				lastMove = move;
			} else {
				lastMove = 0;
				repeats = 0;
			}

			// 13. Discourage repetitive oscillations
			if (x >= 3 && melody[x - 1] >= 0
					&& top == melody[x - 2]
					&& melody[x - 1] == melody[x - 3])
				score -= 1.8;

			// 14. Reward recurring motifs throughout the entire board
			int echo = x - echoLength;

			if (echo >= 0 && melody[echo] >= 0) {
				score += 0.8;

				if (echo > 0 && melody[x - 1] >= 0 && melody[echo - 1] >= 0
						&& top - melody[x - 1] == melody[echo] - melody[echo - 1])
					score += 1.2;
			}

			lastBass = bass;
			lastX = x;
		}

		// 15. Resolve the final chord
		int ending = melody[lastX] % 12;

		if (ending == 0)
			score += 6.0;
		else if (ending == 4)
			score += 2.5;
		else if (ending == 7)
			score += 1.0;
		else
			score -= 2.0;

		if (lastBass % 12 == 0)
			score += 2.0;

		// 16. Discourage leaving the end of the board unused
		double tail = total == 1 ? 0 : Math.max(0, width - lastX - 2) * rate;

		score -= 4.0 * gapWeight * tail * tail;

		// O(width * height) time, O(width + height) memory.
		// Larger boards may need more shuffle attempts to reach their potential.
		return score / total;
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
