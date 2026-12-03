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

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import it.feio.android.omninotes.BaseActivity;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.models.Note;
import org.junit.Test;

public class SaveNoteTaskWidgetRefreshTest {

  @Test
  public void changedMergedSaveRefreshesWidgets() {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var original = note("original");
    var editorSnapshot = new Note(original);
    var editor = new Note(original);
    editor.setTitle("edited");
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenReturn(new Note(editor));

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      runSave(new SaveNoteTask(true, original, editorSnapshot), editor);

      widgets.verify(() -> BaseActivity.notifyAppWidgets(context));
    }
  }

  @Test
  public void unchangedMergedSaveDoesNotRefreshWidgets() {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var original = note("unchanged");
    var editorSnapshot = new Note(original);
    var editor = new Note(original);
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenReturn(new Note(original));

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      runSave(new SaveNoteTask(true, original, editorSnapshot), editor);

      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), never());
    }
  }

  @Test
  public void abortedMergedSaveDoesNotRefreshWidgets() {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var original = note("deleted");
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenReturn(null);

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      var task = new SaveNoteTask(true, original, new Note(original));
      var saved = task.doInBackground(new Note(original));
      task.onPostExecute(saved);

      assertNull(saved);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), never());
    }
  }

  @Test
  public void reminderOnlySaveDoesNotRefreshWidgets() {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var stored = note("reminder only");
    when(dbHelper.getNote(stored.get_id())).thenReturn(stored);
    when(dbHelper.updateNoteReminder(any(Note.class))).thenReturn(true);

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      var task = SaveNoteTask.forReminderUpdate(true);
      var saved = task.doInBackground(new Note(stored));
      task.onPostExecute(saved);

      assertNotNull(saved);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), never());
    }
  }

  private static void runSave(SaveNoteTask task, Note note) {
    var saved = task.doInBackground(note);
    task.onPostExecute(saved);
  }

  private static Note note(String title) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle(title);
    note.setContent("content");
    return note;
  }
}