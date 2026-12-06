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

import android.content.Context;
import android.os.AsyncTask;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.BaseActivity;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.AttachmentsHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.helpers.date.RecurrenceHelper;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.NoteMerger;
import it.feio.android.omninotes.utils.ReminderHelper;
import it.feio.android.omninotes.utils.StorageHelper;
import it.feio.android.omninotes.utils.date.DateUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;


public class SaveNoteTask extends AsyncTask<Note, Void, Note> {

  public interface OnSaveFinishedListener {
    void onSaveFinished(Note savedNote);
  }

  private Context context;
  private boolean updateLastModification = true;
  private final Note original;
  private final Note editorSnapshot;
  private final boolean reminderOnly;
  private final boolean useCurrentReminder;
  private final boolean advanceRecurrence;
  private final OnSaveFinishedListener saveFinishedListener;
  private boolean widgetDataChanged = true;

  public SaveNoteTask(boolean updateLastModification) {
    this(updateLastModification, null, null, null);
  }

  public SaveNoteTask(boolean updateLastModification, Note original) {
    this(updateLastModification, original, null, null);
  }

  public SaveNoteTask(boolean updateLastModification, Note original, Note editorSnapshot) {
    this(updateLastModification, original, editorSnapshot, null);
  }

  public SaveNoteTask(boolean updateLastModification, Note original, Note editorSnapshot,
      OnSaveFinishedListener saveFinishedListener) {
    this(updateLastModification, original, editorSnapshot, false, false, true,
        saveFinishedListener);
  }

  private SaveNoteTask(boolean updateLastModification, Note original, Note editorSnapshot,
      boolean reminderOnly, boolean useCurrentReminder, boolean advanceRecurrence,
      OnSaveFinishedListener saveFinishedListener) {
    super();
    this.context = OmniNotes.getAppContext();
    this.updateLastModification = updateLastModification;
    this.original = original;
    this.editorSnapshot = editorSnapshot;
    this.reminderOnly = reminderOnly;
    this.useCurrentReminder = useCurrentReminder;
    this.advanceRecurrence = advanceRecurrence;
    this.saveFinishedListener = saveFinishedListener;
  }

  /**
   * Saves only the reminder fields of a note, reloading it first so that stale snapshots can't
   * overwrite content or metadata.
   *
   * @param useCurrentReminder true to keep the stored alarm/recurrence, false to apply the values
   *                           carried by the supplied note
   */
  public static SaveNoteTask forReminderUpdate(boolean useCurrentReminder) {
    return new SaveNoteTask(false, null, null, true, useCurrentReminder, true, null);
  }

  /**
   * Saves an explicitly picked alarm without advancing its recurrence rule.
   */
  public static SaveNoteTask forSnooze() {
    return new SaveNoteTask(false, null, null, true, false, false, null);
  }

  @Override
  protected Note doInBackground(Note... params) {
    Note input = params[0];
    Note savedNote;
    if (reminderOnly) {
      savedNote = updateReminder(input);
      if (savedNote == null) {
        return null;
      }
      copyPersistedState(savedNote, input);
    } else if (original != null && input.get_id() != null) {
      Note inputAtStart = new Note(input);
      savedNote = DbHelper.getInstance().updateNoteMerged(input, original, updateLastModification);
      if (savedNote == null) {
        LogDelegate.d("Note no longer exists, save skipped");
        return null;
      }
      purgeRemovedAttachments(savedNote);
      refreshInput(input, inputAtStart, savedNote);
    } else {
      Note inputAtStart = new Note(input);
      savedNote = DbHelper.getInstance().updateNote(input, updateLastModification);
      purgeRemovedAttachments(savedNote);
      refreshInput(input, inputAtStart, savedNote);
    }
    if (editorSnapshot != null) {
      widgetDataChanged = savedNote.isChanged(editorSnapshot);
      copyPersistedState(savedNote, editorSnapshot, true);
    }
    if (Boolean.TRUE.equals(savedNote.isTrashed())) {
      ReminderHelper.removeReminder(context, savedNote);
      new NotificationsHelper(context).cancel(String.valueOf(savedNote.get_id()), 0);
    } else if (DateUtils.isFuture(savedNote.getAlarm())) {
      if (reminderOnly && !isReminderStateCurrent(savedNote)) {
        LogDelegate.d("Reminder changed or note trashed before scheduling, skipping");
        return null;
      }
      ReminderHelper.addReminder(context, savedNote);
    }
    return savedNote;
  }

  private boolean isReminderStateCurrent(Note note) {
    Note persisted = DbHelper.getInstance().getNote(note.get_id());
    return persisted != null
        && !Boolean.TRUE.equals(persisted.isTrashed())
        && Objects.equals(persisted.getAlarm(), note.getAlarm())
        && Objects.equals(persisted.getRecurrenceRule(), note.getRecurrenceRule());
  }

  private Note updateReminder(Note source) {
    if (source.get_id() == null) {
      return null;
    }
    Note current = DbHelper.getInstance().getNote(source.get_id());
    if (current == null || Boolean.TRUE.equals(current.isTrashed())) {
      return null;
    }
    if (!useCurrentReminder) {
      current.setAlarm(source.getAlarm());
      current.setRecurrenceRule(source.getRecurrenceRule());
    }
    if (advanceRecurrence) {
      long nextReminder = RecurrenceHelper.nextReminderFromRecurrenceRule(current);
      if (nextReminder > 0) {
        current.setAlarm(nextReminder);
      }
    }
    if (DateUtils.isFuture(current.getAlarm())) {
      current.setReminderFired(false);
    }
    return DbHelper.getInstance().updateNoteReminder(current) ? current : null;
  }

  private void refreshInput(Note input, Note inputAtStart, Note savedNote) {
    Note refreshed = NoteMerger.mergePreservingExternalChanges(input, inputAtStart, savedNote);
    copyPersistedState(refreshed, input);
    input.setCreation(savedNote.getCreation());
    input.setLastModification(savedNote.getLastModification());
  }

  private static void copyPersistedState(Note source, Note target) {
    copyPersistedState(source, target, false);
  }

  private static void copyPersistedState(Note source, Note target, boolean includeAttachments) {
    target.setCreation(source.getCreation());
    target.setLastModification(source.getLastModification());
    target.setTitle(source.getTitle());
    target.setContent(source.getContent());
    target.setArchived(source.isArchived());
    target.setTrashed(source.isTrashed());
    target.setAlarm(source.getAlarm());
    target.setReminderFired(source.isReminderFired());
    target.setRecurrenceRule(source.getRecurrenceRule());
    target.setLatitude(source.getLatitude());
    target.setLongitude(source.getLongitude());
    target.setAddress(source.getAddress());
    target.setCategory(source.getCategory());
    target.setLocked(source.isLocked());
    target.setChecklist(source.isChecklist());
    target.setFavorite(source.isFavorite());
    if (includeAttachments) {
      target.setAttachmentsList(new ArrayList<>(source.getAttachmentsList()));
      target.setAttachmentsListOld(new ArrayList<>(source.getAttachmentsListOld()));
    }
  }

  private void purgeRemovedAttachments(Note note) {
    AttachmentsHelper.retainOnlyRemovedAttachments(note);
    for (Attachment deletedAttachment : note.getAttachmentsListOld()) {
      StorageHelper.delete(context, deletedAttachment.getUri().getPath());
      LogDelegate.d("Removed attachment " + deletedAttachment.getUri());
    }
  }

  @Override
  protected void onPostExecute(Note note) {
    super.onPostExecute(note);
    if (note != null) {
      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note), true));
      if (!reminderOnly && widgetDataChanged) {
        BaseActivity.notifyAppWidgets(context);
      }
    }
    if (saveFinishedListener != null) {
      saveFinishedListener.onSaveFinished(note);
    }
  }

}
