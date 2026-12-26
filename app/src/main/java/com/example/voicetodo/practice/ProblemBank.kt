package com.example.voicetodo.practice

import com.example.voicetodo.data.Problem
import com.example.voicetodo.data.ProblemKind
import kotlin.math.abs

/** Built-in problems, copied into the database once so they can be edited or deleted. */
object ProblemBank {
    private fun m(d: Int, title: String, q: String, hint: String, answer: String, solution: String) =
        Problem(kind = ProblemKind.MATH, title = title, question = q, hint = hint, answer = answer, solution = solution, difficulty = d)
    private fun a(d: Int, title: String, q: String, hint: String, answer: String, solution: String) =
        Problem(kind = ProblemKind.AI, title = title, question = q, hint = hint, answer = answer, solution = solution, difficulty = d)

    val ALL = listOf(
        m(1, "Power tail", "What are the last two digits of 7^2026?", "Compute 7^4 and look at its last two digits.", "49",
            "7^4 = 2401 ends in 01, so powers repeat every 4. 2026 leaves remainder 2 when divided by 4, so the ending is that of 7^2 = 49."),
        m(1, "Infinite root", "Find the value of √(6 + √(6 + √(6 + …))).", "Call it x. What is x² ?", "3",
            "x² = 6 + x, so (x − 3)(x + 2) = 0. x is positive, so x = 3."),
        m(1, "Squares on a board", "How many squares of every size are there on an 8 × 8 chessboard?", "Count the k × k squares for each k.", "204",
            "There are (9 − k)² squares of side k. 64 + 49 + 36 + 25 + 16 + 9 + 4 + 1 = 204."),
        m(1, "Zeros of a giant", "How many zeros does 1000! end with?", "Each zero needs a 5. Some numbers bring more than one.", "249",
            "1000/5 + 1000/25 + 1000/125 + 1000/625, rounded down each time: 200 + 40 + 8 + 1 = 249."),
        m(2, "Always one short", "Find the smallest positive integer that leaves remainders 1, 2, 3, 4, 5 when divided by 2, 3, 4, 5, 6.", "Add 1 to the number.", "59",
            "n + 1 is divisible by 2, 3, 4, 5 and 6, whose LCM is 60. So n = 59."),
        m(2, "Fifth power trick", "If x + 1/x = 3, find x⁵ + 1/x⁵.", "Build up from x² + 1/x² and x³ + 1/x³.", "123",
            "x² + 1/x² = 7 and x³ + 1/x³ = 27 − 9 = 18. Their product is x⁵ + 1/x⁵ + x + 1/x = 126, so the answer is 126 − 3 = 123."),
        m(2, "Domino floor", "In how many ways can a 2 × 10 board be tiled with 2 × 1 dominoes?", "Look at the last column and set up a recurrence.", "89",
            "T(n) = T(n−1) + T(n−2) with T(1) = 1, T(2) = 2. That gives 1, 2, 3, 5, 8, 13, 21, 34, 55, 89."),
        m(2, "No difference", "How many pairs of integers (x, y) satisfy x² − y² = 2026?", "What remainders can a square leave when divided by 4?", "0",
            "Squares leave 0 or 1 mod 4, so a difference of squares leaves 0, 1 or 3. But 2026 leaves 2. There are none."),
        m(2, "Neither 2, 3 nor 5", "How many integers from 1 to 1000 are divisible by none of 2, 3 and 5?", "Inclusion and exclusion.", "266",
            "1000 − (500 + 333 + 200) + (166 + 100 + 66) − 33 = 266."),
        m(2, "Factorial pile", "What is the remainder when 1! + 2! + 3! + … + 100! is divided by 12?", "Which factorials are divisible by 12?", "9",
            "From 4! = 24 onwards every term is divisible by 12. 1 + 2 + 6 = 9."),
        m(2, "Telescope", "Find the infinite sum 1/(1·3) + 1/(2·4) + 1/(3·5) + 1/(4·6) + …", "Split each term into a difference of two fractions.", "3/4",
            "1/(k(k+2)) = ½(1/k − 1/(k+2)). Everything cancels except ½(1 + 1/2) = 3/4."),
        m(2, "Circle inside 13-14-15", "A triangle has sides 13, 14 and 15. What is the radius of its inscribed circle?", "Area = radius × half the perimeter.", "4",
            "s = 21, area = √(21·8·7·6) = 84, so r = 84/21 = 4."),
        m(2, "Prime and square", "For how many primes p is p² + 2 also prime?", "Try p = 2, 3, 5, 7 and look at divisibility by 3.", "1",
            "If p isn't 3, p² leaves 1 mod 3, so p² + 2 is divisible by 3 and bigger than 3. Only p = 3 works, giving 11."),
        m(2, "No neighbours", "How many binary strings of length 10 have no two 1s next to each other?", "How can such a string end?", "144",
            "End in 0 or in 01: f(n) = f(n−1) + f(n−2), f(1) = 2, f(2) = 3. So f(10) = 144."),
        m(2, "Divisors of 10!", "How many positive divisors does 10! have?", "Write 10! as a product of primes.", "270",
            "10! = 2⁸·3⁴·5²·7, so the count is 9·5·3·2 = 270."),
        m(3, "Everyone gets it wrong", "Six letters go into six addressed envelopes. In how many ways can every letter be in the wrong one?", "D(n) = (n − 1)(D(n−1) + D(n−2)).", "265",
            "These are derangements: 0, 1, 2, 9, 44, 265."),
        m(3, "Capped sharing", "In how many ways can 20 identical coins be split between three people if nobody gets more than 10? (Zero is allowed.)", "Count all splits, then remove those where someone has 11 or more.", "66",
            "All: C(22,2) = 231. If one person has at least 11, the remaining 9 split in C(11,2) = 55 ways, and two people can't both have 11. 231 − 3·55 = 66."),
        m(3, "Unit fractions", "How many ordered pairs of positive integers satisfy 1/x + 1/y = 1/12?", "Rewrite it as (x − 12)(y − 12) = something.", "15",
            "(x − 12)(y − 12) = 144. Each of the 15 positive divisors of 144 gives one pair; negative factors would make x or y non-positive."),
        m(3, "Largest divisor trap", "What is the largest positive integer n for which n + 10 divides n³ + 100?", "Divide n³ + 100 by n + 10 and keep the remainder.", "890",
            "n³ + 100 = (n + 10)(n² − 10n + 100) − 900. So n + 10 divides 900, and the largest n is 890."),
        m(3, "Weighted product", "Positive real numbers satisfy a + b + c = 12. What is the largest possible value of a·b²·c³?", "Use AM-GM on a, b/2, b/2, c/3, c/3, c/3.", "6912",
            "The six pieces add to 12, so they're all equal to 2 at the maximum: a = 2, b = 4, c = 6. Then 2·16·216 = 6912."),
        m(3, "Broken stick", "A stick is broken at two random points. What is the probability that the three pieces form a triangle?", "No piece may be longer than half the stick.", "1/4",
            "Draw the two break points as a point in a unit square. The condition that every piece is under ½ keeps exactly a quarter of the area."),
        m(3, "Waiting for HTH", "You flip a fair coin until you see heads, tails, heads in a row. How many flips do you expect to make?", "Use states: nothing, H, HT. After H another H keeps you in state H.", "10",
            "E0 = 1 + ½E1 + ½E0, E1 = 1 + ½E1 + ½E2, E2 = 1 + ½E0. Solving: E0 = 10, E1 = 8, E2 = 6."),
        m(3, "All six faces", "On average, how many rolls of a fair die does it take to see all six faces?", "How long does it take to see a new face when k are already seen?", "14.7",
            "6/6 + 6/5 + 6/4 + 6/3 + 6/2 + 6/1 = 14.7."),
        m(3, "Below the diagonal", "How many shortest paths from (0,0) to (6,6), moving right or up, never go above the line y = x?", "Reflect the bad paths.", "132",
            "This is the 6th Catalan number: C(12,6)/7 = 924/7 = 132."),

        a(1, "One neuron", "A neuron has weights (3, 4), bias −1 and ReLU activation. What does it output for the input (2, −1)?", "Weighted sum plus bias, then ReLU.", "1",
            "3·2 + 4·(−1) − 1 = 1. ReLU keeps positive values, so the output is 1."),
        a(1, "Softmax", "Softmax is applied to the scores [0, ln 3]. What probability does the second one get?", "Exponentiate first.", "0.75",
            "The exponentials are 1 and 3, so the second gets 3/4."),
        a(1, "One gradient", "Loss L = (w·x − y)², with w = 2, x = 3 and y = 5. What is dL/dw?", "Chain rule.", "6",
            "dL/dw = 2(wx − y)·x = 2·1·3 = 6."),
        a(1, "Fitting on a phone", "A model has 7 billion parameters stored in 4 bits each. How many gigabytes are the weights? (1 GB = 10⁹ bytes)", "4 bits is half a byte.", "3.5",
            "7 × 10⁹ × 0.5 bytes = 3.5 GB."),
        a(2, "Three steps down", "You minimise f(x) = x² by gradient descent from x = 10 with learning rate 0.1. What is x after 3 steps?", "Each step multiplies x by the same number.", "5.12",
            "x ← x − 0.1·2x = 0.8x. So 10 × 0.8³ = 5.12."),
        a(2, "Learning rate limit", "For f(x) = x², gradient descent converges for every learning rate between 0 and what value?", "When is |1 − 2η| < 1 ?", "1",
            "Each step multiplies x by (1 − 2η), which shrinks x only when 0 < η < 1."),
        a(2, "Count the weights", "A network has layers 784 → 128 → 10, fully connected with biases. How many parameters is that?", "Each layer has inputs × outputs + outputs.", "101770",
            "784·128 + 128 = 100,480 and 128·10 + 10 = 1,290. Total 101,770."),
        a(2, "Shrinking image", "A 28 × 28 image goes through a convolution with kernel 5, stride 2 and padding 1. What is the output width?", "⌊(n + 2p − k)/s⌋ + 1", "13",
            "⌊(28 + 2 − 5)/2⌋ + 1 = 12 + 1 = 13."),
        a(2, "Rare disease", "A test catches 99% of sick people and wrongly flags 5% of healthy ones. 1% of people are sick. If you test positive, what's the probability you're sick?", "Imagine 10,000 people.", "1/6",
            "99 of the 100 sick test positive, and so do 495 of the 9,900 healthy. 99/594 = 1/6, about 17%."),
        a(2, "F1 score", "A classifier has 30 true positives, 10 false positives and 20 false negatives. What is its F1 score?", "F1 = 2TP / (2TP + FP + FN)", "2/3",
            "60/(60 + 10 + 20) = 2/3. Precision is 0.75 and recall is 0.6."),
        a(2, "Surprise in bits", "A model gives the correct class a probability of 1/4. What is its cross-entropy loss in bits?", "−log₂ p", "2",
            "−log₂(1/4) = 2 bits."),
        a(3, "LoRA savings", "A 4096 × 4096 weight matrix is fine-tuned with LoRA at rank 8. How many trainable parameters does that add?", "LoRA adds two thin matrices, A and B.", "65536",
            "4096·8 + 8·4096 = 65,536, against 16.8 million for the full matrix."),
        a(3, "Attention weights", "Multi-head attention with model width 512 and 8 heads uses four projection matrices (Q, K, V, output) without biases. How many parameters is that?", "Splitting into heads doesn't change the total.", "1048576",
            "4 × 512 × 512 = 1,048,576."),
        a(3, "Causal mask", "A causal transformer reads 1,000 tokens. How many entries of one head's attention matrix are not masked?", "Token k may look at k tokens, itself included.", "500500",
            "1 + 2 + … + 1000 = 1000·1001/2 = 500,500.")
    )

    /** Accepts "3/4", "0.75", "75%", "1,048,576"; anything non-numeric is compared as text. */
    fun isCorrect(given: String, answer: String): Boolean {
        val g = number(given); val a = number(answer)
        // Whole-number answers must be exact; fractions may be rounded to two decimals.
        if (g != null && a != null) return abs(g - a) <= if (a % 1.0 == 0.0) 1e-6 else 0.0051
        fun norm(s: String) = s.lowercase().filter { !it.isWhitespace() }
        return norm(given).isNotEmpty() && norm(given) == norm(answer)
    }

    private fun number(raw: String): Double? {
        val s = raw.trim().replace(",", "").replace(" ", "").replace('−', '-')
        if (s.endsWith("%")) return s.dropLast(1).toDoubleOrNull()?.div(100)
        val parts = s.split("/")
        return when (parts.size) {
            1 -> s.toDoubleOrNull()
            2 -> { val d = parts[1].toDoubleOrNull() ?: return null; if (d == 0.0) null else parts[0].toDoubleOrNull()?.div(d) }
            else -> null
        }
    }
}
