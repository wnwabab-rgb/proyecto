package app.done.dynamic.features.categorylock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.flowOf
import org.koin.compose.koinInject
import app.done.dynamic.core.categorylock.firstUnsealed
import app.done.dynamic.core.categorylock.sealedCategoryIds
import app.done.dynamic.core.customize.CustomizationStore
import app.done.dynamic.core.database.dao.ChannelDao
import app.done.dynamic.core.database.entity.ReminderEntity
import app.done.dynamic.core.model.MediaType
import app.done.dynamic.core.reminder.ReminderManager

/**
 * The programme reminder to bring up now for [profileId], null when none is due. One on a channel
 * filed under a locked category waits: it neither asks nor switches until the PIN opens the
 * category, so a reminder cannot show or tune what the lock keeps out of sight.
 */
@Composable
internal fun rememberDueReminder(profileId: Long?): ReminderEntity? {
    val reminders = koinInject<ReminderManager>()
    val customize = koinInject<CustomizationStore>()
    val channels = koinInject<ChannelDao>()
    val due = remember(profileId, reminders, customize, channels) {
        if (profileId == null) flowOf(null)
        else reminders.due.firstUnsealed(profileId, customize.sealedCategoryIds(profileId, MediaType.LIVE)) {
            channels.getById(it)?.categoryId
        }
    }
    val reminder by due.collectAsStateWithLifecycle(null)
    return reminder
}
