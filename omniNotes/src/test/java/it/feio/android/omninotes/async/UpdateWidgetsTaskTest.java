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

package it.feio.android.omninotes.async;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import android.content.Context;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.BaseActivity;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.models.Note;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.Test;

public class UpdateWidgetsTaskTest {

  @Test
  public void changedSavesNotifyDirectlyOnceAndKeepLegacySubscriberForOrdinaryEvents() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    when(dbHelper.updateNote(any(Note.class), anyBoolean()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    var subscriber = new UpdateWidgetsTask(context).new WidgetUpdateSubscriber();

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      runSave(new SaveNoteTask(true), note("first save"));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));

      runSave(new SaveNoteTask(true), note("second save"));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(2));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("deferred"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(3));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("after unregister"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(3));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void unchangedSaveDoesNotNotifyAndKeepsLegacySubscriberRegistered() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var original = note("unchanged");
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenReturn(new Note(original));
    var subscriber = new UpdateWidgetsTask(context).new WidgetUpdateSubscriber();

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      runSave(new SaveNoteTask(true, original, new Note(original)), new Note(original));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), times(0));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("deferred"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("after unregister"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void reminderOnlySaveDoesNotNotifyAndKeepsLegacySubscriberRegistered() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var stored = note("reminder only");
    when(dbHelper.getNote(stored.get_id())).thenReturn(stored);
    when(dbHelper.updateNoteReminder(any(Note.class))).thenReturn(true);
    var subscriber = new UpdateWidgetsTask(context).new WidgetUpdateSubscriber();

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      var task = SaveNoteTask.forReminderUpdate(true);
      runSave(task, new Note(stored));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), times(0));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("deferred"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("after unregister"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void abortedSaveDoesNotNotifyAndKeepsLegacySubscriberRegistered() throws Exception {
    var context = mock(Context.class);
    var dbHelper = mock(DbHelper.class);
    var original = note("deleted");
    when(dbHelper.updateNoteMerged(any(Note.class), any(Note.class), anyBoolean()))
        .thenReturn(null);
    var subscriber = new UpdateWidgetsTask(context).new WidgetUpdateSubscriber();

    try (var omniNotes = mockStatic(OmniNotes.class);
        var db = mockStatic(DbHelper.class);
        var widgets = mockStatic(BaseActivity.class);
        var logs = mockStatic(LogDelegate.class)) {
      omniNotes.when(OmniNotes::getAppContext).thenReturn(context);
      db.when(DbHelper::getInstance).thenReturn(dbHelper);

      runSave(new SaveNoteTask(true, original, new Note(original)), new Note(original));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), times(0));

      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(note("deferred"))));
      widgets.verify(() -> BaseActivity.notifyAppWidgets(context), times(1));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  private static void runSave(SaveNoteTask task, Note note) throws Exception {
    Method doInBackground = SaveNoteTask.class.getDeclaredMethod("doInBackground", Note[].class);
    doInBackground.setAccessible(true);
    var saved = (Note) doInBackground.invoke(task, new Object[]{new Note[]{note}});
    Method onPostExecute = SaveNoteTask.class.getDeclaredMethod("onPostExecute", Note.class);
    onPostExecute.setAccessible(true);
    onPostExecute.invoke(task, new Object[]{saved});
  }

  private static Note note(String title) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle(title);
    note.setContent("content");
    return note;
  }
}