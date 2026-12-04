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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.os.Bundle;
import android.text.Editable;
import android.widget.LinearLayout;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.databinding.FragmentDetailBinding;
import it.feio.android.omninotes.models.Note;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class DetailFragmentLockedSaveTest {

  @Test
  public void lockedUnverifiedSaveKeepsRealNoteTmpWhenViewsAreEmpty() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, false);
    var editor = new Note(persisted);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "", "");

    try (var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeSaveNote(fragment);

      assertEquals("title", editor.getTitle());
      assertEquals("content", editor.getContent());
      assertTrue(saveTasks.constructed().isEmpty());
    }
  }

  @Test
  public void lockedUnverifiedSaveAndExitNavigatesAndVerifiedSaveStillWorks() throws Exception {
    var activity = mock(MainActivity.class);
    var fragment = spy(new DetailFragment());
    var persisted = note(true, false);
    var editor = new Note(persisted);
    setField(fragment, "mainActivity", activity);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setField(fragment, "afterSavedReturnsToList", false);
    setBinding(fragment, "", "");
    doReturn(true).when(fragment).isAdded();
    doReturn("").when(fragment).getString(anyInt());

    try (var saveTasks = mockConstruction(SaveNoteTask.class)) {
      fragment.saveAndExit();

      assertEquals("title", editor.getTitle());
      assertEquals("content", editor.getContent());
      assertTrue(saveTasks.constructed().isEmpty());
      assertTrue(fragment.goBack);
      verify(activity).finish();

      editor.setPasswordChecked(true);
      setField(fragment, "goBack", false);
      setBinding(fragment, "edited title", "edited content");

      invokeSaveNote(fragment);

      assertEquals("edited title", editor.getTitle());
      assertEquals("edited content", editor.getContent());
      assertEquals(1, saveTasks.constructed().size());
    }
  }

  @Test
  public void lockedUnverifiedInstanceStateKeepsRealNoteInBundle() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, false);
    var editor = new Note(persisted);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "", "");
    var outState = mock(Bundle.class);

    invokeOnSaveInstanceState(fragment, outState);

    assertEquals("title", editor.getTitle());
    assertEquals("content", editor.getContent());
    var savedNote = ArgumentCaptor.forClass(Note.class);
    verify(outState).putParcelable(eq("noteTmp"), savedNote.capture());
    assertSame(editor, savedNote.getValue());
  }

  @Test
  public void unlockedInstanceStateCopiesViewsIntoNoteTmp() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(false, false);
    var editor = new Note(persisted);
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "edited title", "edited content");
    var outState = mock(Bundle.class);

    invokeOnSaveInstanceState(fragment, outState);

    assertEquals("edited title", editor.getTitle());
    assertEquals("edited content", editor.getContent());
    var savedNote = ArgumentCaptor.forClass(Note.class);
    verify(outState).putParcelable(eq("noteTmp"), savedNote.capture());
    assertSame(editor, savedNote.getValue());
  }

  @Test
  public void verifiedLockedInstanceStateCopiesViewsIntoNoteTmp() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, true);
    var editor = new Note(persisted);
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "edited title", "edited content");
    var outState = mock(Bundle.class);

    invokeOnSaveInstanceState(fragment, outState);

    assertEquals("edited title", editor.getTitle());
    assertEquals("edited content", editor.getContent());
  }

  @Test
  public void unlockedSaveCopiesViewsAndStartsSaveTask() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(false, false);
    var editor = new Note(persisted);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "edited title", "edited content");

    try (var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeSaveNote(fragment);

      assertEquals("edited title", editor.getTitle());
      assertEquals("edited content", editor.getContent());
      assertEquals(1, saveTasks.constructed().size());
    }
  }

  @Test
  public void verifiedLockedSaveStartsSaveTask() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, true);
    var editor = new Note(persisted);
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setBinding(fragment, "edited title", "edited content");

    try (var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeSaveNote(fragment);

      assertEquals("edited title", editor.getTitle());
      assertEquals("edited content", editor.getContent());
      assertEquals(1, saveTasks.constructed().size());
    }
  }

  @Test
  public void saveNotNeededBlocksLockedUnverifiedNote() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, false);
    var editor = new Note(persisted);
    editor.setTitle("edited");
    setField(fragment, "note", persisted);
    setField(fragment, "noteTmp", editor);

    assertTrue(invokeSaveNotNeeded(fragment));
  }

  @Test
  public void saveNotNeededAllowsUnlockedNote() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(false, false);
    var editor = new Note(persisted);
    editor.setTitle("edited");
    setField(fragment, "note", persisted);
    setField(fragment, "noteTmp", editor);

    assertFalse(invokeSaveNotNeeded(fragment));
  }

  @Test
  public void saveNotNeededAllowsVerifiedLockedNote() throws Exception {
    var fragment = new DetailFragment();
    var persisted = note(true, true);
    var editor = new Note(persisted);
    editor.setTitle("edited");
    setField(fragment, "note", persisted);
    setField(fragment, "noteTmp", editor);

    assertFalse(invokeSaveNotNeeded(fragment));
  }

  @Test
  public void lockedUnverifiedPredicateIsFalseWithoutNoteTmp() throws Exception {
    assertFalse(invokeIsNoteLockedAndUnverified(new DetailFragment()));
  }

  private static Note note(boolean locked, boolean passwordChecked) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle("title");
    note.setContent("content");
    note.setChecklist(false);
    note.setLocked(locked);
    note.setPasswordChecked(passwordChecked);
    return note;
  }

  private static void setBinding(DetailFragment fragment, String title, String content)
      throws Exception {
    var binding = mock(FragmentDetailBinding.class);
    var titleView = mock(com.neopixl.pixlui.components.edittext.EditText.class);
    var contentView = mock(com.neopixl.pixlui.components.edittext.EditText.class);
    var root = mock(LinearLayout.class);
    var titleText = editable(title);
    var contentText = editable(content);
    when(titleView.getText()).thenReturn(titleText);
    when(contentView.getText()).thenReturn(contentText);
    when(root.findViewById(R.id.detail_content)).thenReturn(contentView);
    setField(binding, "detailTitle", titleView);
    setField(binding, "detailRoot", root);
    setField(fragment, "binding", binding);
  }

  private static Editable editable(String value) {
    var editable = mock(Editable.class);
    when(editable.toString()).thenReturn(value);
    return editable;
  }

  private static void invokeSaveNote(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("saveNote");
    method.setAccessible(true);
    method.invoke(fragment);
  }

  private static void invokeOnSaveInstanceState(DetailFragment fragment, Bundle outState)
      throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("onSaveInstanceState", Bundle.class);
    method.setAccessible(true);
    method.invoke(fragment, outState);
  }

  private static boolean invokeSaveNotNeeded(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("saveNotNeeded");
    method.setAccessible(true);
    return (boolean) method.invoke(fragment);
  }

  private static boolean invokeIsNoteLockedAndUnverified(DetailFragment fragment)
      throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("isNoteLockedAndUnverified");
    method.setAccessible(true);
    return (boolean) method.invoke(fragment);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}