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

package it.feio.android.omninotes.receiver;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.util.Calendar;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AlarmReceiverTest extends BaseAndroidTestCase {

  @Test
  public void persistFiredStateKeepsConcurrentCategoryAndContentChanges() {
    var originalCategory = new Category(9601L, "Original", "original", "#111111");
    var currentCategory = new Category(9602L, "Current", "current", "#222222");
    dbHelper.updateCategory(originalCategory);
    dbHelper.updateCategory(currentCategory);
    var note = new Note();
    note.setTitle("stale title");
    note.setContent("stale content");
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    note.setCategory(originalCategory);
    dbHelper.updateNote(note, false);
    var reloaded = dbHelper.getNote(note.get_id());
    reloaded.setArchived(true);

    var current = dbHelper.getNote(note.get_id());
    current.setTitle("current title");
    current.setContent("current content with #tag");
    current.setCategory(currentCategory);
    dbHelper.updateNote(current, false);

    var updated = new AlarmReceiver().persistFiredState(reloaded, reloaded.getAlarm());

    assertTrue(updated);
    var after = dbHelper.getNote(note.get_id());
    assertEquals("current title", after.getTitle());
    assertEquals("current content with #tag", after.getContent());
    assertEquals(currentCategory, after.getCategory());
    assertFalse(after.isArchived());
  }

  @Test
  public void persistFiredStateDoesNotResurrectDeletedNote() {
    var note = new Note();
    note.setTitle("deleted");
    note.setContent("content");
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    dbHelper.updateNote(note, false);
    var reloaded = dbHelper.getNote(note.get_id());
    dbHelper.deleteNote(note);

    var updated = new AlarmReceiver().persistFiredState(reloaded, reloaded.getAlarm());

    assertFalse(updated);
    assertNull(dbHelper.getNote(note.get_id()));
  }

  @Test
  public void persistFiredStateSkipsTrashedNote() {
    var note = new Note();
    note.setTitle("trashed");
    note.setContent("content");
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    dbHelper.updateNote(note, false);
    var reloaded = dbHelper.getNote(note.get_id());
    dbHelper.trashNote(reloaded, true);

    var updated = new AlarmReceiver().persistFiredState(reloaded, reloaded.getAlarm());

    assertFalse(updated);
    var after = dbHelper.getNote(note.get_id());
    assertTrue(after.isTrashed());
    assertEquals(reloaded.getAlarm(), after.getAlarm());
  }

  @Test
  public void persistFiredStateSkipsWhenAlarmChangedAfterReload() {
    var note = new Note();
    note.setTitle("title");
    note.setContent("content");
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    dbHelper.updateNote(note, false);
    var reloaded = dbHelper.getNote(note.get_id());
    var current = dbHelper.getNote(note.get_id());
    current.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 120_000));
    current.setContent("current content");
    dbHelper.updateNote(current, false);

    var updated = new AlarmReceiver().persistFiredState(reloaded, reloaded.getAlarm());

    assertFalse(updated);
    var after = dbHelper.getNote(note.get_id());
    assertEquals(current.getAlarm(), after.getAlarm());
    assertEquals("current content", after.getContent());
  }

}