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

package it.feio.android.omninotes.db;

import static it.feio.android.checklistview.interfaces.Constants.CHECKED_SYM;
import static it.feio.android.checklistview.interfaces.Constants.UNCHECKED_SYM;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.database.DatabaseUtils;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DbHelperChecklistToggleTest extends BaseAndroidTestCase {

  @Test
  public void writeWithMatchingExpectedContentPersists() {
    String original = UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    String updated = CHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    Note note = createTestNote("Checklist", original, 0, 1000L);

    assertTrue(dbHelper.updateNoteContent(note.get_id(), original, updated));

    Note reloaded = dbHelper.getNote(note.get_id());
    assertEquals(updated, reloaded.getContent());
    assertEquals("Checklist", reloaded.getTitle());
  }

  @Test
  public void writeWithStaleExpectedContentFailsWithoutChanges() {
    String original = UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    String current = CHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    Note note = createTestNote("Checklist", original, 0, 1000L);
    assertTrue(dbHelper.updateNoteContent(note.get_id(), original, current));

    assertFalse(dbHelper.updateNoteContent(note.get_id(), original, UNCHECKED_SYM + "eggs"));

    assertEquals(current, dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void trashedNoteIsNotUpdated() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);
    dbHelper.trashNote(note, true);

    assertFalse(dbHelper.updateNoteContent(note.get_id(), original, CHECKED_SYM + "milk"));

    assertEquals(original, dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void successfulWriteAdvancesLastModification() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);

    assertTrue(dbHelper.updateNoteContent(note.get_id(), original, CHECKED_SYM + "milk"));

    assertTrue(dbHelper.getNote(note.get_id()).getLastModification() > 1000L);
  }

  @Test
  public void attachmentsRemainUntouched() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 1, 1000L);
    List<Attachment> attachmentsBefore = dbHelper.getNoteAttachments(note);
    assertEquals(1, attachmentsBefore.size());

    assertTrue(dbHelper.updateNoteContent(note.get_id(), original, CHECKED_SYM + "milk"));

    List<Attachment> attachmentsAfter = dbHelper.getNoteAttachments(note);
    assertEquals(attachmentsBefore.size(), attachmentsAfter.size());
    for (int i = 0; i < attachmentsBefore.size(); i++) {
      assertEquals(attachmentsBefore.get(i).getId(), attachmentsAfter.get(i).getId());
      assertEquals(attachmentsBefore.get(i).getUri(), attachmentsAfter.get(i).getUri());
      assertEquals(attachmentsBefore.get(i).getName(), attachmentsAfter.get(i).getName());
      assertEquals(attachmentsBefore.get(i).getSize(), attachmentsAfter.get(i).getSize());
      assertEquals(attachmentsBefore.get(i).getLength(), attachmentsAfter.get(i).getLength());
      assertEquals(attachmentsBefore.get(i).getMime_type(),
          attachmentsAfter.get(i).getMime_type());
    }
  }

  @Test
  public void lockedNoteIsNotUpdated() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);
    ContentValues values = new ContentValues();
    values.put(DbHelper.KEY_LOCKED, 1);
    dbHelper.getDatabase(true).update(DbHelper.TABLE_NOTES, values,
        DbHelper.KEY_ID + " = ?", new String[]{String.valueOf(note.get_id())});

    assertFalse(dbHelper.updateNoteContent(note.get_id(), original, CHECKED_SYM + "milk"));

    assertEquals(original, getStoredContent(note.get_id()));
  }

  private String getStoredContent(long noteId) {
    return DatabaseUtils.stringForQuery(dbHelper.getDatabase(true),
        "SELECT " + DbHelper.KEY_CONTENT + " FROM " + DbHelper.TABLE_NOTES
            + " WHERE " + DbHelper.KEY_ID + " = ?",
        new String[]{String.valueOf(noteId)});
  }

}
