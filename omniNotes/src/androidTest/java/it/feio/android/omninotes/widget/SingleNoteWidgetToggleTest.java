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

package it.feio.android.omninotes.widget;

import static it.feio.android.checklistview.interfaces.Constants.CHECKED_SYM;
import static it.feio.android.checklistview.interfaces.Constants.UNCHECKED_SYM;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.database.DatabaseUtils;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SingleNoteWidgetToggleTest extends BaseAndroidTestCase {

  @Test
  public void toggleUpdatesOnlyTheRequestedChecklistLine() {
    String original = "Before\n" + UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread\nAfter";
    Note note = createTestNote("Checklist", original, 0, 1000L);

    boolean updated = SingleNoteWidgetActionReceiver.toggleChecklistItem(testContext,
        note.get_id(), 1, SingleNoteWidgetActionReceiver.contentToken(original), false);

    assertTrue(updated);
    assertEquals("Before\n" + CHECKED_SYM + "milk\n" + CHECKED_SYM + "bread\nAfter",
        dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void differentContentTokenDoesNotWrite() {
    String original = "Before\n" + UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    Note note = createTestNote("Checklist", original, 0, 1000L);

    boolean updated = SingleNoteWidgetActionReceiver.toggleChecklistItem(testContext,
        note.get_id(), 1, SingleNoteWidgetActionReceiver.contentToken(original) + 1, false);

    assertFalse(updated);
    assertEquals(original, dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void checkedStateMismatchDoesNotWrite() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);

    boolean updated = SingleNoteWidgetActionReceiver.toggleChecklistItem(testContext,
        note.get_id(), 0, SingleNoteWidgetActionReceiver.contentToken(original), true);

    assertFalse(updated);
    assertEquals(original, dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void trashedNoteIsNotToggled() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);
    dbHelper.trashNote(note, true);

    boolean updated = SingleNoteWidgetActionReceiver.toggleChecklistItem(testContext,
        note.get_id(), 0, SingleNoteWidgetActionReceiver.contentToken(original), false);

    assertFalse(updated);
    assertEquals(original, dbHelper.getNote(note.get_id()).getContent());
  }

  @Test
  public void lockedNoteIsNotToggled() {
    String original = UNCHECKED_SYM + "milk";
    Note note = createTestNote("Checklist", original, 0, 1000L);
    ContentValues values = new ContentValues();
    values.put(DbHelper.KEY_LOCKED, 1);
    dbHelper.getDatabase(true).update(DbHelper.TABLE_NOTES, values,
        DbHelper.KEY_ID + " = ?", new String[]{String.valueOf(note.get_id())});

    boolean updated = SingleNoteWidgetActionReceiver.toggleChecklistItem(testContext,
        note.get_id(), 0, SingleNoteWidgetActionReceiver.contentToken(original), false);

    assertFalse(updated);
    assertEquals(original, getStoredContent(note.get_id()));
  }

  private String getStoredContent(long noteId) {
    return DatabaseUtils.stringForQuery(dbHelper.getDatabase(true),
        "SELECT " + DbHelper.KEY_CONTENT + " FROM " + DbHelper.TABLE_NOTES
            + " WHERE " + DbHelper.KEY_ID + " = ?",
        new String[]{String.valueOf(noteId)});
  }

}