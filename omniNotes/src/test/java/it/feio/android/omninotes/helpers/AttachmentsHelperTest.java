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

package it.feio.android.omninotes.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.net.Uri;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class AttachmentsHelperTest {

  @Test
  public void removedAttachmentsMatchSavedCopiesByStableId() {
    var retained = attachment(1L, "/storage/retained.jpg");
    var removed = attachment(2L, "/storage/removed.jpg");
    var note = new Note();
    note.setAttachmentsListOld(new ArrayList<>(List.of(retained, removed)));
    note.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/retained-copy.jpg"))));

    assertEquals(List.of(removed), AttachmentsHelper.getRemovedAttachments(note));
  }

  @Test
  public void removedAttachmentsKeepIdentitySemanticsForNullIds() {
    var retained = attachment(null, "/storage/retained.jpg");
    var removed = attachment(null, "/storage/removed.jpg");
    var note = new Note();
    note.setAttachmentsListOld(new ArrayList<>(List.of(retained, removed)));
    note.setAttachmentsList(new ArrayList<>(List.of(retained)));

    assertEquals(List.of(removed), AttachmentsHelper.getRemovedAttachments(note));
  }

  @Test
  public void addedAttachmentsMatchSavedCopiesByStableId() {
    var saved = attachment(1L, "/storage/saved.jpg");
    var savedCopy = attachment(1L, "/storage/saved-copy.jpg");
    var added = attachment(2L, "/storage/added.jpg");

    var addedAttachments = AttachmentsHelper.getAddedAttachments(
        List.of(saved), List.of(savedCopy, added));

    assertEquals(List.of(added), addedAttachments);
  }

  @Test
  public void addedAttachmentsKeepIdentitySemanticsForNullIds() {
    var saved = attachment(null, "/storage/saved.jpg");
    var sameInstance = saved;
    var differentInstance = attachment(null, "/storage/saved-copy.jpg");

    assertTrue(AttachmentsHelper.getAddedAttachments(
        List.of(saved), List.of(sameInstance)).isEmpty());
    assertEquals(List.of(differentInstance), AttachmentsHelper.getAddedAttachments(
        List.of(saved), List.of(differentInstance)));
  }

  @Test
  public void intentionallyRemovedSavedAttachmentsAreNotAdded() {
    var saved = attachment(1L, "/storage/saved.jpg");

    assertTrue(AttachmentsHelper.getAddedAttachments(List.of(saved), List.of()).isEmpty());
  }

  private static Attachment attachment(Long id, String path) {
    var uri = mock(Uri.class);
    when(uri.getPath()).thenReturn(path);
    when(uri.toString()).thenReturn("file://" + path);
    var attachment = new Attachment(uri, "image/jpeg");
    attachment.setId(id);
    return attachment;
  }
}