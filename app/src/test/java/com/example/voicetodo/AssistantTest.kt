package com.example.voicetodo

import com.example.voicetodo.nlp.Assistant
import com.example.voicetodo.nlp.Assistant.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantTest {
    @Test fun planQuestionsAreAnsweredDirectly() {
        assertEquals(Topic.NOW, Assistant.topicOf("What should I do now?"))
        assertEquals(Topic.NOW, Assistant.topicOf("what's next"))
        assertEquals(Topic.TOMORROW, Assistant.topicOf("What's tomorrow?"))
        assertEquals(Topic.GOALS, Assistant.topicOf("How are my goals going?"))
        assertEquals(Topic.PROGRESS, Assistant.topicOf("How am I doing?"))
        assertEquals(Topic.SCHEDULE, Assistant.topicOf("show my timetable"))
    }

    @Test fun openQuestionsGoToTheModel() {
        assertNull(Assistant.topicOf("How do I reach my goals faster?"))
        assertNull(Assistant.topicOf("Explain backpropagation"))
        assertNull(Assistant.topicOf("What is a term sheet?"))
    }

    @Test fun tasksFromChat() {
        assertEquals("call papa at 6 pm and finish the deck", Assistant.taskRequest("Remind me to call papa at 6 pm and finish the deck"))
        assertEquals("buy strings", Assistant.taskRequest("add task buy strings"))
        assertNull(Assistant.taskRequest("what does add mean"))
    }
}
