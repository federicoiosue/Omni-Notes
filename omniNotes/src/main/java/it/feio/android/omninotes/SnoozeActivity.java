/*
 * Copyright (C) 2013-2026 Federico Iosue (omninotes@iosue.it)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package it.feio.android.omninotes;

import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_DISMISS;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_NOTIFICATION_CLICK;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_PINNED;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_POSTPONE;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_SNOOZE;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_NOTE;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_SNOOZE_DEFAULT;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.listeners.OnReminderPickedListener;
import it.feio.android.omninotes.utils.ReminderHelper;
import it.feio.android.omninotes.utils.date.DateUtils;
import it.feio.android.omninotes.utils.date.ReminderPickers;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Objects;


public class SnoozeActivity extends AppCompatActivity implements OnReminderPickedListener {

  private Note note;
  private Note[] notes;

  public static void setNextRecurrentReminder(Note note) {
    if (note == null) {
      return;
    }
    SaveNoteTask.forReminderUpdate(true)
        .executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, note);
  }

  private static void saveReminderChanges(Note note) {
    if (note == null) {
      return;
    }
    SaveNoteTask.forReminderUpdate(false)
        .executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, note);
  }

  private static void snoozeReminder(long reminder, Note note) {
    note.setAlarm(reminder);
    SaveNoteTask.forSnooze().executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, note);
    ReminderHelper.showReminderMessage(String.valueOf(reminder));
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    Note intentNote = getIntent().getParcelableExtra(INTENT_NOTE);
    if (intentNote != null) {
      note = reloadNote(intentNote);
      if (note == null || (Boolean.TRUE.equals(note.isTrashed())
          && !ACTION_PINNED.equals(getIntent().getAction()))) {
        removeNotification(intentNote);
        finish();
        return;
      }
      if (isReminderAction() && !Objects.equals(intentNote.getAlarm(), note.getAlarm())) {
        removeNotification(intentNote);
        finish();
        return;
      }
      manageNotification();
    } else {
      Object[] notesObjs = (Object[]) getIntent().getExtras().get(INTENT_NOTE);
      notes = Arrays.copyOf(notesObjs, notesObjs.length, Note[].class);
      postpone(DateUtils.getNextMinute(), null);
    }
  }

  private Note reloadNote(Note note) {
    if (note.getCreation() == null) {
      return note;
    }
    return DbHelper.getInstance().getNote(note.getCreation());
  }

  private boolean isReminderAction() {
    String action = getIntent().getAction();
    return ACTION_SNOOZE.equals(action) || ACTION_POSTPONE.equals(action);
  }

  private void manageNotification() {
    if (ACTION_DISMISS.equals(getIntent().getAction())) {
      setNextRecurrentReminder(note);
      finish();
    } else if (ACTION_SNOOZE.equals(getIntent().getAction())) {
      String snoozeDelay = Prefs.getString("settings_notification_snooze_delay", PREF_SNOOZE_DEFAULT);
      long newReminder =
          Calendar.getInstance().getTimeInMillis() + Integer.parseInt(snoozeDelay) * 60 * 1000;
      snoozeReminder(newReminder, note);
      finish();
    } else if (ACTION_POSTPONE.equals(getIntent().getAction())) {
      postpone(Long.parseLong(note.getAlarm()), note.getRecurrenceRule());
    } else {
      Intent intent = new Intent(this, MainActivity.class);
      intent.putExtra(INTENT_KEY, note.get_id());
      intent.setAction(ACTION_NOTIFICATION_CLICK);
      startActivity(intent);
      finish();
    }

    if (!ACTION_PINNED.equals(getIntent().getAction())) {
      removeNotification(note);
    }
  }

  private void postpone(Long alarm, String recurrenceRule) {
    ReminderPickers reminderPicker = new ReminderPickers(this, this);
    reminderPicker.pick(alarm, recurrenceRule);
  }

  private void removeNotification(Note note) {
    NotificationManager manager = (NotificationManager) getSystemService(
        Context.NOTIFICATION_SERVICE);
    manager.cancel(String.valueOf(note.get_id()), 0);
  }

  @Override
  public void onReminderPicked(long reminder) {
    if (note != null) {
      note.setAlarm(reminder);
    } else {
      for (Note currentNote : notes) {
        currentNote.setAlarm(reminder);
      }
    }
  }

  @Override
  public void onRecurrenceReminderPicked(String recurrenceRule) {
    if (note != null) {
      note.setRecurrenceRule(recurrenceRule);
      saveReminderChanges(note);
    } else {
      for (Note processedNotes : notes) {
        processedNotes.setRecurrenceRule(recurrenceRule);
        saveReminderChanges(processedNotes);
      }
      setResult(RESULT_OK, getIntent());
    }
    finish();
  }

}
