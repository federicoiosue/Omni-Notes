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
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_WIDGET;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SingleNoteWidgetTitleClickTest extends BaseAndroidTestCase {

  private static final int APP_WIDGET_ID = 4242;
  private static final long TIMEOUT = 5000;

  @Test
  public void titleClickOpensConfiguredNote() {
    Note note = createTestNote("Widget title", "content", 0);
    AtomicReference<Intent> launchedIntent = new AtomicReference<>();
    ActivityLifecycleCallback callback = (activity, stage) -> {
      if (stage == Stage.CREATED && activity instanceof MainActivity) {
        launchedIntent.set(new Intent(activity.getIntent()));
      }
    };
    ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
    try {
      View root = applyNoteState(note, note.get_id());

      TextView title = root.findViewById(R.id.single_note_title);
      assertTrue("The title must be clickable", clickOnMainThread(title));

      Activity activity = waitForMainActivity();
      assertNotNull("MainActivity was not started by the title click", activity);
      try {
        Intent launched = launchedIntent.get();
        assertNotNull("The launched intent was not captured", launched);
        assertEquals(MainActivity.class.getName(), launched.getComponent().getClassName());
        assertEquals(ACTION_WIDGET, launched.getAction());
        assertEquals(note.get_id().longValue(), launched.getLongExtra(INTENT_KEY, 0));
        assertTrue((launched.getFlags() & FLAG_ACTIVITY_NEW_TASK) != 0);
      } finally {
        finish(activity);
      }
    } finally {
      ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback);
    }
  }

  @Test
  public void archivedNoteKeepsTitleClick() {
    Note note = createTestNote("Archived", "content", 0);
    dbHelper.archiveNote(note, true);
    Note archived = dbHelper.getNote(note.get_id());

    View root = applyNoteState(archived, archived.get_id());
    TextView title = root.findViewById(R.id.single_note_title);

    assertEquals("Archived", title.getText().toString());
    assertTrue("An archived note must keep the title click", hasClickOnMainThread(title));
  }

  @Test
  public void lockedNoteClearsStaleTitleClick() {
    Note note = createTestNote("Locked", "content", 0);
    View root = applyNoteState(note, note.get_id());
    assertTrue(hasClickOnMainThread(root.findViewById(R.id.single_note_title)));

    lock(note);
    reapplyNoteState(root, dbHelper.getNote(note.get_id()), note.get_id());

    assertFalse("A locked note must not keep a stale title click",
        hasClickOnMainThread(root.findViewById(R.id.single_note_title)));
  }

  @Test
  public void trashedNoteClearsStaleTitleClick() {
    Note note = createTestNote("Trashed", "content", 0);
    View root = applyNoteState(note, note.get_id());
    assertTrue(hasClickOnMainThread(root.findViewById(R.id.single_note_title)));

    dbHelper.trashNote(note, true);
    reapplyNoteState(root, dbHelper.getNote(note.get_id()), note.get_id());

    assertFalse("A trashed note must not keep a stale title click",
        hasClickOnMainThread(root.findViewById(R.id.single_note_title)));
  }

  @Test
  public void deletedNoteClearsStaleTitleClick() {
    Note note = createTestNote("Deleted", "content", 0);
    View root = applyNoteState(note, note.get_id());
    assertTrue(hasClickOnMainThread(root.findViewById(R.id.single_note_title)));

    dbHelper.deleteNote(note);
    assertNull(dbHelper.getNote(note.get_id()));
    reapplyNoteState(root, null, note.get_id());

    assertFalse("A deleted note must not keep a stale title click",
        hasClickOnMainThread(root.findViewById(R.id.single_note_title)));
  }

  private View applyNoteState(Note note, long noteId) {
    return applyNoteState(note, noteId, null);
  }

  private void reapplyNoteState(View root, Note note, long noteId) {
    applyNoteState(note, noteId, root);
  }

  private View applyNoteState(Note note, long noteId, View rootToReapply) {
    View[] appliedRoot = new View[1];
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      RemoteViews views = new RemoteViews(testContext.getPackageName(),
          R.layout.widget_single_note);
      SingleNoteWidgetProvider.renderNoteState(testContext, views, noteId, note, APP_WIDGET_ID);
      if (rootToReapply != null) {
        views.reapply(testContext, rootToReapply);
      } else {
        appliedRoot[0] = views.apply(testContext, new FrameLayout(testContext));
      }
    });
    return rootToReapply != null ? rootToReapply : appliedRoot[0];
  }

  private static boolean hasClickOnMainThread(View view) {
    boolean[] result = new boolean[1];
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> result[0] = view.hasOnClickListeners());
    return result[0];
  }

  private static boolean clickOnMainThread(View view) {
    boolean[] result = new boolean[1];
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> result[0] = view.performClick());
    return result[0];
  }

  private static Activity waitForMainActivity() {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      Activity[] found = new Activity[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(Stage.RESUMED)) {
          if (activity instanceof MainActivity) {
            found[0] = activity;
          }
        }
      });
      if (found[0] != null) {
        return found[0];
      }
      sleep();
    }
    return null;
  }

  private static void finish(Activity activity) {
    InstrumentationRegistry.getInstrumentation().runOnMainSync(activity::finish);
  }

  private static void sleep() {
    try {
      Thread.sleep(50);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void lock(Note note) {
    ContentValues values = new ContentValues();
    values.put(DbHelper.KEY_LOCKED, 1);
    dbHelper.getDatabase(true).update(DbHelper.TABLE_NOTES, values,
        DbHelper.KEY_ID + " = ?", new String[]{String.valueOf(note.get_id())});
  }

}