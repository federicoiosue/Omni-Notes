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

import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.adapters.NoteAdapter;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ListFragmentNotesUpdatedTest {

  @Test
  public void singleNoteIsUpdatedAndRedrawn() throws Exception {
    var original = note(1L, "Only note");
    var updated = note(1L, "Only note");
    updated.setAlarm("123456789");
    var fixture = new Fixture(original);

    fixture.fragment.onEvent(notesUpdatedEvent(List.of(updated)));

    assertSame(updated, fixture.notes.get(0));
    verify(fixture.adapter).notifyItemChanged(0);
  }

  @Test
  public void updatedNotesKeepTheirAdapterPositionsIncludingLast() throws Exception {
    var first = note(1L, "First");
    var middle = note(2L, "Middle");
    var last = note(3L, "Last");
    var updatedFirst = note(1L, "First updated");
    var updatedLast = note(3L, "Last");
    updatedLast.setAlarm("123456789");
    var fixture = new Fixture(first, middle, last);

    fixture.fragment.onEvent(notesUpdatedEvent(List.of(updatedFirst, updatedLast)));

    assertSame(updatedFirst, fixture.notes.get(0));
    assertSame(middle, fixture.notes.get(1));
    assertSame(updatedLast, fixture.notes.get(2));
    verify(fixture.adapter).notifyItemChanged(0);
    verify(fixture.adapter, never()).notifyItemChanged(1);
    verify(fixture.adapter).notifyItemChanged(2);
  }

  private static NotesUpdatedEvent notesUpdatedEvent(List<Note> notes) {
    try (var logs = mockStatic(LogDelegate.class)) {
      return new NotesUpdatedEvent(notes);
    }
  }

  private static Note note(long id, String title) {
    var note = new Note();
    note.set_id(id);
    note.setTitle(title);
    return note;
  }

  private static final class Fixture {

    private final List<Note> notes = new ArrayList<>();
    private final NoteAdapter adapter = mock(NoteAdapter.class);
    private final ListFragment fragment = new ListFragment();

    private Fixture(Note... initialNotes) throws Exception {
      for (var note : initialNotes) {
        notes.add(note);
      }
      when(adapter.getNotes()).thenReturn(notes);
      when(adapter.getItem(anyInt())).thenAnswer(invocation -> notes.get(invocation.getArgument(0)));
      Field field = ListFragment.class.getDeclaredField("listAdapter");
      field.setAccessible(true);
      field.set(fragment, adapter);
    }
  }
}