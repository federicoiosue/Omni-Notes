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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.lazygeniouz.dfc.file.DocumentFileCompat;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.helpers.BackupHelper;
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

    var intent = new Intent(OmniNotes.getAppContext(), AlarmReceiver.class);
    intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(note));
    new AlarmReceiver().onReceive(OmniNotes.getAppContext(), intent);

    var currentNote = dbHelper.getNote(note.get_id());
    assertFalse(currentNote.isArchived());
    assertEquals(note.getAlarm(), currentNote.getAlarm());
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
