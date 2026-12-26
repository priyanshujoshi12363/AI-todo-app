package com.example.voicetodo.practice

import com.example.voicetodo.data.Problem
import com.example.voicetodo.data.ProblemKind

/** Hard problems taken from how AI and the wider world actually work. Every answer was computed, not recalled. */
object Frontier {
    private fun p(title: String, q: String, hint: String, answer: String, solution: String) =
        Problem(kind = ProblemKind.ADVANCED, title = title, question = q, hint = hint, answer = answer, solution = solution, difficulty = 3)

    val ALL = listOf(
        p("The bill for a giant", "Training a language model takes about 6 × N × D operations, for N parameters and D training tokens. A model has 70 billion parameters and trains on 1.4 trillion tokens. How many operations is that, in units of 10²³?", "Multiply the powers of ten separately.", "5.88",
            "6 × 7×10¹⁰ × 1.4×10¹² = 58.8×10²² = 5.88×10²³."),
        p("Best model for the money", "You can afford 1.2 × 10²⁴ operations. Training costs 6 × N × D, and the Chinchilla rule says to use 20 tokens per parameter (D = 20N). How many billion parameters should the model have?", "Substitute D and solve for N².", "100",
            "6 × N × 20N = 120N² = 1.2×10²⁴, so N² = 10²² and N = 10¹¹, which is 100 billion."),
        p("Memory of a conversation", "A model has 80 layers. For every token it stores a key and a value for 8 heads of size 128 in each layer, at 2 bytes per number. How many GB (10⁹ bytes) does a 128,000-token conversation need? Two decimals.", "First find the bytes for one token.", "41.94",
            "One token: 2 × 80 × 8 × 128 × 2 = 327,680 bytes. Times 128,000 is 41.94 GB. This is why long contexts are expensive."),
        p("1,000 GPUs, how much faster?", "95% of a program can run in parallel and 5% can't. How many times faster does it get on 1,000 GPUs? Two decimals.", "Amdahl's law: time left = serial part + parallel part / 1000.", "19.63",
            "1 / (0.05 + 0.95/1000) = 1 / 0.05095 = 19.63. The 5% you can't split caps you at 20, however many GPUs you buy."),
        p("Ring of GPUs", "8 GPUs average a 7 GB gradient with ring all-reduce. Each GPU sends 2(N − 1)/N times the gradient's size. How many GB does each one send?", "N is the number of GPUs.", "12.25",
            "2 × 7/8 × 7 = 12.25 GB. It stays below 14 GB for any number of GPUs, which is why the ring scales."),
        p("Why attention divides", "Two random vectors have 512 independent entries, each with mean 0 and variance 1. What is the standard deviation of their dot product? Two decimals.", "Variances of independent terms add up.", "22.63",
            "Each product has variance 1, so the sum has variance 512 and standard deviation √512 = 22.63. Transformers divide by exactly this √d, so softmax doesn't saturate."),
        p("Keeping a deep network alive", "In a ReLU layer, the signal's variance is multiplied by n·σ²/2, where n is the number of inputs and σ² the variance of the weights. For n = 512, what must 1/σ² be so the signal neither explodes nor dies?", "Set the multiplier to 1.", "256",
            "512σ²/2 = 1 gives σ² = 1/256. This is He initialisation."),
        p("The fading gradient", "In a recurrent network, each step back in time multiplies the gradient by 0.9. After how many steps is it first below 1% of its original size?", "Take logarithms of 0.9ⁿ < 0.01.", "44",
            "n > ln 0.01 / ln 0.9 = 43.7, so 44 steps. LSTMs and attention exist to get around this."),
        p("Distance between beliefs", "What is the KL divergence from N(0, 1) to N(0, 4), i.e. KL(N(0,1) ‖ N(0,4)), in nats? 4 is the variance. Three decimals.", "KL = ln(σ₂/σ₁) + σ₁²/(2σ₂²) − ½", "0.318",
            "ln 2 + 1/8 − 1/2 = 0.693 − 0.375 = 0.318."),
        p("Value of the future", "An agent alternates forever between state A (reward 1) and state B (reward 3). Rewards one step later are worth half as much. Starting in A and collecting its reward first, what is the total value?", "Write V(A) = 1 + ½V(B) and V(B) = 3 + ½V(A).", "10/3",
            "V(A) = 1 + 1.5 + ¼V(A), so ¾V(A) = 2.5 and V(A) = 10/3. This is a Bellman equation, the heart of reinforcement learning."),
        p("How chatbots are ranked", "Chess and AI leaderboards both use Elo: the expected score is 1 / (1 + 10^(−d/400)), where d is the rating lead. What score does a 200-point lead give? Two decimals.", "10^(−0.5) is about 0.316.", "0.76",
            "1 / 1.316 = 0.76. A 200-point lead wins about three times out of four."),
        p("A three-page internet", "Page A links to B. B links to C. C links to A and B. With PageRank damping 0.85, what is the rank of B? Ranks add to 1. Two decimals.", "rank(A) = 0.05 + 0.85·C/2, rank(B) = 0.05 + 0.85(A + C/2), rank(C) = 0.05 + 0.85·B", "0.40",
            "Solving the three equations gives A = 0.215, B = 0.397, C = 0.388. The same idea started Google."),
        p("Cooling the greenhouse", "Sunlight brings 1361 W/m² to Earth, 30% is reflected, and the rest spreads over a sphere (divide by 4). If Earth radiated straight to space at σT⁴ with σ = 5.67 × 10⁻⁸, how many kelvin would it be? Whole number.", "T = (1361 × 0.7 / 4 / σ)^¼", "255",
            "(238.2 / 5.67×10⁻⁸)^¼ = 254.6, so 255 K or −18 °C. The real average is about 15 °C. The difference is the greenhouse effect."),
        p("The size of an epidemic", "In a simple epidemic where each person infects 2 others, the share z who ever get infected satisfies z = 1 − e^(−2z). Find z above 0, to two decimals.", "Start with 0.5, put it into the right side, and repeat.", "0.80",
            "Repeating the formula settles at 0.797. Even with R = 2, a fifth of people never catch it."),
        p("How much to bet", "A venture doubles your stake as profit half the time, and loses the stake otherwise. You may repeat it forever. What fraction of your money should you risk each time to grow fastest?", "Maximise ½·ln(1 + 2f) + ½·ln(1 − f).", "0.25",
            "The derivative is 1/(1 + 2f) − ½/(1 − f) = 0, giving f = ¼. This is the Kelly criterion. Betting more earns less in the long run, and betting everything ruins you."),
        p("Calmest portfolio", "Two unrelated assets have volatility 20% and 30%. What fraction in the first one makes the total risk as small as possible? Two decimals.", "Weight each asset by 1/variance.", "0.69",
            "w = 0.09 / (0.04 + 0.09) = 9/13 = 0.69. Holding both is calmer than holding only the safer one."),
        p("Hiring the best", "Four candidates arrive in random order. After each one you must hire or reject for good, knowing only how they compare so far. With the best strategy, what is the chance of hiring the very best?", "Try: reject the first r, then take the next one better than all before.", "11/24",
            "Rejecting only the first gives 11/24, against 10/24 for rejecting two and 6/24 for taking the first. With many candidates the rule becomes: skip 37%."),
        p("When IDs collide", "IDs are random 64-bit numbers. Roughly how many billion IDs give a 50% chance that two are the same? Use √(2·ln 2 · 2⁶⁴). Two decimals.", "√(2⁶⁴) = 2³² = 4.295 billion.", "5.06",
            "1.1774 × 4.295 = 5.06 billion. The birthday paradox: collisions come at the square root of the space."),
        p("Break this lock", "A toy RSA key uses primes 61 and 53, so n = 3233, and public exponent e = 17. Find the smallest positive private exponent d with 17·d ≡ 1 (mod 3120).", "Use the extended Euclidean algorithm on 3120 and 17.", "2753",
            "17 × 2753 = 46,801 = 15 × 3120 + 1. Real RSA works the same way, with primes hundreds of digits long."),
        p("Quantum search", "Grover's algorithm finds one item among 1,000,000 in about (π/4)·√N steps. How many whole steps is that, rounded down?", "√N = 1000.", "785",
            "0.7854 × 1000 = 785, compared with 500,000 guesses on average for a normal computer."),
        p("Faster than Strassen", "AlphaTensor found a way to multiply 4 × 4 matrices with 47 multiplications (in arithmetic mod 2). Used recursively, that costs about n^k. What is k? Two decimals.", "4^k = 47", "2.78",
            "k = log 47 / log 4 = 2.777. Strassen's method gives 2.807 and the school method 3."),
        p("The salesman's problem", "How many different round trips visit 12 cities once each? The starting city and the direction don't matter.", "Fix one city, then remove mirror images.", "19958400",
            "11! / 2 = 19,958,400. At 25 cities it's about 3 × 10²³. Checking them all is hopeless, which is what makes the problem famous."),
        p("The 27 mystery", "Start at 27. If the number is even, halve it. If odd, multiply by 3 and add 1. How many steps until you reach 1? Writing code is allowed.", "A six-line program is enough.", "111",
            "It climbs as high as 9,232 before falling to 1 after 111 steps. Nobody has proved that every starting number reaches 1."),
        p("Strangers to each other", "Pick two huge whole numbers at random. What is the probability that they share no common factor? Two decimals.", "Multiply (1 − 1/p²) over all primes. Euler knew the product.", "0.61",
            "The product equals 1/ζ(2) = 6/π² = 0.61. Primes and π meet in one line.")
    )

    data class Unsolved(val title: String, val question: String, val matters: String, val start: String)

    /** Questions without a known answer. */
    val UNSOLVED = listOf(
        Unsolved("P versus NP", "If a solution can be checked quickly, can it also be found quickly?", "A practical yes would break most encryption and make planning, chip design and drug search far easier. Worth a $1 million Clay prize.", "Learn what NP-complete means, then prove one puzzle you like is NP-complete."),
        Unsolved("The Riemann hypothesis", "Do all the interesting zeros of the zeta function lie on one line?", "It controls how evenly the primes are spread. Also a $1 million problem.", "Plot the zeta function on the line ½ + it and watch it hit zero."),
        Unsolved("The Collatz conjecture", "Halve even numbers, turn odd n into 3n + 1. Does every number reach 1?", "It shows how little we understand about simple rules that behave wildly.", "Write a program that records the longest chain below one million."),
        Unsolved("The fastest matrix multiplication", "What is the smallest exponent for multiplying n × n matrices? It is at least 2, and known to be below 2.372.", "AI is mostly matrix multiplication. Programs such as AlphaTensor and AlphaEvolve now search for better methods.", "Work through Strassen's seven products by hand."),
        Unsolved("Why does deep learning work?", "Networks with enough capacity to memorise their data still do well on new data. There's no complete theory of why.", "A real answer would tell us what to train, instead of guessing and paying for it.", "Train a small network on random labels, then on real ones, and compare."),
        Unsolved("What happens inside a model?", "Can we read what a large network is planning from its internal numbers, reliably?", "It's the core of making powerful AI safe to trust.", "Read about sparse autoencoders, then try one on a tiny transformer."),
        Unsolved("Kissing spheres", "How many equal balls can touch one ball without overlapping? In 3D it's 12. In 5D nobody knows.", "The same geometry sits behind error-correcting codes. AlphaEvolve raised the 11D record to 593.", "Prove the 2D answer is 6, then place 12 balls in 3D.")
    )
}
