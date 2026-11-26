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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.Tag;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ListFragmentTagWidgetRefreshTest {

  @Test
  public void taggingSelectedNotesRefreshesWidgetsOnceAfterWrites() throws Exception {
    var activity = mock(MainActivity.class);
    var dbHelper = mock(DbHelper.class);
    when(dbHelper.updateNote(any(Note.class), anyBoolean()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    var first = note(1L, "Alpha", "foo");
    var second = note(2L, "Beta", "bar");
    var calls = new ArrayList<String>();
    when(dbHelper.updateNote(any(Note.class), anyBoolean())).thenAnswer(invocation -> {
      calls.add("db");
      return invocation.getArgument(0);
    });

    try (var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class)) {
      db.when(DbHelper::getInstance).thenReturn(dbHelper);
      widgets.when(() -> BaseActivity.notifyAppWidgets(activity))
          .thenAnswer(invocation -> {
            calls.add("widget");
            return null;
          });
      var fragment = new ListFragment();
      setField(fragment, "mainActivity", activity);
      selectedNotes(fragment).add(first);
      selectedNotes(fragment).add(second);

      tagNotesExecute(fragment, List.of(new Tag("#work", 1)), new Integer[]{0},
          new Integer[]{});

      org.junit.Assert.assertEquals(List.of("db", "db", "widget"), calls);
    }
  }

  @SuppressWarnings("unchecked")
  private static List<Note> selectedNotes(ListFragment fragment) throws Exception {
    Method method = ListFragment.class.getDeclaredMethod("getSelectedNotes");
    method.setAccessible(true);
    return (List<Note>) method.invoke(fragment);
  }

  private static void tagNotesExecute(ListFragment fragment, List<Tag> tags,
      Integer[] selectedTags, Integer[] preSelectedTags) throws Exception {
    Method method = ListFragment.class
        .getDeclaredMethod("tagNotesExecute", List.class, Integer[].class, Integer[].class);
    method.setAccessible(true);
    method.invoke(fragment, tags, selectedTags, preSelectedTags);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static Note note(long id, String title, String content) {
    var note = new Note();
    note.set_id(id);
    note.setTitle(title);
    note.setContent(content);
    return note;
  }
}