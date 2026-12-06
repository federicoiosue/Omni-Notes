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

import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.net.Uri;
import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.afollestad.materialdialogs.MaterialDialog.SingleButtonCallback;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.StorageHelper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class DetailFragmentDiscardTest {

  @Test
  public void deletedNoteDiscardDoesNotRefreshAndExitsThroughAbortCallback() throws Exception {
    var activity = mock(MainActivity.class);
    var fragment = new DetailFragment();
    var persisted = note("title", "content");
    var editor = new Note(persisted);
    editor.setTitle("edited");
    setField(fragment, "mainActivity", activity);
    setField(fragment, "noteOriginal", new Note(persisted));
    setField(fragment, "note", new Note(persisted));
    setField(fragment, "noteTmp", editor);
    setField(fragment, "afterSavedReturnsToList", false);
    var positiveCallback = new AtomicReference<SingleButtonCallback>();
    var saveListener = new AtomicReference<SaveNoteTask.OnSaveFinishedListener>();

    try (var widgets = mockStatic(BaseActivity.class);
        var dialogs = mockConstruction(MaterialDialog.Builder.class, (builder, context) -> {
          when(builder.content(anyInt())).thenReturn(builder);
          when(builder.positiveText(anyInt())).thenReturn(builder);
          when(builder.onPositive(any())).thenAnswer(invocation -> {
            positiveCallback.set(invocation.getArgument(0));
            return builder;
          });
          when(builder.build()).thenReturn(mock(MaterialDialog.class));
        });
        var saveTasks = mockConstruction(SaveNoteTask.class, (task, context) ->
            saveListener.set((SaveNoteTask.OnSaveFinishedListener) context.arguments().get(3)))) {
      invokeDiscard(fragment);
      assertNotNull(positiveCallback.get());
      positiveCallback.get().onClick(mock(MaterialDialog.class), DialogAction.POSITIVE);

      assertNotNull(saveListener.get());
      widgets.verify(() -> BaseActivity.notifyAppWidgets(any()), never());

      saveListener.get().onSaveFinished(null);

      verify(activity).finish();
    }
  }

  @Test
  public void discardDeletesOnlyAttachmentsMissingFromSavedBaselineByStableId() throws Exception {
    var activity = mock(MainActivity.class);
    var fragment = new DetailFragment();
    var persisted = note("title", "content");
    persisted.addAttachment(attachment(1L, "/storage/saved.jpg"));
    var baseline = new Note(persisted);
    baseline.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/saved.jpg"))));
    var editor = new Note(persisted);
    editor.setTitle("edited");
    editor.addAttachment(attachment(2L, "/storage/new.jpg"));
    var noteOriginal = new Note(persisted);
    noteOriginal.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/saved.jpg"))));
    setField(fragment, "mainActivity", activity);
    setField(fragment, "noteOriginal", noteOriginal);
    setField(fragment, "note", baseline);
    setField(fragment, "noteTmp", editor);
    setField(fragment, "afterSavedReturnsToList", false);
    var positiveCallback = new AtomicReference<SingleButtonCallback>();

    try (var storage = mockStatic(StorageHelper.class);
        var dialogs = mockConstruction(MaterialDialog.Builder.class, (builder, context) -> {
          when(builder.content(anyInt())).thenReturn(builder);
          when(builder.positiveText(anyInt())).thenReturn(builder);
          when(builder.onPositive(any())).thenAnswer(invocation -> {
            positiveCallback.set(invocation.getArgument(0));
            return builder;
          });
          when(builder.build()).thenReturn(mock(MaterialDialog.class));
        });
        var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeDiscard(fragment);
      positiveCallback.get().onClick(mock(MaterialDialog.class), DialogAction.POSITIVE);

      storage.verify(() -> StorageHelper.delete(any(), eq("/storage/saved.jpg")), never());
      storage.verify(() -> StorageHelper.delete(any(), eq("/storage/new.jpg")));
    }
  }

  @Test
  public void discardWithOnlySavedAttachmentsDoesNotDeleteAnything() throws Exception {
    var activity = mock(MainActivity.class);
    var fragment = new DetailFragment();
    var persisted = note("title", "content");
    persisted.addAttachment(attachment(1L, "/storage/saved.jpg"));
    var baseline = new Note(persisted);
    baseline.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/saved.jpg"))));
    var editor = new Note(persisted);
    editor.setTitle("edited");
    var noteOriginal = new Note(persisted);
    noteOriginal.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/saved.jpg"))));
    setField(fragment, "mainActivity", activity);
    setField(fragment, "noteOriginal", noteOriginal);
    setField(fragment, "note", baseline);
    setField(fragment, "noteTmp", editor);
    setField(fragment, "afterSavedReturnsToList", false);
    var positiveCallback = new AtomicReference<SingleButtonCallback>();

    try (var storage = mockStatic(StorageHelper.class);
        var dialogs = mockConstruction(MaterialDialog.Builder.class, (builder, context) -> {
          when(builder.content(anyInt())).thenReturn(builder);
          when(builder.positiveText(anyInt())).thenReturn(builder);
          when(builder.onPositive(any())).thenAnswer(invocation -> {
            positiveCallback.set(invocation.getArgument(0));
            return builder;
          });
          when(builder.build()).thenReturn(mock(MaterialDialog.class));
        });
        var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeDiscard(fragment);
      positiveCallback.get().onClick(mock(MaterialDialog.class), DialogAction.POSITIVE);

      storage.verify(() -> StorageHelper.delete(any(), any()), never());
    }
  }

  @Test
  public void discardPreservesAttachmentKnownOnlyToRefreshedBaseline() throws Exception {
    var activity = mock(MainActivity.class);
    var fragment = new DetailFragment();
    var persisted = note("title", "content");
    persisted.addAttachment(attachment(1L, "/storage/saved.jpg"));
    var noteOriginal = new Note(persisted);
    noteOriginal.setAttachmentsList(new ArrayList<>());
    var baseline = new Note(persisted);
    baseline.setAttachmentsList(new ArrayList<>(List.of(
        attachment(1L, "/storage/saved.jpg"))));
    var editor = new Note(persisted);
    editor.setTitle("edited");
    editor.addAttachment(attachment(2L, "/storage/new.jpg"));
    setField(fragment, "mainActivity", activity);
    setField(fragment, "noteOriginal", noteOriginal);
    setField(fragment, "note", baseline);
    setField(fragment, "noteTmp", editor);
    setField(fragment, "afterSavedReturnsToList", false);
    var positiveCallback = new AtomicReference<SingleButtonCallback>();

    try (var storage = mockStatic(StorageHelper.class);
        var dialogs = mockConstruction(MaterialDialog.Builder.class, (builder, context) -> {
          when(builder.content(anyInt())).thenReturn(builder);
          when(builder.positiveText(anyInt())).thenReturn(builder);
          when(builder.onPositive(any())).thenAnswer(invocation -> {
            positiveCallback.set(invocation.getArgument(0));
            return builder;
          });
          when(builder.build()).thenReturn(mock(MaterialDialog.class));
        });
        var saveTasks = mockConstruction(SaveNoteTask.class)) {
      invokeDiscard(fragment);
      positiveCallback.get().onClick(mock(MaterialDialog.class), DialogAction.POSITIVE);

      storage.verify(() -> StorageHelper.delete(any(), eq("/storage/saved.jpg")), never());
      storage.verify(() -> StorageHelper.delete(any(), eq("/storage/new.jpg")));
    }
  }

  private static Attachment attachment(Long id, String path) {
    var uri = mock(Uri.class);
    when(uri.getPath()).thenReturn(path);
    when(uri.toString()).thenReturn("file://" + path);
    var attachment = new Attachment(uri, "image/jpeg");
    attachment.setId(id);
    return attachment;
  }

  private static void invokeDiscard(DetailFragment fragment) throws Exception {
    Method method = DetailFragment.class.getDeclaredMethod("discard");
    method.setAccessible(true);
    method.invoke(fragment);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static Note note(String title, String content) {
    var note = new Note();
    note.set_id(42L);
    note.setTitle(title);
    note.setContent(content);
    return note;
  }
}