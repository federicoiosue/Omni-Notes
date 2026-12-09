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
package it.feio.android.omninotes.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NoteMergerTest {

  private final Category originalCategory = new Category(1L, "Original", "original", "#111111");
  private final Category externalCategory = new Category(2L, "External", "external", "#222222");
  private final Category editorCategory = new Category(3L, "Editor", "editor", "#333333");

  @Test
  public void unchangedEditorFieldsTakeCurrentDatabaseValues() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    var current = note("database title", "database content");
    current.setCategory(externalCategory);
    current.setArchived(true);
    current.setTrashed(true);
    current.setAlarm("2000");
    current.setReminderFired(true);
    current.setRecurrenceRule("FREQ=WEEKLY");
    current.setLocked(true);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("database title", merged.getTitle());
    assertEquals("database content", merged.getContent());
    assertEquals(externalCategory, merged.getCategory());
    assertTrue(merged.isArchived());
    assertTrue(merged.isTrashed());
    assertEquals("2000", merged.getAlarm());
    assertTrue(merged.isReminderFired());
    assertEquals("FREQ=WEEKLY", merged.getRecurrenceRule());
    assertTrue(merged.isLocked());
  }

  @Test
  public void changedEditorMetadataWinsOverCurrentDatabaseValues() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    editor.setCategory(editorCategory);
    editor.setArchived(true);
    editor.setTrashed(true);
    editor.setAlarm("3000");
    editor.setReminderFired(true);
    editor.setRecurrenceRule("FREQ=MONTHLY");
    editor.setLocked(true);
    var current = note("database title", "database content");
    current.setCategory(externalCategory);
    current.setArchived(false);
    current.setTrashed(false);
    current.setAlarm("2000");
    current.setReminderFired(false);
    current.setRecurrenceRule("FREQ=WEEKLY");
    current.setLocked(false);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals(editorCategory, merged.getCategory());
    assertTrue(merged.isArchived());
    assertTrue(merged.isTrashed());
    assertEquals("3000", merged.getAlarm());
    assertTrue(merged.isReminderFired());
    assertEquals("FREQ=MONTHLY", merged.getRecurrenceRule());
    assertTrue(merged.isLocked());
  }

  @Test
  public void editorChangeOnlyWinsForFieldsItActuallyChanged() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    editor.setCategory(editorCategory);
    var current = note("database title", "database content");
    current.setCategory(externalCategory);
    current.setArchived(true);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals(editorCategory, merged.getCategory());
    assertTrue(merged.isArchived());
  }

  @Test
  public void unchangedEditorContentTakesCurrentDatabaseContent() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    var current = note("original title", "database content");

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("database content", merged.getContent());
    assertEquals("original title", merged.getTitle());
  }

  @Test
  public void changedEditorContentWinsOverCurrentDatabaseContent() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    editor.setContent("editor content");
    var current = note("original title", "database content");

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("editor content", merged.getContent());
  }

  @Test
  public void unchangedEditorTitleTakesCurrentDatabaseTitle() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    var current = note("database title", "original content");

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("database title", merged.getTitle());
    assertEquals("original content", merged.getContent());
  }

  @Test
  public void changedEditorTitleAndContentWinOverCurrentDatabaseValues() {
    var original = note("original title", "original content");
    original.setLastModification(1000L);
    var editor = new Note(original);
    editor.setLastModification(3000L);
    editor.setTitle("editor title");
    editor.setContent("editor content");
    var current = note("database title", "database content");
    current.setLastModification(2000L);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("editor title", merged.getTitle());
    assertEquals("editor content", merged.getContent());
    assertEquals(Long.valueOf(3000L), merged.getLastModification());
  }

  @Test
  public void nullEditorAndOriginalContentTakesCurrentDatabaseContent() {
    var original = note("original title", null);
    var editor = new Note(original);
    var current = note("original title", "database content");

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("database content", merged.getContent());
  }

  @Test
  public void preservedContentKeepsCurrentLastModification() {
    var original = note("original title", "original content");
    original.setLastModification(1000L);
    var editor = new Note(original);
    editor.setTitle("editor title");
    var current = note("database title", "database content");
    current.setLastModification(2000L);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertEquals("editor title", merged.getTitle());
    assertEquals("database content", merged.getContent());
    assertEquals(Long.valueOf(2000L), merged.getLastModification());
  }

  @Test
  public void discardKeepsCurrentDatabaseValues() {
    var original = note("original title", "original content");
    original.setCategory(originalCategory);
    var current = note("database title", "database content");
    current.setCategory(externalCategory);
    current.setArchived(true);
    current.setAlarm("2000");

    var merged = NoteMerger.mergePreservingExternalChanges(original, original, current);

    assertEquals("database title", merged.getTitle());
    assertEquals("database content", merged.getContent());
    assertEquals(externalCategory, merged.getCategory());
    assertTrue(merged.isArchived());
    assertEquals("2000", merged.getAlarm());
  }

  @Test
  public void mergeReturnsCopyWithoutMutatingEditor() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    var current = note("database title", "database content");
    current.setCategory(externalCategory);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, current);

    assertNotSame(editor, merged);
    assertNull(editor.getCategory());
    assertEquals(externalCategory, merged.getCategory());
  }

  @Test
  public void missingCurrentNoteKeepsEditorValues() {
    var original = note("original title", "original content");
    var editor = new Note(original);
    editor.setTitle("edited title");
    editor.setCategory(editorCategory);

    var merged = NoteMerger.mergePreservingExternalChanges(editor, original, null);

    assertEquals("edited title", merged.getTitle());
    assertEquals(editorCategory, merged.getCategory());
    assertFalse(merged.isArchived());
  }

  private Note note(String title, String content) {
    var note = new Note();
    note.setTitle(title);
    note.setContent(content);
    return note;
  }
}