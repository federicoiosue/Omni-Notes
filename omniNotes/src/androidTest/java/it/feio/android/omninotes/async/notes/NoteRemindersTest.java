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

package it.feio.android.omninotes.async.notes;

import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_NOTE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.lazygeniouz.dfc.file.DocumentFileCompat;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.BackupHelper;
import it.feio.android.omninotes.helpers.notifications.NotificationChannels.NotificationChannelNames;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.receiver.AlarmReceiver;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.ParcelableUtil;
import it.feio.android.omninotes.utils.ReminderHelper;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Notes with reminders that are trashed or deleted must not leave a pending alarm behind, otherwise
 * a fired reminder would resurrect them (see issues #1031 and #1032)
 */
@RunWith(AndroidJUnit4.class)
public class NoteRemindersTest extends BaseAndroidTestCase {

  @Test
  public void trashingNoteCancelsItsReminder() {
    var note = createRemindedNote("Trash rearm");
    var context = OmniNotes.getAppContext();
    assertTrue(ReminderHelper.checkReminder(context, note));

    note.setTrashed(true);
    new SaveNoteTask(false).doInBackground(note);

    assertFalse(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void untrashingNoteRestoresItsReminder() {
    var note = createRemindedNote("Restore rearm");
    var context = OmniNotes.getAppContext();
    note.setTrashed(true);
    new SaveNoteTask(false).doInBackground(note);
    assertFalse(ReminderHelper.checkReminder(context, note));

    note.setTrashed(false);
    new SaveNoteTask(false).doInBackground(note);

    assertTrue(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void restoringFromTrashNavigationReArmsReminder() {
    var context = OmniNotes.getAppContext();
    var note = createRemindedNote("Restore navigation rearm");
    ReminderHelper.removeReminder(context, note);
    assertFalse(ReminderHelper.checkReminder(context, note));

    new NoteProcessorTrash(List.of(note), false).processNote(note);

    assertTrue(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void reArmingAnExpiredReminderIsANoOp() {
    var context = OmniNotes.getAppContext();
    var note = createRemindedNote("Expired rearm");
    note.setAlarm(Calendar.getInstance().getTimeInMillis() - 60_000);
    dbHelper.updateNote(note, false);
    ReminderHelper.removeReminder(context, note);
    assertFalse(ReminderHelper.checkReminder(context, note));

    ReminderHelper.addReminder(context, note);

    assertFalse(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void deletingNoteCancelsItsReminder() {
    var note = createRemindedNote("Delete rearm");
    var context = OmniNotes.getAppContext();
    assertTrue(ReminderHelper.checkReminder(context, note));

    new NoteProcessorDelete(List.of(note)).processNote(note);

    assertFalse(ReminderHelper.checkReminder(context, note));
    assertNull(dbHelper.getNote(note.get_id()));
  }

  @Test
  public void reminderUpdateSkipsWriteWhenTrashedAfterInitialLoad() throws Exception {
    var context = OmniNotes.getAppContext();
    var note = createRemindedNote("Interleaved trash");
    ReminderHelper.removeReminder(context, note);
    showPinnedNotification(note);
    var originalAlarm = note.getAlarm();
    var source = new Note(note) {
      private boolean trashOnAlarmRead = true;

      @Override
      public String getAlarm() {
        String alarm = super.getAlarm();
        if (trashOnAlarmRead) {
          trashOnAlarmRead = false;
          var stored = dbHelper.getNote(note.get_id());
          assertFalse("trash must happen after the active row was loaded", stored.isTrashed());
          new NoteProcessorTrash(List.of(note), true).processNote(note);
        }
        return alarm;
      }
    };

    var saved = runReminderUpdate(source, false);

    assertNull(saved);
    var reloaded = dbHelper.getNote(note.get_id());
    assertTrue(reloaded.isTrashed());
    assertEquals(originalAlarm, reloaded.getAlarm());
    assertFalse(ReminderHelper.checkReminder(context, note));
    assertFalse(isPinnedNotificationActive(note));
  }

  @Test
  public void reminderUpdateSkipsSchedulingWhenTrashedDuringWrite() throws Exception {
    var context = OmniNotes.getAppContext();
    var note = createRemindedNote("Interleaved write");
    ReminderHelper.removeReminder(context, note);
    var db = dbHelper.getDatabase(true);
    db.execSQL("CREATE TRIGGER trash_after_reminder_write AFTER UPDATE OF "
        + DbHelper.KEY_REMINDER + " ON " + DbHelper.TABLE_NOTES
        + " BEGIN UPDATE " + DbHelper.TABLE_NOTES
        + " SET " + DbHelper.KEY_TRASHED + " = 1 WHERE " + DbHelper.KEY_ID
        + " = NEW." + DbHelper.KEY_ID + "; END;");
    try {
      var saved = runReminderUpdate(new Note(note), true);

      assertNull(saved);
    } finally {
      db.execSQL("DROP TRIGGER IF EXISTS trash_after_reminder_write");
    }
    var reloaded = dbHelper.getNote(note.get_id());
    assertTrue(reloaded.isTrashed());
    assertFalse(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void firedAlarmOfTrashedNoteIsIgnored() {
    var context = OmniNotes.getAppContext();
    var note = createRemindedNote("Trashed alarm");
    var staleCopy = ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);
    new NoteProcessorTrash(List.of(note), true).processNote(note);

    var intent = new Intent(context, AlarmReceiver.class);
    intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(staleCopy));
    new AlarmReceiver().onReceive(context, intent);

    var reloaded = dbHelper.getNote(note.get_id());
    assertTrue(reloaded.isTrashed());
    assertEquals(note.getAlarm(), reloaded.getAlarm());
    assertFalse(ReminderHelper.checkReminder(context, note));
    assertFalse(isPinnedNotificationActive(note));
  }

  @Test
  public void firedAlarmOfDeletedNoteIsNotRestored() {
    var note = createRemindedNote("Reset note");
    dbHelper.deleteNote(note);

    var intent = new Intent(OmniNotes.getAppContext(), AlarmReceiver.class);
    intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(note));
    new AlarmReceiver().onReceive(OmniNotes.getAppContext(), intent);

    assertNull(dbHelper.getNote(note.get_id()));
  }

  @Test
  public void restoringBackupCancelsAlarmsOfRemindersNotInBackup() throws IOException {
    var context = OmniNotes.getAppContext();
    var backupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("restoreBackup").toFile());

    var note = createTestNote("Import note", "backup body", 0);
    BackupHelper.exportNote(backupDir, note);

    note.setAlarm(Calendar.getInstance().getTimeInMillis() + 60_000);
    dbHelper.updateNote(note, false);
    ReminderHelper.addReminder(context, note);
    assertTrue(ReminderHelper.checkReminder(context, note));

    BackupHelper.restoreNotes(backupDir);
    ReminderHelper.scheduleAllReminders(context);

    assertNull(dbHelper.getNote(note.get_id()).getAlarm());
    assertFalse(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void restoringBackupCancelsAllStaleAlarmsBeforeRescheduling() throws IOException {
    var context = OmniNotes.getAppContext();
    var backupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("restoreBackupMultipleReminders").toFile());
    long baseCreation = Calendar.getInstance().getTimeInMillis() + 1_000_000L;
    var staleNotes = new ArrayList<Note>();
    Note restoredReminder = null;
    try {
      for (int i = 0; i < 3; i++) {
        var note = createNote("Stale reminder " + i, baseCreation + i);
        BackupHelper.exportNote(backupDir, note);

        note.setAlarm(Calendar.getInstance().getTimeInMillis() + 60_000 + i);
        dbHelper.updateNote(note, false);
        ReminderHelper.addReminder(context, note);
        assertTrue(ReminderHelper.checkReminder(context, note));
        staleNotes.add(note);
      }

      restoredReminder = createRemindedNote("Restored reminder");
      BackupHelper.exportNote(backupDir, restoredReminder);
      ReminderHelper.removeReminder(context, restoredReminder);
      assertFalse(ReminderHelper.checkReminder(context, restoredReminder));

      BackupHelper.restoreNotes(backupDir);

      for (var note : staleNotes) {
        assertFalse("Stale alarm not cancelled for note " + note.get_id(),
            ReminderHelper.checkReminder(context, note));
      }
      assertFalse(ReminderHelper.checkReminder(context, restoredReminder));

      ReminderHelper.scheduleAllReminders(context);

      for (var note : staleNotes) {
        assertFalse("Stale alarm re-armed for note " + note.get_id(),
            ReminderHelper.checkReminder(context, note));
        assertNull(dbHelper.getNote(note.get_id()).getAlarm());
      }
      assertTrue(ReminderHelper.checkReminder(context, restoredReminder));
    } finally {
      for (var note : staleNotes) {
        ReminderHelper.removeReminder(context, note);
      }
      if (restoredReminder != null) {
        ReminderHelper.removeReminder(context, restoredReminder);
      }
      if (backupDir.exists()) {
        backupDir.delete();
      }
    }
  }

  @Test
  public void restoringBackupSchedulesRemindersFoundInBackup() throws IOException {
    var context = OmniNotes.getAppContext();
    var backupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("restoreBackupWithReminder").toFile());

    var note = createRemindedNote("Import note");
    BackupHelper.exportNote(backupDir, note);
    ReminderHelper.removeReminder(context, note);
    assertFalse(ReminderHelper.checkReminder(context, note));

    BackupHelper.restoreNotes(backupDir);
    ReminderHelper.scheduleAllReminders(context);

    assertTrue(ReminderHelper.checkReminder(context, note));
  }

  @Test
  public void killedAlarmOfRestoredNoteDoesNotOverwriteIt() {
    var note = createRemindedNote("Import note");
    var staleCopy = ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);

    var restored = dbHelper.getNote(note.get_id());
    restored.setAlarm(null);
    restored.setContent("backup body edited after restore");
    dbHelper.updateNote(restored, false);

    var intent = new Intent(OmniNotes.getAppContext(), AlarmReceiver.class);
    intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(staleCopy));
    new AlarmReceiver().onReceive(OmniNotes.getAppContext(), intent);

    var currentNote = dbHelper.getNote(note.get_id());
    assertEquals("backup body edited after restore", currentNote.getContent());
    assertNull(currentNote.getAlarm());
  }

  @Test
  public void firedAlarmOfExistingReminderIsApplied() {
    var note = createRemindedNote("Legitimate fire");
    note.setArchived(true);
    dbHelper.updateNote(note, false);

    fireAlarmAndAwait(note);

    var currentNote = dbHelper.getNote(note.get_id());
    assertFalse(currentNote.isArchived());
    assertEquals(note.getAlarm(), currentNote.getAlarm());
  }

  @Test
  public void firedAlarmKeepsCategoryAndContentChangedAfterScheduling() {
    var category = new Category(9301L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    var note = createRemindedNote("Stale alarm");
    var staleCopy = ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);

    var currentNote = dbHelper.getNote(note.get_id());
    currentNote.setCategory(category);
    currentNote.setContent("current content with #work");
    dbHelper.updateNote(currentNote, false);

    fireAlarmAndAwait(staleCopy);

    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(category, reloaded.getCategory());
    assertEquals("current content with #work", reloaded.getContent());
  }

  @Test
  public void firedRecurringAlarmAdvancesReminderWithoutRevertingCategory() {
    var category = new Category(9302L, "Recurring", "recurring category", "#654321");
    dbHelper.updateCategory(category);
    var note = createRemindedNote("Recurring stale alarm");
    note.setRecurrenceRule("FREQ=DAILY;COUNT=30;WKST=MO");
    dbHelper.updateNote(note, false);
    ReminderHelper.addReminder(OmniNotes.getAppContext(), note);
    var staleCopy = ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);

    var currentNote = dbHelper.getNote(note.get_id());
    currentNote.setCategory(category);
    currentNote.setContent("current recurring content");
    dbHelper.updateNote(currentNote, false);

    fireAlarmAndAwait(staleCopy);

    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(category, reloaded.getCategory());
    assertEquals("current recurring content", reloaded.getContent());
    assertNotEquals(staleCopy.getAlarm(), reloaded.getAlarm());
  }

  private Note runReminderUpdate(Note source, boolean useCurrentReminder) throws Exception {
    var task = SaveNoteTask.forReminderUpdate(useCurrentReminder);
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> task.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, source));
    return task.get(5, TimeUnit.SECONDS);
  }

  private void showPinnedNotification(Note note) {
    new NotificationsHelper(OmniNotes.getAppContext())
        .createOngoingNotification(NotificationChannelNames.PINNED,
            R.drawable.ic_stat_notification, note.getTitle(), null)
        .setMessage(note.getContent())
        .show(note.get_id());
  }

  private boolean isPinnedNotificationActive(Note note) {
    var notificationManager = (NotificationManager) OmniNotes.getAppContext()
        .getSystemService(Context.NOTIFICATION_SERVICE);
    for (var activeNotification : notificationManager.getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(note.get_id()).equals(activeNotification.getTag())) {
        return true;
      }
    }
    return false;
  }

  private void fireAlarmAndAwait(Note note) {
    var latch = new CountDownLatch(1);
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent event) {
        latch.countDown();
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      var intent = new Intent(OmniNotes.getAppContext(), AlarmReceiver.class);
      intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(note));
      new AlarmReceiver().onReceive(OmniNotes.getAppContext(), intent);
      if (!latch.await(5, TimeUnit.SECONDS)) {
        fail("Timed out waiting for the reminder save");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      fail("Interrupted waiting for the reminder save");
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  private Note createRemindedNote(String title) {
    var note = createNote(title, Calendar.getInstance().getTimeInMillis());
    note.setAlarm(Calendar.getInstance().getTimeInMillis() + 60_000);
    dbHelper.updateNote(note, false);
    ReminderHelper.addReminder(OmniNotes.getAppContext(), note);
    return note;
  }

  private Note createNote(String title, long creation) {
    var note = new Note();
    note.setTitle(title);
    note.setContent("content");
    note.setCreation(creation);
    dbHelper.updateNote(note, false);
    return note;
  }
}
