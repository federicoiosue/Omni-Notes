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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;

public class DetailFragmentBaselineTest {

  private final Category categoryA = new Category(1L, "A", "a", "#111111");
  private final Category categoryB = new Category(2L, "B", "b", "#222222");

  @Test
  public void metadataOnlyComparisonUsesCopyAndKeepsPersistedBaseline() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setCategory(categoryB);
    editor.setArchived(true);
    editor.setTrashed(true);
    editor.setLocked(true);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);

    boolean updateLastModification = lastModificationUpdatedNeeded(fragment);

    assertFalse(updateLastModification);
    var baseline = (Note) getField(fragment, "note");
    assertEquals(categoryA, baseline.getCategory());
    assertFalse(baseline.isArchived());
    assertFalse(baseline.isTrashed());
    assertFalse(baseline.isLocked());
  }

  @Test
  public void contentChangeStillUpdatesLastModificationWithoutTouchingBaseline() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setTitle("edited");
    editor.setCategory(categoryB);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);

    boolean updateLastModification = lastModificationUpdatedNeeded(fragment);

    assertTrue(updateLastModification);
    var baseline = (Note) getField(fragment, "note");
    assertEquals("title", baseline.getTitle());
    assertEquals(categoryA, baseline.getCategory());
  }

  @Test
  public void favoriteOnlyComparisonDoesNotUpdateLastModification() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setFavorite(true);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);

    boolean updateLastModification = lastModificationUpdatedNeeded(fragment);

    assertFalse(updateLastModification);
    assertFalse(((Note) getField(fragment, "note")).isFavorite());
  }

  @Test
  public void favoriteOnlyChangeNeedsSave() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setFavorite(true);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);

    assertFalse(saveNotNeeded(fragment));
  }

  @Test
  public void successfulSaveAdvancesOriginalAndPersistedBaselines() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var saved = note("edited", "content", categoryB);
    saved.setArchived(true);
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", new Note(saved));

    onSaveFinished(fragment, saved);

    assertEquals(saved, getField(fragment, "noteOriginal"));
    assertEquals(saved, getField(fragment, "note"));
    assertEquals(saved, getField(fragment, "noteTmp"));
  }

  @Test
  public void successfulSaveLeavesEditorInputStateAlone() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setLocked(true);
    editor.setPasswordChecked(true);
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    var saved = note("title", "content", categoryA);
    saved.setLocked(true);

    onSaveFinished(fragment, saved);

    assertTrue(((Note) getField(fragment, "noteTmp")).isPasswordChecked());
    assertEquals("title", ((Note) getField(fragment, "noteTmp")).getTitle());
  }

  @Test
  public void abortedSaveLeavesBaselinesUntouched() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note("title", "content", categoryA);
    var editor = new Note(persisted);
    editor.setTitle("edited");
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);

    onSaveFinished(fragment, null);

    assertEquals(persisted, getField(fragment, "noteOriginal"));
    assertEquals(persisted, getField(fragment, "note"));
    assertEquals(editor, getField(fragment, "noteTmp"));
  }

  private static boolean lastModificationUpdatedNeeded(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("lastModificationUpdatedNeeded");
    method.setAccessible(true);
    return (boolean) method.invoke(fragment);
  }

  private static boolean saveNotNeeded(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("saveNotNeeded");
    method.setAccessible(true);
    return (boolean) method.invoke(fragment);
  }

  private static void onSaveFinished(DetailFragment fragment, Note saved) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("onSaveFinished", Note.class);
    method.setAccessible(true);
    method.invoke(fragment, new Object[]{saved});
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

  private static Note note(String title, String content, Category category) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle(title);
    note.setContent(content);
    note.setCategory(category);
    return note;
  }
}