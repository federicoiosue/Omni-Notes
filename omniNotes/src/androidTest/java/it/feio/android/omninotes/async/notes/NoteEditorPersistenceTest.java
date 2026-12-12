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
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.ParcelableUtil;
import it.feio.android.omninotes.utils.ReminderHelper;
import java.io.File;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class NoteEditorPersistenceTest extends BaseAndroidTestCase {

  private final Category externalCategory = new Category(9201L, "External", "external", "#123456");
  private final Category editorCategory = new Category(9202L, "Editor", "editor", "#654321");

  @Test
  public void savePreservesExternalMetadataAndEditorContent() {
    dbHelper.updateCategory(externalCategory);
    var original = createNote("original title", "original content");
    var editor = new Note(original);

    var external = dbHelper.getNote(original.get_id());
    external.setCategory(externalCategory);
    external.setArchived(true);
    dbHelper.updateNote(external, false);

    editor.setTitle("edited title");
    new SaveNoteTask(true, original).doInBackground(editor);

    var reloaded = dbHelper.getNote(original.get_id());
    assertEquals("edited title", reloaded.getTitle());
    assertEquals("original content", reloaded.getContent());
    assertEquals(externalCategory, reloaded.getCategory());
    assertTrue(reloaded.isArchived());
  }

  @Test
  public void discardPreservesExternalContentAndMetadata() {
    dbHelper.updateCategory(externalCategory);
    var original = createNote("original title", "original content");
    var editor = new Note(original);

    var external = dbHelper.getNote(original.get_id());
    external.setCategory(externalCategory);
    external.setArchived(true);
    external.setContent("external content");
    dbHelper.updateNote(external, false);

    editor.setTitle("discarded title");
    new SaveNoteTask(false, original).doInBackground(original);

    var reloaded = dbHelper.getNote(original.get_id());
    assertEquals("original title", reloaded.getTitle());
    assertEquals("external content", reloaded.getContent());
    assertEquals(externalCategory, reloaded.getCategory());
    assertTrue(reloaded.isArchived());
  }

  @Test
  public void saveKeepsEditorContentOverExternalContent() {
    var original = createNote("original title", "original content");
    var editor = new Note(original);

    var external = dbHelper.getNote(original.get_id());
    external.setContent("external content with #tag");
    dbHelper.updateNote(external, false);

    editor.setContent("editor content");
    new SaveNoteTask(true, original).doInBackground(editor);

    var reloaded = dbHelper.getNote(original.get_id());
    assertEquals("editor content", reloaded.getContent());
  }

  @Test
  public void saveKeepsEditorMetadataChanges() {
    dbHelper.updateCategory(externalCategory);
    dbHelper.updateCategory(editorCategory);
    var original = createNote("original title", "original content");
    var editor = new Note(original);

    var external = dbHelper.getNote(original.get_id());
    external.setCategory(externalCategory);
    external.setTrashed(true);
    dbHelper.updateNote(external, false);

    editor.setCategory(editorCategory);
    new SaveNoteTask(true, original).doInBackground(editor);

    var reloaded = dbHelper.getNote(original.get_id());
    assertEquals(editorCategory, reloaded.getCategory());
    assertTrue(reloaded.isTrashed());
  }

  @Test
  public void mergedSaveRefreshesExternalFavoriteIntoEditorAndSnapshot() {
    var original = createNote("favorite merge", "content");
    var editor = new Note(original);
    var editorSnapshot = new Note(original);
    var external = dbHelper.getNote(original.get_id());
    external.setFavorite(true);
    dbHelper.updateNote(external, false);
    editor.setTitle("edited title");

    var saved = new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertNotNull(saved);
    assertTrue(saved.isFavorite());
    assertTrue(editor.isFavorite());
    assertTrue(editorSnapshot.isFavorite());

    var followUp = new SaveNoteTask(true, saved, new Note(saved)).doInBackground(editor);

    assertNotNull(followUp);
    assertTrue(followUp.isFavorite());
    assertTrue(dbHelper.getNote(original.get_id()).isFavorite());
  }

  @Test
  public void sequentialAutoSaveAndRevertRefreshesEditorSnapshots() {
    var original = createNote("A", "content");
    var editorSnapshot = new Note(original);
    var editor = new Note(original);

    editor.setTitle("B");
    var saved = new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertEquals("B", dbHelper.getNote(original.get_id()).getTitle());
    assertEquals("B", editorSnapshot.getTitle());
    assertEquals(saved.getLastModification(), editor.getLastModification());
    assertEquals(saved.getLastModification(), editorSnapshot.getLastModification());
    original = new Note(saved);

    original = new Note(saved);
    editor.setTitle("A");
    assertTrue("saveNotNeeded would skip the second save", editor.isChanged(editorSnapshot));

    new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertEquals("A", dbHelper.getNote(original.get_id()).getTitle());
  }

  @Test
  public void revertWithStaleOriginalKeepsCurrentDatabaseValue() {
    var original = createNote("A", "content");
    var editorSnapshot = new Note(original);
    var editor = new Note(original);

    editor.setTitle("B");
    new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);
    assertEquals("B", dbHelper.getNote(original.get_id()).getTitle());

    // Real callers advance original after saving (DetailFragment.onSaveFinished);
    // with a stale baseline the revert looks untouched and the DB value wins.
    editor.setTitle("A");
    new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertEquals("B", dbHelper.getNote(original.get_id()).getTitle());
  }

  @Test
  public void deletedNoteSaveDoesNotResurrectOrScheduleReminder() {
    var note = new Note();
    note.setTitle("deleted");
    note.setContent("content");
    note.setAlarm(String.valueOf(System.currentTimeMillis() + 60_000));
    dbHelper.updateNote(note, false);
    var context = OmniNotes.getAppContext();
    ReminderHelper.addReminder(context, note);
    assertTrue(ReminderHelper.checkReminder(context, note));
    var original = dbHelper.getNote(note.get_id());
    var editor = new Note(original);
    var editorSnapshot = new Note(original);
    dbHelper.deleteNote(original);
    ReminderHelper.removeReminder(context, original);
    assertFalse(ReminderHelper.checkReminder(context, original));

    var saved = new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertNull(saved);
    assertNull(dbHelper.getNote(original.get_id()));
    assertFalse(ReminderHelper.checkReminder(context, original));
  }

  @Test
  public void mergedSaveReconcilesParcelRestoredAttachmentsById() {
    var retained = createTestAttachment("retainedAttachment");
    retained.setId(950001L);
    var removed = createTestAttachment("removedAttachment");
    removed.setId(950002L);
    var note = new Note();
    note.setTitle("attachments");
    note.setContent("content");
    note.addAttachment(retained);
    note.addAttachment(removed);
    dbHelper.updateNote(note, false);
    var original = dbHelper.getNote(note.get_id());
    var retainedPath = original.getAttachmentsList().get(0).getUri().getPath();
    var removedPath = original.getAttachmentsList().get(1).getUri().getPath();

    var editor = parcelCopy(original);
    editor.getAttachmentsList().removeIf(attachment -> attachment.getId().equals(950002L));
    var oldAttachments = parcelCopy(original);
    editor.setAttachmentsListOld(new ArrayList<>(oldAttachments.getAttachmentsList()));
    var editorSnapshot = new Note(original);

    var saved = new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertNotNull(saved);
    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(1, reloaded.getAttachmentsList().size());
    assertEquals(Long.valueOf(950001L), reloaded.getAttachmentsList().get(0).getId());
    assertTrue(new File(retainedPath).exists());
    assertFalse(new File(removedPath).exists());
    assertEquals(1, saved.getAttachmentsListOld().size());
    assertEquals(Long.valueOf(950002L), saved.getAttachmentsListOld().get(0).getId());
    assertEquals(1, editorSnapshot.getAttachmentsList().size());
    assertEquals(Long.valueOf(950001L), editorSnapshot.getAttachmentsList().get(0).getId());
    new File(retainedPath).delete();
  }

  @Test
  public void failedSaveDoesNotPublishUpdateEvent() {
    var original = createNote("deleted", "content");
    var editor = new Note(original);
    var editorSnapshot = new Note(original);
    dbHelper.deleteNote(original);
    var eventReceived = new boolean[]{false};
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent event) {
        eventReceived[0] = true;
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      var task = new SaveNoteTask(true, original, editorSnapshot);
      var saved = task.doInBackground(editor);
      task.onPostExecute(saved);
      assertNull(saved);
      assertFalse(eventReceived[0]);
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void deletedNoteSaveDoesNotDeleteAttachments() {
    var note = createTestNote("deleted with attachment", "content", 1);
    var attachmentPath = note.getAttachmentsList().get(0).getUri().getPath();
    var original = dbHelper.getNote(note.get_id());
    var editor = new Note(original);
    editor.getAttachmentsList().clear();
    editor.setAttachmentsListOld(new ArrayList<>(original.getAttachmentsList()));
    var editorSnapshot = new Note(original);
    dbHelper.deleteNote(original);

    var saved = new SaveNoteTask(true, original, editorSnapshot).doInBackground(editor);

    assertNull(saved);
    assertTrue(new File(attachmentPath).exists());
  }

  private Note parcelCopy(Note note) {
    return ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);
  }

  private Note createNote(String title, String content) {
    var note = new Note();
    note.setTitle(title);
    note.setContent(content);
    dbHelper.updateNote(note, false);
    return note;
  }

}
