package com.example.voicetodo.data

import android.content.Context
import com.example.voicetodo.notify.ReminderScheduler
import kotlinx.coroutines.flow.Flow

/** Single source of truth: DB + reminder scheduling stay in sync here. */
class TodoRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(context).todoDao()
    private val scheduler = ReminderScheduler(appContext)

    val todos: Flow<List<Todo>> = dao.observeAll()

    suspend fun add(todo: Todo): Todo {
        // For contact-based actions, look up the number from contacts now.
        var toSave = todo
        val needsNumber = toSave.actionType == ActionType.CALL ||
            toSave.actionType == ActionType.SMS ||
            toSave.actionType == ActionType.WHATSAPP
        if (needsNumber && toSave.phoneNumber == null && toSave.contactName != null) {
            val number = ContactResolver.findNumber(appContext, toSave.contactName!!)
            toSave = toSave.copy(phoneNumber = number)
        }
        val id = dao.insert(toSave)
        val saved = toSave.copy(id = id)
        if (saved.dueAt != null && !saved.isDone) scheduler.schedule(saved)
        return saved
    }

    /** Mark a task done by id (used from the notification action). */
    suspend fun markDoneById(id: Long) {
        val todo = dao.byId(id) ?: return
        if (!todo.isDone) complete(todo)
    }

    /** One-off tasks close; recurring ones roll forward to their next occurrence. */
    private suspend fun complete(todo: Todo) {
        val now = System.currentTimeMillis()
        scheduler.cancel(todo.id)
        val next = todo.dueAt?.let { ReminderScheduler.rollForward(it, todo.recurrence, now) }
        if (next != null) {
            val rolled = todo.copy(dueAt = next, doneAt = now)
            dao.update(rolled)
            scheduler.schedule(rolled)
        } else {
            dao.update(todo.copy(isDone = true, doneAt = now))
        }
    }

    /** Edit an existing task and re-arm its reminder. */
    suspend fun update(todo: Todo) {
        var toSave = todo
        val needsNumber = toSave.actionType == ActionType.CALL ||
            toSave.actionType == ActionType.SMS ||
            toSave.actionType == ActionType.WHATSAPP
        if (needsNumber && toSave.phoneNumber == null && toSave.contactName != null) {
            toSave = toSave.copy(phoneNumber = ContactResolver.findNumber(appContext, toSave.contactName!!))
        }
        dao.update(toSave)
        scheduler.cancel(toSave.id)
        if (toSave.dueAt != null && !toSave.isDone) scheduler.schedule(toSave)
    }

    suspend fun toggleDone(todo: Todo) {
        if (!todo.isDone) { complete(todo); return }
        val reopened = todo.copy(isDone = false, doneAt = null)
        dao.update(reopened)
        if (reopened.dueAt != null && reopened.dueAt > System.currentTimeMillis()) scheduler.schedule(reopened)
    }

    suspend fun delete(todo: Todo) {
        scheduler.cancel(todo.id)
        dao.delete(todo)
    }

    /** Re-arm every reminder after a reboot or update, without re-firing ones from long ago. */
    suspend fun rescheduleAll() {
        val now = System.currentTimeMillis()
        dao.withReminders().filter { !it.isDone }.forEach { todo ->
            val due = todo.dueAt ?: return@forEach
            val at = if (due > now) due else ReminderScheduler.rollForward(due, todo.recurrence, now)
            when {
                at != null -> scheduler.schedule(todo.copy(dueAt = at))
                now - due < 12 * 60 * 60 * 1000L && now - due > 0 -> scheduler.schedule(todo) // missed while off
            }
        }
    }
}
