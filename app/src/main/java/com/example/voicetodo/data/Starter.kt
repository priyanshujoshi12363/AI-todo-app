package com.example.voicetodo.data

/** Editable starting points offered on empty screens. Nothing here is added unless the user taps it. */
object Starter {
    val DAY = """
        Weekdays 6:00-6:30am Wake up and walk
        Weekdays 6:30-7:30am Deep work on startup
        Weekdays 8:00am-2:00pm School
        Weekdays 2:00-3:00pm Lunch and rest
        Weekdays 3:00-4:30pm Homework and revision
        Weekdays 4:30-5:15pm Guitar practice
        Weekdays 5:15-6:00pm Workout
        Weekdays 6:00-8:00pm Startup build session
        Weekdays 8:00-8:45pm Dinner break
        Weekdays 8:45-9:30pm Maths problem and chess
        Weekdays 9:30-10:00pm Plan tomorrow
        Weekends 7:00-7:30am Wake up and walk
        Weekends 8:00am-12:00pm Startup build session
        Weekends 12:00-1:00pm Lunch and rest
        Weekends 2:00-4:00pm Study
        Weekends 4:00-5:00pm Guitar practice
        Weekends 5:00-6:00pm Workout
        Weekends 7:00-8:30pm AI learning project
        Weekends 9:00-9:30pm Weekly review and plan
        Daily 10:00pm-6:00am Sleep
    """.trimIndent()

    data class GoalSeed(val goal: Goal, val steps: List<String>)

    val GOALS = listOf(
        GoalSeed(
            Goal(
                title = "Build my startup", area = Area.BUILD,
                why = "Make something people want.",
                strategy = "Talk to users every week. Ship something small every week. One number to grow, nothing else matters."
            ),
            listOf(
                "Write the problem in one sentence", "Talk to 10 people who have it", "Sketch the smallest useful version",
                "Ship version 1", "Get 10 people using it weekly", "First paying customer", "100 weekly users", "Apply to an accelerator"
            )
        ),
        GoalSeed(
            Goal(
                title = "Get great at AI", area = Area.STUDY,
                strategy = "Build each idea from scratch once, then use the library."
            ),
            listOf(
                "Comfortable with Python and NumPy", "Linear regression from scratch", "Backprop by hand",
                "Train a digit classifier", "Build a tiny GPT", "Fine-tune an open model", "Publish one AI project"
            )
        ),
        GoalSeed(
            Goal(title = "Play guitar", area = Area.SKILL, strategy = "20 focused minutes a day. Slow and clean before fast."),
            listOf(
                "Clean open chords: Em, G, C, D, Am", "Change chords without stopping", "First full song",
                "F and Bm barre chords", "Minor pentatonic scale at 80 bpm", "Fingerpicking pattern", "Learn 5 songs", "Play for friends"
            )
        ),
        GoalSeed(
            Goal(title = "Get strong at chess", area = Area.SKILL, strategy = "Puzzles daily, one long game a week, review every loss."),
            listOf(
                "Solve 50 puzzles here", "Know the basic mates", "One opening as White, one as Black",
                "King and pawn endgames", "Reach 1200 rapid", "Reach 1500 rapid", "Play a tournament"
            )
        ),
        GoalSeed(
            Goal(title = "Maths beyond the syllabus", area = Area.STUDY, strategy = "One hard problem a day. Struggle 20 minutes before the hint."),
            listOf("Solve 10 hard problems", "Solve 30 hard problems", "Finish number theory basics", "Finish combinatorics basics", "Sit an olympiad paper")
        )
    )

    val HABITS = listOf("Wake up on time", "Deep work", "Move your body", "Guitar 20 min", "Read 10 pages", "No reels before 8 pm")

    val CHANNELS = listOf(
        Channel("UCcefcZRL2oaA_uBNeo5UOWg", "Y Combinator", "Founders", 0),
        Channel("UCnC8SAZzQiBGYVSKZ_S3y4Q", "Nikhil Kamath", "Founders", 1),
        Channel("UCXl4i9dYBrFOabk0xGmbkRA", "Dwarkesh Patel", "Founders", 2),
        Channel("UCSHZKyawb77ixDdsGog4iWA", "Lex Fridman", "Founders", 3),
        Channel("UCXUPKJO5MZQN11PqgIvyuvQ", "Andrej Karpathy", "AI", 0),
        Channel("UCbfYPyITQ-7l4upoX8nvctg", "Two Minute Papers", "AI", 1),
        Channel("UCBa5G_ESCn8Yd4vw5U-gIcg", "Stanford Online", "AI", 2),
        Channel("UCYO_jab_esuFRV4b17AJtAw", "3Blue1Brown", "Maths", 0),
        Channel("UCoxcjq-8xIDTYp3uz647V5A", "Numberphile", "Maths", 1),
        Channel("UCHnyfMqiRRG1u-2MsSQLbXA", "Veritasium", "Maths", 2),
        Channel("UCQHX6ViZmPsWiYSFAyS0a3Q", "GothamChess", "Chess", 0),
        Channel("UCL5YbN5WLFD8dLIegT5QAbA", "agadmator", "Chess", 1),
        Channel("UCBNkm8o5LiEVLxO8w0p2sfQ", "JustinGuitar", "Guitar", 0),
        Channel("UC7eHZXheF8nVOfwB2PEslMw", "Ashish Chanchlani", FUN, 0),
        Channel("UCqwUrj10mAEsqezcItqvwEw", "BB Ki Vines", FUN, 1),
        Channel("UCGu3oftYZmB-DKGlbR8Yrpw", "Swagger Sharma", FUN, 2),
        Channel("UCIPqzmQYnE2HyZyLkoCJ3Iw", "HardToonz", FUN, 3)
    )
}

const val FUN = "Fun"
