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

package it.feio.android.omninotes.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static it.feio.android.checklistview.interfaces.Constants.CHECKED_SYM;
import static it.feio.android.checklistview.interfaces.Constants.UNCHECKED_SYM;
import static it.feio.android.omninotes.helpers.IntentHelper.immutablePendingIntentFlag;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_SHORTCUT;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.ActivityTestRule;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.UiDevice;
import de.greenrobot.event.EventBus;
import it.feio.android.checklistview.models.ChecklistManager;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DetailFragmentExternalContentReloadTest extends BaseAndroidTestCase {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;
  private static final String ORIGINAL_CONTENT = "Original content";
  private static final String EXTERNAL_CONTENT = "External content";

  @Rule
  public ActivityTestRule<MainActivity> activityRule =
      new ActivityTestRule<>(MainActivity.class, false, false);

  @After
  public void finishActivities() {
    getInstrumentation().runOnMainSync(() -> {
      for (var activity : activitiesIn(Stage.RESUMED)) {
        activity.finish();
      }
      for (var activity : activitiesIn(Stage.PAUSED)) {
        activity.finish();
      }
      for (var activity : activitiesIn(Stage.STOPPED)) {
        activity.finish();
      }
    });
  }

  @Test
  public void newerExternalContentIsReloadedBeforeSavingTitle() {
    var stored = createTestNote("Widget reload", ORIGINAL_CONTENT, 0, 1000L);
    launchEditor(stored);
    waitForEditorContent(ORIGINAL_CONTENT);
    var activity = activityRule.getActivity();

    pressHome();
    waitForActivityStage(activity, Stage.STOPPED);
    assertTrue(dbHelper.updateNoteContent(stored.get_id(), ORIGINAL_CONTENT, EXTERNAL_CONTENT));
    returnToApp();

    waitForEditorContent(EXTERNAL_CONTENT);
    assertEditorBaselines(EXTERNAL_CONTENT);

    onView(withId(R.id.detail_title))
        .perform(replaceText("Updated title"), closeSoftKeyboard());
    pressHome();
    waitForActivityStage(activity, Stage.STOPPED);

    waitForStoredNote(stored.get_id(), "Updated title", EXTERNAL_CONTENT);
  }

  @Test
  public void checklistContentIsReloadedAndSurvivesTitleOnlySave() {
    String original = UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    String external = CHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";
    var stored = createTestNote("Checklist", original, 0, 1000L);
    stored.setChecklist(true);
    dbHelper.updateNote(stored, false);
    launchEditor(stored);
    waitForChecklistContent(original);
    var activity = activityRule.getActivity();

    pressHome();
    waitForActivityStage(activity, Stage.STOPPED);
    assertTrue(dbHelper.updateNoteContent(stored.get_id(), original, external));
    returnToApp();

    waitForChecklistContent(external);
    assertEditorBaselines(external);

    onView(withId(R.id.detail_title))
        .perform(replaceText("Updated title"), closeSoftKeyboard());
    pressHome();
    waitForActivityStage(activity, Stage.STOPPED);

    waitForStoredNote(stored.get_id(), "Updated title", external);
  }

  @Test
  public void externalChangeToOtherFieldsDoesNotReloadEditor() throws Exception {
    var stored = createTestNote("Guarded", ORIGINAL_CONTENT, 0, 1000L);
    launchEditor(stored);
    waitForEditorContent(ORIGINAL_CONTENT);

    var external = dbHelper.getNote(stored.get_id());
    external.setContent(EXTERNAL_CONTENT);
    external.setAlarm(String.valueOf(System.currentTimeMillis() + 60000));
    dbHelper.updateNote(external, true);
    assertEquals(EXTERNAL_CONTENT, dbHelper.getNote(stored.get_id()).getContent());

    var fragment = findDetailFragment();
    assertNotNull(fragment);
    getInstrumentation().runOnMainSync(() -> {
      EventBus.getDefault().unregister(fragment);
      fragment.onResume();
    });

    assertEquals(ORIGINAL_CONTENT, editorContent());
    assertEditorBaselines(ORIGINAL_CONTENT);
  }

  @Test
  public void unsavedLocalChangesAreNotReplacedByNewerDatabaseContent() throws Exception {
    var stored = createTestNote("Local changes", ORIGINAL_CONTENT, 0, 1000L);
    launchEditor(stored);
    waitForEditorContent(ORIGINAL_CONTENT);
    String localContent = "Local unsaved content";

    onView(withId(R.id.detail_title))
        .perform(replaceText("Local title"), closeSoftKeyboard());
    onView(withId(R.id.detail_content))
        .perform(replaceText(localContent), closeSoftKeyboard());
    var fragment = findDetailFragment();
    assertNotNull(fragment);
    getInstrumentation().runOnMainSync(() -> {
      try {
        var noteTmp = (Note) getField(fragment, "noteTmp");
        noteTmp.setTitle("Local title");
        noteTmp.setContent(localContent);
      } catch (ReflectiveOperationException e) {
        throw new AssertionError(e);
      }
    });
    assertTrue(dbHelper.updateNoteContent(stored.get_id(), ORIGINAL_CONTENT, EXTERNAL_CONTENT));

    getInstrumentation().runOnMainSync(() -> {
      EventBus.getDefault().unregister(fragment);
      fragment.onResume();
    });

    onView(withId(R.id.detail_content)).check(matches(withText(localContent)));
    assertEquals(localContent, ((Note) getField(fragment, "noteTmp")).getContent());
    assertEquals(ORIGINAL_CONTENT, ((Note) getField(fragment, "note")).getContent());
  }

  @Test
  public void lockedNoteIsNotReloaded() throws Exception {
    var stored = createTestNote("Locked", ORIGINAL_CONTENT, 0, 1000L);
    stored.setLocked(true);
    dbHelper.updateNote(stored, false);
    launchEditor(stored);
    waitForEditorContent(ORIGINAL_CONTENT);
    var activity = activityRule.getActivity();

    pressHome();
    waitForActivityStage(activity, Stage.STOPPED);
    var external = dbHelper.getNote(stored.get_id());
    external.setContent(EXTERNAL_CONTENT);
    dbHelper.updateNote(external, true);
    assertEquals(EXTERNAL_CONTENT, dbHelper.getNote(stored.get_id()).getContent());
    returnToApp();
    waitForActivityStage(activity, Stage.RESUMED);

    assertEquals(ORIGINAL_CONTENT, editorContent());
    assertEquals(ORIGINAL_CONTENT, ((Note) getField(findDetailFragment(), "noteOriginal"))
        .getContent());
  }

  private void launchEditor(Note note) {
    var intent = new Intent(testContext, MainActivity.class);
    intent.setAction(ACTION_SHORTCUT);
    intent.putExtra(INTENT_KEY, note.get_id());
    activityRule.launchActivity(intent);
    waitForEditor(note.get_id());
  }

  private void waitForEditor(long noteId) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (isEditorReady(noteId)) {
        waitForActivityStage(activityRule.getActivity(), Stage.RESUMED);
        return;
      }
      sleep();
    }
    fail("The note editor was not opened");
  }

  private boolean isEditorReady(long noteId) {
    var ready = new boolean[1];
    getInstrumentation().runOnMainSync(() -> {
      var fragment = findDetailFragmentOnMainThread();
      ready[0] = fragment != null && fragment.getView() != null
          && fragment.getCurrentNote() != null
          && fragment.getCurrentNote().get_id() != null
          && fragment.getCurrentNote().get_id() == noteId;
    });
    return ready[0];
  }

  private void waitForEditorContent(String expected) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (expected.equals(editorContent())) {
        return;
      }
      sleep();
    }
    assertEquals(expected, editorContent());
  }

  private String editorContent() {
    var content = new String[1];
    getInstrumentation().runOnMainSync(() -> {
      var activity = activityRule.getActivity();
      View view = activity == null ? null : activity.findViewById(R.id.detail_content);
      if (view instanceof TextView) {
        content[0] = ((TextView) view).getText().toString();
      }
    });
    return content[0];
  }

  private void waitForChecklistContent(String expected) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (expected.equals(checklistContent())) {
        return;
      }
      sleep();
    }
    assertEquals(expected, checklistContent());
  }

  private String checklistContent() {
    var content = new String[1];
    getInstrumentation().runOnMainSync(() -> {
      try {
        var fragment = findDetailFragmentOnMainThread();
        var manager = (ChecklistManager) getField(fragment, "mChecklistManager");
        if (manager != null) {
          content[0] = manager.getText();
        }
      } catch (ReflectiveOperationException e) {
        throw new AssertionError(e);
      }
    });
    return content[0];
  }

  private void assertEditorBaselines(String expectedContent) {
    getInstrumentation().runOnMainSync(() -> {
      try {
        var fragment = findDetailFragmentOnMainThread();
        assertEquals(expectedContent, ((Note) getField(fragment, "note")).getContent());
        assertEquals(expectedContent, ((Note) getField(fragment, "noteOriginal")).getContent());
        assertEquals(expectedContent, ((Note) getField(fragment, "noteTmp")).getContent());
      } catch (ReflectiveOperationException e) {
        throw new AssertionError(e);
      }
    });
  }

  private void waitForStoredNote(long noteId, String expectedTitle, String expectedContent) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var stored = dbHelper.getNote(noteId);
      if (stored != null && expectedTitle.equals(stored.getTitle())
          && expectedContent.equals(stored.getContent())) {
        return;
      }
      sleep();
    }
    var stored = dbHelper.getNote(noteId);
    assertNotNull(stored);
    assertEquals(expectedTitle, stored.getTitle());
    assertEquals(expectedContent, stored.getContent());
  }

  private DetailFragment findDetailFragment() {
    var reference = new DetailFragment[1];
    getInstrumentation().runOnMainSync(
        () -> reference[0] = findDetailFragmentOnMainThread());
    return reference[0];
  }

  private DetailFragment findDetailFragmentOnMainThread() {
    var activity = activityRule.getActivity();
    return activity == null ? null : (DetailFragment) activity.getSupportFragmentManager()
        .findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
  }

  private static void pressHome() {
    UiDevice.getInstance(getInstrumentation()).pressHome();
  }

  private static void returnToApp() {
    var intent = new Intent(testContext, MainActivity.class);
    var pendingIntent = PendingIntent.getActivity(testContext, 0, intent,
        immutablePendingIntentFlag(PendingIntent.FLAG_UPDATE_CURRENT));
    try {
      pendingIntent.send();
    } catch (PendingIntent.CanceledException e) {
      throw new AssertionError("Could not return to the test activity", e);
    }
  }

  private static void waitForActivityStage(Activity activity, Stage... stages) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var reached = new boolean[1];
      getInstrumentation().runOnMainSync(() -> reached[0] = isInAnyStage(activity, stages));
      if (reached[0]) {
        return;
      }
      sleep();
    }
    var reached = new boolean[1];
    getInstrumentation().runOnMainSync(() -> reached[0] = isInAnyStage(activity, stages));
    assertTrue("Activity did not reach " + Arrays.toString(stages), reached[0]);
  }

  private static boolean isInAnyStage(Activity activity, Stage... stages) {
    for (var stage : stages) {
      if (activitiesIn(stage).contains(activity)) {
        return true;
      }
    }
    return false;
  }

  private static Collection<Activity> activitiesIn(Stage stage) {
    return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage);
  }

  private static Object getField(Object target, String name) throws ReflectiveOperationException {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }

  private static void sleep() {
    try {
      Thread.sleep(POLL_INTERVAL);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}