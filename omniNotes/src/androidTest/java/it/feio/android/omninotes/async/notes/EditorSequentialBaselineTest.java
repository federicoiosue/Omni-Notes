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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class EditorSequentialBaselineTest extends BaseAndroidTestCase {

  private final Category categoryA = new Category(9401L, "A", "a", "#111111");
  private final Category categoryB = new Category(9402L, "B", "b", "#222222");
  private final Category categoryC = new Category(9403L, "C", "c", "#333333");
  private final Category categoryD = new Category(9404L, "D", "d", "#444444");

  @Test
  public void untouchedEditorAdoptsSequentialExternalMetadataAndReminders() throws Exception {
    createCategories();
    var persisted = createNoteWithCategory("title", "content", categoryA);
    var fragment = editorFor(persisted);

    String firstAlarm = pastAlarm(1);
    var firstExternal = dbHelper.getNote(persisted.get_id());
    firstExternal.setCategory(categoryB);
    firstExternal.setArchived(true);
    firstExternal.setAlarm(firstAlarm);
    dbHelper.updateNote(firstExternal, false);
    editor(fragment).setTitle("edited 1");
    var firstSaved = save(fragment);

    assertNotNull(firstSaved);
    var afterFirst = dbHelper.getNote(persisted.get_id());
    assertEquals("edited 1", afterFirst.getTitle());
    assertEquals(categoryB, afterFirst.getCategory());
    assertTrue(afterFirst.isArchived());
    assertEquals(firstAlarm, afterFirst.getAlarm());
    assertBaselinesMatch(fragment, afterFirst);

    String secondAlarm = pastAlarm(2);
    var secondExternal = dbHelper.getNote(persisted.get_id());
    secondExternal.setCategory(categoryC);
    secondExternal.setArchived(false);
    secondExternal.setAlarm(secondAlarm);
    dbHelper.updateNote(secondExternal, false);
    editor(fragment).setTitle("title");
    var secondSaved = save(fragment);

    assertNotNull(secondSaved);
    var afterSecond = dbHelper.getNote(persisted.get_id());
    assertEquals("title", afterSecond.getTitle());
    assertEquals(categoryC, afterSecond.getCategory());
    assertFalse(afterSecond.isArchived());
    assertEquals(secondAlarm, afterSecond.getAlarm());
    assertBaselinesMatch(fragment, afterSecond);
  }

  @Test
  public void deliberateEditorMetadataChangeAfterFirstSaveWins() throws Exception {
    createCategories();
    var persisted = createNoteWithCategory("title", "content", categoryA);
    var fragment = editorFor(persisted);

    String firstAlarm = pastAlarm(1);
    var firstExternal = dbHelper.getNote(persisted.get_id());
    firstExternal.setCategory(categoryB);
    firstExternal.setAlarm(firstAlarm);
    dbHelper.updateNote(firstExternal, false);
    editor(fragment).setTitle("edited 1");
    save(fragment);

    String secondAlarm = pastAlarm(2);
    var secondExternal = dbHelper.getNote(persisted.get_id());
    secondExternal.setCategory(categoryC);
    secondExternal.setArchived(true);
    secondExternal.setAlarm(secondAlarm);
    dbHelper.updateNote(secondExternal, false);
    var editor = editor(fragment);
    editor.setTitle("edited 2");
    editor.setCategory(categoryD);
    save(fragment);

    var reloaded = dbHelper.getNote(persisted.get_id());
    assertEquals(categoryD, reloaded.getCategory());
    assertTrue(reloaded.isArchived());
    assertEquals(secondAlarm, reloaded.getAlarm());
    assertBaselinesMatch(fragment, reloaded);
  }

  @Test
  public void abortedSaveDoesNotAdvanceEditorBaselines() throws Exception {
    createCategories();
    var persisted = createNoteWithCategory("title", "content", categoryA);
    var fragment = editorFor(persisted);
    var originalBefore = new Note((Note) getField(fragment, "noteOriginal"));
    var noteBefore = new Note((Note) getField(fragment, "note"));
    var editorBefore = new Note(editor(fragment));
    dbHelper.deleteNote(persisted);

    var saved = save(fragment);

    assertNull(saved);
    assertNull(dbHelper.getNote(persisted.get_id()));
    assertEquals(originalBefore, getField(fragment, "noteOriginal"));
    assertEquals(noteBefore, getField(fragment, "note"));
    assertEquals(editorBefore, getField(fragment, "noteTmp"));
  }

  private void createCategories() {
    dbHelper.updateCategory(categoryA);
    dbHelper.updateCategory(categoryB);
    dbHelper.updateCategory(categoryC);
    dbHelper.updateCategory(categoryD);
  }

  private Note createNoteWithCategory(String title, String content, Category category) {
    var note = createTestNote(title, content, 0);
    note.setCategory(category);
    dbHelper.updateNote(note, false);
    return note;
  }

  private static String pastAlarm(int minutes) {
    return String.valueOf(System.currentTimeMillis() - minutes * 60_000L);
  }

  private static DetailFragment editorFor(Note persisted) throws Exception {
    var fragment = new DetailFragment();
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", new Note(persisted));
    return fragment;
  }

  private static Note editor(DetailFragment fragment) throws Exception {
    return (Note) getField(fragment, "noteTmp");
  }

  private static Note save(DetailFragment fragment) throws Exception {
    boolean updateLastModification = lastModificationUpdatedNeeded(fragment);
    var original = (Note) getField(fragment, "noteOriginal");
    var snapshot = (Note) getField(fragment, "note");
    var editor = (Note) getField(fragment, "noteTmp");
    var task = new SaveNoteTask(updateLastModification, original, snapshot,
        saved -> onSaveFinished(fragment, saved));
    var saved = task.doInBackground(editor);
    task.onPostExecute(saved);
    return saved;
  }

  private static boolean lastModificationUpdatedNeeded(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("lastModificationUpdatedNeeded");
    method.setAccessible(true);
    return (boolean) method.invoke(fragment);
  }

  private static void onSaveFinished(DetailFragment fragment, Note saved) {
    try {
      Method method = DetailFragment.class.getDeclaredMethod("onSaveFinished", Note.class);
      method.setAccessible(true);
      method.invoke(fragment, new Object[]{saved});
    } catch (ReflectiveOperationException e) {
      throw new RuntimeException(e);
    }
  }

  private static void assertBaselinesMatch(DetailFragment fragment, Note persisted) throws Exception {
    assertFalse(((Note) getField(fragment, "noteOriginal")).isChanged(persisted));
    assertFalse(((Note) getField(fragment, "note")).isChanged(persisted));
    assertFalse(((Note) getField(fragment, "noteTmp")).isChanged(persisted));
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static Object getField(Object target, String name) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }
}