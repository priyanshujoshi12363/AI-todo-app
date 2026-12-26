package com.example.voicetodo.practice

enum class FactTopic(val label: String) { CHIPS("Chips"), POWER("Power"), MODELS("Models"), HISTORY("History"), SCIENCE("Science") }

/** [big] is the number or phrase to remember, [search] finds a video about it. */
data class AiFact(val topic: FactTopic, val big: String, val text: String, val source: String, val link: String, val search: String)

/** Each fact was checked against the page it links to. */
object AiFacts {
    private fun arxiv(id: String) = "https://arxiv.org/abs/$id"
    val ALL = listOf(
        AiFact(FactTopic.CHIPS, "80 billion", "transistors sit on one NVIDIA H100, a chip of 814 mm². The first microprocessor, the Intel 4004 of 1971, had about 2,300.", "Wikipedia, Hopper", "https://en.wikipedia.org/wiki/Hopper_(microarchitecture)", "how nvidia h100 gpu works"),
        AiFact(FactTopic.CHIPS, "50,000 a second", "That's how often a laser hits falling drops of tin inside an ASML machine. Each flash makes the extreme ultraviolet light that prints the newest chips.", "ASML", "https://www.asml.com/en/products/euv-lithography-systems", "asml euv machine explained"),
        AiFact(FactTopic.CHIPS, "One wafer, one chip", "Cerebras doesn't cut its wafer up. Its chip covers 46,225 mm², with 4 trillion transistors and 900,000 cores.", "Cerebras", "https://www.cerebras.ai/chip", "cerebras wafer scale engine explained"),
        AiFact(FactTopic.CHIPS, "72 GPUs act as one", "In NVIDIA's GB200 NVL72, one liquid-cooled rack links them at 130 terabytes per second.", "NVIDIA", "https://www.nvidia.com/en-us/data-center/gb200-nvl72/", "nvidia gb200 nvl72 explained"),
        AiFact(FactTopic.CHIPS, "65,536 multipliers", "The heart of Google's first TPU is a grid that does 65,536 small multiplications at once, for 92 trillion operations a second.", "Google, TPU paper", arxiv("1704.04760"), "how google tpu works systolic array"),
        AiFact(FactTopic.CHIPS, "Memory in towers", "High Bandwidth Memory stacks 4 to 16 memory chips on top of each other, wired straight through the silicon. AI chips often wait for memory more than for maths.", "Wikipedia, HBM", "https://en.wikipedia.org/wiki/High_Bandwidth_Memory", "high bandwidth memory hbm explained"),
        AiFact(FactTopic.CHIPS, "A number made for AI", "bfloat16 was invented at Google Brain. It keeps the range of a 32-bit number in 16 bits by giving up precision, which neural networks barely notice.", "Wikipedia, bfloat16", "https://en.wikipedia.org/wiki/Bfloat16_floating-point_format", "bfloat16 floating point deep learning"),
        AiFact(FactTopic.POWER, "Moving beats maths", "Fetching a number from DRAM took 640 picojoules in a 2016 study. Adding two of them took 0.9. Data movement costs around 700 times more than the sum.", "EIE paper, Stanford", arxiv("1602.01528"), "memory wall ai chips explained"),
        AiFact(FactTopic.POWER, "700 watts each", "Meta trained Llama 3 405B on up to 16,000 H100 GPUs, each drawing up to 700 watts.", "Llama 3 paper", arxiv("2407.21783"), "inside ai data center gpus power"),
        AiFact(FactTopic.POWER, "3 minutes of talking", "Google worked out that if people used voice search for 3 minutes a day on ordinary processors, it would have to double its data centres. So it built its own chip.", "Google, TPU paper", arxiv("1704.04760"), "why google built the tpu"),
        AiFact(FactTopic.POWER, "0.4 kWh", "is roughly what GPT-3 needed to write 100 pages, according to its authors. Training was the expensive part.", "GPT-3 paper", arxiv("2005.14165"), "how much energy does ai use"),
        AiFact(FactTopic.POWER, "419 surprises", "During 54 days of training Llama 3 405B, the machines were interrupted unexpectedly 419 times. About 78% were traced to hardware, confirmed or suspected.", "Llama 3 paper", arxiv("2407.21783"), "training large language models hardware failures"),
        AiFact(FactTopic.MODELS, "12 hours", "The first Transformer, the design behind today's chatbots, trained in 12 hours on 8 GPUs.", "Attention Is All You Need", arxiv("1706.03762"), "attention is all you need explained"),
        AiFact(FactTopic.MODELS, "Smaller won", "Chinchilla had 70 billion parameters and beat Gopher with 280 billion. The computing budget was the same, but it read about 4 times more text.", "Chinchilla paper", arxiv("2203.15556"), "chinchilla scaling laws explained"),
        AiFact(FactTopic.MODELS, "5% awake", "DeepSeek-V3 has 671 billion parameters but uses only 37 billion for each token. The rest sleep until a token needs them.", "DeepSeek-V3 paper", arxiv("2412.19437"), "mixture of experts explained"),
        AiFact(FactTopic.MODELS, "−1, 0 or 1", "BitNet b1.58 stores every weight as one of just three values and swaps most multiplication for addition.", "BitNet paper", arxiv("2402.17764"), "bitnet 1.58 bit llm explained"),
        AiFact(FactTopic.MODELS, "175 billion on one GPU", "GPTQ squeezed a model that size into 3 or 4 bits per weight, small enough to run on a single GPU. The same idea puts the AI in this app on your phone.", "GPTQ paper", arxiv("2210.17323"), "llm quantization explained"),
        AiFact(FactTopic.HISTORY, "Two gaming cards", "AlexNet started the deep learning boom in 2012. It trained for five to six days on two GTX 580 graphics cards with 3 GB each.", "Wikipedia, AlexNet", "https://en.wikipedia.org/wiki/AlexNet", "alexnet 2012 story"),
        AiFact(FactTopic.HISTORY, "14 million photos", "ImageNet was labelled by hand by thousands of people online. When it appeared in 2009 it was shown as a poster. Three years later it changed AI.", "Wikipedia, ImageNet", "https://en.wikipedia.org/wiki/ImageNet", "imagenet fei-fei li story"),
        AiFact(FactTopic.HISTORY, "1966", "The first famous chatbot, ELIZA, mostly turned your words back into questions. Its maker was shocked that people, including his secretary, treated it as if it had feelings.", "Wikipedia, ELIZA", "https://en.wikipedia.org/wiki/ELIZA", "eliza first chatbot 1966"),
        AiFact(FactTopic.HISTORY, "200 million positions", "Deep Blue checked that many every second when it beat Kasparov in 1997.", "Wikipedia, Deep Blue", "https://en.wikipedia.org/wiki/Deep_Blue_(chess_computer)", "deep blue vs kasparov 1997"),
        AiFact(FactTopic.HISTORY, "Move 37", "AlphaGo played a move that a human would choose about 1 time in 10,000. It helped win the game, and players changed how they think about Go.", "Google DeepMind", "https://deepmind.google/research/alphago/", "alphago move 37"),
        AiFact(FactTopic.SCIENCE, "Fewer, but better", "AlphaZero looked at 80 thousand chess positions a second and Stockfish at 70 million. AlphaZero won the match by knowing which ones matter.", "AlphaZero paper", arxiv("1712.01815"), "alphazero vs stockfish"),
        AiFact(FactTopic.SCIENCE, "60 years, then a jump", "Scientists worked out about 170,000 protein shapes in 60 years. AlphaFold took on the more than 200 million that are known, and its makers shared the 2024 Nobel Prize in Chemistry.", "Wikipedia, AlphaFold", "https://en.wikipedia.org/wiki/AlphaFold", "alphafold explained"),
        AiFact(FactTopic.SCIENCE, "56 years later", "In 2025 AlphaEvolve found a way to multiply 4 × 4 complex matrices with 48 multiplications, the first improvement on Strassen's 1969 method for that case.", "AlphaEvolve paper", arxiv("2506.13131"), "alphaevolve matrix multiplication"),
        AiFact(FactTopic.SCIENCE, "It clicks later", "A small network can memorise its examples, look stuck for ages, and then suddenly understand the rule. Researchers call it grokking.", "Grokking paper", arxiv("2201.02177"), "grokking neural networks explained")
    )
}
