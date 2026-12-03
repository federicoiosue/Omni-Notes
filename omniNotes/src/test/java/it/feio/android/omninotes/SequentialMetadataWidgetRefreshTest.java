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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import android.content.Context;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.NoteMerger;
import it.feio.android.omninotes.utils.ReminderHelper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class SequentialMetadataWidgetRefreshTest {

  private final Category categoryA = new Category(1L, "A", "a", "#111111");
  private final Category categoryB = new Category(2L, "B", "b", "#222222");
  private final Category categoryC = new Category(3L, "C", "c", "#333333");

  @Test
  public void categoryAndArchiveOnlySavesRefreshOncePerSave() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var persisted = note("title", "content");
    persisted.setCategory(categoryA);
    var current = new AtomicReference<>(new Note(persisted));
    stubMergedWrites(dbHelper, current);
    var fragment = editorFor(persisted);

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      var editor = editor(fragment);
      editor.setCategory(categoryB);
      editor.setArchived(true);
      save(fragment, current);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));
      assertEquals(categoryB, current.get().getCategory());
      assertTrue(current.get().isArchived());
      assertEquals("title", current.get().getTitle());
      assertEquals("content", current.get().getContent());

      editor = editor(fragment);
      editor.setCategory(categoryC);
      editor.setArchived(false);
      save(fragment, current);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(2));
      assertEquals(categoryC, current.get().getCategory());
      assertFalse(current.get().isArchived());
      assertEquals("title", current.get().getTitle());
      assertEquals("content", current.get().getContent());
    }
  }

  @Test
  public void lockAndTrashOnlySavesRefreshOncePerSave() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var persisted = note("title", "content");
    var current = new AtomicReference<>(new Note(persisted));
    stubMergedWrites(dbHelper, current);
    var fragment = editorFor(persisted);

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class);
        var reminders = mockStatic(ReminderHelper.class);
        var notifications = mockConstruction(NotificationsHelper.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      var editor = editor(fragment);
      editor.setLocked(true);
      editor.setTrashed(true);
      save(fragment, current);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));
      assertTrue(current.get().isLocked());
      assertTrue(current.get().isTrashed());
      assertEquals("title", current.get().getTitle());
      assertEquals("content", current.get().getContent());

      editor = editor(fragment);
      editor.setLocked(false);
      editor.setTrashed(false);
      save(fragment, current);
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(2));
      assertFalse(current.get().isLocked());
      assertFalse(current.get().isTrashed());
      assertEquals("title", current.get().getTitle());
      assertEquals("content", current.get().getContent());
    }
  }

  private static void stubMergedWrites(DbHelper dbHelper, AtomicReference<Note> current) {
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenAnswer(invocation -> {
          Note editor = invocation.getArgument(0);
          Note original = invocation.getArgument(1);
          Note merged = NoteMerger.mergePreservingExternalChanges(editor, original, current.get());
          boolean updateLastModification = invocation.getArgument(2);
          merged.setCreation(current.get().getCreation());
          merged.setLastModification(
              merged.getLastModification() != null && !updateLastModification
                  ? merged.getLastModification()
                  : System.currentTimeMillis());
          current.set(new Note(merged));
          return merged;
        });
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

  private static void save(DetailFragment fragment, AtomicReference<Note> current) throws Exception {
    Method lastModification = DetailFragment.class
        .getDeclaredMethod("lastModificationUpdatedNeeded");
    lastModification.setAccessible(true);
    assertFalse((boolean) lastModification.invoke(fragment));
    var original = (Note) getField(fragment, "noteOriginal");
    var snapshot = (Note) getField(fragment, "note");
    var editor = (Note) getField(fragment, "noteTmp");
    var task = new SaveNoteTask(false, original, snapshot,
        saved -> onSaveFinished(fragment, saved));
    Method doInBackground = SaveNoteTask.class.getDeclaredMethod("doInBackground", Note[].class);
    doInBackground.setAccessible(true);
    var saved = (Note) doInBackground.invoke(task, new Object[]{new Note[]{editor}});
    Method onPostExecute = SaveNoteTask.class.getDeclaredMethod("onPostExecute", Note.class);
    onPostExecute.setAccessible(true);
    onPostExecute.invoke(task, new Object[]{saved});
    assertEquals(current.get(), saved);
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

  private static Note note(String title, String content) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle(title);
    note.setContent(content);
    note.setLastModification(1_000L);
    return note;
  }
}