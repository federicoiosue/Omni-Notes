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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import android.content.Context;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.ReminderHelper;
import it.feio.android.omninotes.utils.ShortcutHelper;
import java.util.List;
import org.junit.Test;

public class NoteProcessorTrashShortcutTest {

  @Test
  public void restoringNoteReEnablesItsShortcut() {
    var note = new Note();
    note.set_id(42L);
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var shortcuts = mockStatic(ShortcutHelper.class);
        var reminders = mockStatic(ReminderHelper.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      new NoteProcessorTrash(List.of(note), false).processNote(note);

      shortcuts.verify(() -> ShortcutHelper.enableShortcut(context, note));
      reminders.verify(() -> ReminderHelper.addReminder(context, note));
    }
  }
}