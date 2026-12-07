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

package it.feio.android.omninotes.widget;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static it.feio.android.checklistview.interfaces.Constants.CHECKED_SYM;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_WIDGET;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import it.feio.android.omninotes.MainActivity;
import java.lang.ref.WeakReference;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.ChecklistHelper;
import it.feio.android.omninotes.helpers.WidgetsHelper;
import it.feio.android.omninotes.models.Note;

public class SingleNoteWidgetActionReceiver extends BroadcastReceiver {

  static final String EXTRA_TOGGLE = "it.feio.android.omninotes.widget.extra.TOGGLE";
  static final String EXTRA_LINE_INDEX = "it.feio.android.omninotes.widget.extra.LINE_INDEX";
  static final String EXTRA_CONTENT_TOKEN =
      "it.feio.android.omninotes.widget.extra.CONTENT_TOKEN";
  static final String EXTRA_EXPECTED_CHECKED =
      "it.feio.android.omninotes.widget.extra.EXPECTED_CHECKED";

  @Override
  public void onReceive(Context context, Intent intent) {
    long noteId = intent.getLongExtra(INTENT_KEY, 0);
    if (intent.getBooleanExtra(EXTRA_TOGGLE, false)) {
      PendingResult pendingResult = goAsync();
      new ToggleTask(context.getApplicationContext(), pendingResult, noteId,
          intent.getIntExtra(EXTRA_LINE_INDEX, -1),
          intent.getIntExtra(EXTRA_CONTENT_TOKEN, 0),
          intent.getBooleanExtra(EXTRA_EXPECTED_CHECKED, false))
          .executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
      return;
    }

    if (noteId != 0) {
      Intent noteIntent = new Intent(context, MainActivity.class);
      noteIntent.setAction(ACTION_WIDGET);
      noteIntent.putExtra(INTENT_KEY, noteId);
      noteIntent.addFlags(FLAG_ACTIVITY_NEW_TASK);
      context.startActivity(noteIntent);
    }
  }

  static int contentToken(String content) {
    // String.hashCode() is stable for equal content and keeps the fill-in intent fixed-size;
    // updateNoteContent's full-content compare-and-swap remains the collision guard.
    return content != null ? content.hashCode() : 0;
  }

  static boolean toggleChecklistItem(Context context, long noteId, int lineIndex,
      int contentToken, boolean expectedChecked) {
    Note note = noteId != 0 ? DbHelper.getInstance().getNote(noteId) : null;
    if (note == null || Boolean.TRUE.equals(note.isTrashed())
        || Boolean.TRUE.equals(note.isLocked())) {
      return refreshAndReturnFalse(context);
    }

    String currentContent = note.getContent();
    if (currentContent == null || contentToken(currentContent) != contentToken
        || lineIndex < 0) {
      return refreshAndReturnFalse(context);
    }

    String[] lines = currentContent.split("\n", -1);
    if (lineIndex >= lines.length) {
      return refreshAndReturnFalse(context);
    }

    String line = lines[lineIndex];
    if (!ChecklistHelper.isChecklistItem(line)) {
      return refreshAndReturnFalse(context);
    }
    if (line.startsWith(CHECKED_SYM) != expectedChecked) {
      return refreshAndReturnFalse(context);
    }

    String toggledContent = ChecklistHelper.toggleAt(currentContent, lineIndex);
    if (toggledContent == null) {
      return refreshAndReturnFalse(context);
    }

    boolean updated = DbHelper.getInstance()
        .updateNoteContent(noteId, currentContent, toggledContent);
    WidgetsHelper.notifyAppWidgets(context);
    return updated;
  }

  private static boolean refreshAndReturnFalse(Context context) {
    WidgetsHelper.notifyAppWidgets(context);
    return false;
  }

  private static class ToggleTask extends AsyncTask<Void, Void, Void> {

    private final WeakReference<Context> contextReference;
    private final PendingResult pendingResult;
    private final long noteId;
    private final int lineIndex;
    private final int contentToken;
    private final boolean expectedChecked;

    ToggleTask(Context context, PendingResult pendingResult, long noteId, int lineIndex,
        int contentToken, boolean expectedChecked) {
      this.contextReference = new WeakReference<>(context);
      this.pendingResult = pendingResult;
      this.noteId = noteId;
      this.lineIndex = lineIndex;
      this.contentToken = contentToken;
      this.expectedChecked = expectedChecked;
    }

    @Override
    protected Void doInBackground(Void... voids) {
      Context context = contextReference.get();
      if (context != null) {
        toggleChecklistItem(context, noteId, lineIndex, contentToken, expectedChecked);
      }
      return null;
    }

    @Override
    protected void onPostExecute(Void result) {
      pendingResult.finish();
    }

    @Override
    protected void onCancelled() {
      pendingResult.finish();
    }
  }

}