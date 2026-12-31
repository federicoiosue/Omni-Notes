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

import java.util.ArrayList;
import java.util.Objects;

public final class NoteMerger {

  private NoteMerger() {
  }

  public static Note mergePreservingExternalChanges(Note editor, Note original, Note current) {
    Note merged = copy(editor);
    if (current == null || original == null) {
      return merged;
    }
    boolean preservedFromCurrent = false;
    if (Objects.equals(editor.getContent(), original.getContent())) {
      merged.setContent(current.getContent());
      preservedFromCurrent = true;
    }
    if (Objects.equals(editor.getTitle(), original.getTitle())) {
      merged.setTitle(current.getTitle());
      preservedFromCurrent = true;
    }
    if (preservedFromCurrent) {
      // Preserved values belong to the current row, so keep its timestamp too: writing the
      // editor's stale one would move the note back in time.
      merged.setLastModification(current.getLastModification());
    }
    if (Objects.equals(editor.getCategory(), original.getCategory())) {
      merged.setCategory(current.getCategory());
    }
    if (Objects.equals(editor.isArchived(), original.isArchived())) {
      merged.setArchived(current.isArchived());
    }
    if (Objects.equals(editor.isTrashed(), original.isTrashed())) {
      merged.setTrashed(current.isTrashed());
    }
    if (Objects.equals(editor.getAlarm(), original.getAlarm())) {
      merged.setAlarm(current.getAlarm());
    }
    if (Objects.equals(editor.isReminderFired(), original.isReminderFired())) {
      merged.setReminderFired(current.isReminderFired());
    }
    if (Objects.equals(editor.getRecurrenceRule(), original.getRecurrenceRule())) {
      merged.setRecurrenceRule(current.getRecurrenceRule());
    }
    if (Objects.equals(editor.isLocked(), original.isLocked())) {
      merged.setLocked(current.isLocked());
    }
    if (Objects.equals(editor.isFavorite(), original.isFavorite())) {
      merged.setFavorite(current.isFavorite());
    }
    return merged;
  }

  private static Note copy(Note note) {
    Note copy = new Note(note);
    copy.setAttachmentsListOld(new ArrayList<>(note.getAttachmentsListOld()));
    return copy;
  }
}