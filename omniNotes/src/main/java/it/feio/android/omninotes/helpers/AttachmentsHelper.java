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


import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.apache.commons.io.FileUtils;

@UtilityClass
public class AttachmentsHelper {

  /**
   * Retrieves attachment file size
   *
   * @param attachment Attachment to evaluate
   * @return Human readable file size string
   */
  public static String getSize(Attachment attachment) {
    long sizeInKb = attachment.getSize();
    if (attachment.getSize() == 0) {
      sizeInKb = new File(attachment.getUri().getPath()).length();
    }
    return FileUtils.byteCountToDisplaySize(sizeInKb);
  }

  /**
   * Checks type of attachment
   */
  public static boolean typeOf(Attachment attachment, String... mimeTypes) {
    for (String mimeType : mimeTypes) {
      if (mimeType.equals(attachment.getMime_type())) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns old attachments that are not present anymore in the current list. Identity is based on
   * the attachment id, because parcel-restored copies are different Java instances.
   */
  public static List<Attachment> getRemovedAttachments(Note note) {
    List<Attachment> removedAttachments = new ArrayList<>();
    for (Attachment oldAttachment : note.getAttachmentsListOld()) {
      if (!containsAttachment(note.getAttachmentsList(), oldAttachment)) {
        removedAttachments.add(oldAttachment);
      }
    }
    return removedAttachments;
  }

  /**
   * Returns current attachments that were not present in the saved list. Identity is based on the
   * attachment id, because parcel-restored copies are different Java instances.
   */
  public static List<Attachment> getAddedAttachments(List<Attachment> savedAttachments,
      List<Attachment> currentAttachments) {
    List<Attachment> addedAttachments = new ArrayList<>();
    for (Attachment currentAttachment : currentAttachments) {
      if (!containsAttachment(savedAttachments, currentAttachment)) {
        addedAttachments.add(currentAttachment);
      }
    }
    return addedAttachments;
  }

  public static void retainOnlyRemovedAttachments(Note note) {
    List<Attachment> removedAttachments = getRemovedAttachments(note);
    note.getAttachmentsListOld().clear();
    note.getAttachmentsListOld().addAll(removedAttachments);
  }

  private static boolean containsAttachment(List<Attachment> attachments, Attachment candidate) {
    if (candidate.getId() == null) {
      return attachments.contains(candidate);
    }
    return containsAttachmentWithId(attachments, candidate.getId());
  }

  private static boolean containsAttachmentWithId(List<Attachment> attachments, Long id) {
    for (Attachment attachment : attachments) {
      if (id.equals(attachment.getId())) {
        return true;
      }
    }
    return false;
  }

}
