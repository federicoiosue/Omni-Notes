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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

import android.content.Context;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.ReminderHelper;
import it.feio.android.omninotes.utils.ShortcutHelper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.mockito.MockedStatic;

public class DetailFragmentShortcutRestoreTest {

  @Test
  public void restoringFromEditorEnablesShortcutForEditedNote() throws Exception {
    var note = new Note();
    note.set_id(42L);
    note.setTrashed(true);
    var noteTmp = new Note(note);
    var fragment = spy(new DetailFragment());
    setField(fragment, "note", note);
    setField(fragment, "noteTmp", noteTmp);
    doReturn("").when(fragment).getString(anyInt());
    doNothing().when(fragment).saveNote();

    try (var omniNotes = mockStatic(OmniNotes.class);
        var shortcuts = mockStatic(ShortcutHelper.class);
        var reminders = mockStatic(ReminderHelper.class)) {
      var context = mock(Context.class);
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);

      invokeTrashNote(fragment, false);

      shortcuts.verify(() -> ShortcutHelper.enableShortcut(eq(context), same(noteTmp)));
      reminders.verify(() -> ReminderHelper.addReminder(eq(context), same(note)));
    }
  }

  private static void invokeTrashNote(DetailFragment fragment, boolean trash) throws Exception {
    Method trashNote = DetailFragment.class.getDeclaredMethod("trashNote", boolean.class);
    trashNote.setAccessible(true);
    trashNote.invoke(fragment, trash);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = DetailFragment.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}