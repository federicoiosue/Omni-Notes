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
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static it.feio.android.omninotes.helpers.IntentHelper.immutablePendingIntentFlag;
import static it.feio.android.omninotes.ui.BaseEspressoTest.waitId;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_PASSWORD;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.KeyEvent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.ActivityTestRule;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.Security;
import java.util.Arrays;
import java.util.Collection;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LockedShortcutLifecycleTest extends BaseAndroidTestCase {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;
  private static final String PASSWORD = "secret";
  private static final String TITLE = "Locked shortcut title";
  private static final String CONTENT = "Locked shortcut content";

  @Rule
  public ActivityTestRule<MainActivity> activityRule =
      new ActivityTestRule<>(MainActivity.class, false, false);

  private Note lockedNote;

  @Before
  public void createLockedNote() {
    Prefs.putString(PREF_PASSWORD, Security.md5(PASSWORD));
    lockedNote = createTestNote(TITLE, CONTENT, 0);
    lockedNote.setLocked(true);
    dbHelper.updateNote(lockedNote, false);
  }

  @After
  public void finishRecreatedActivities() {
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
  public void immediateUnlockShowsAndKeepsLockedNote() {
    activityRule.launchActivity(shortcutIntent());
    awaitPasswordPrompt();

    unlock();

    assertEditorShows(TITLE, CONTENT);
    assertStoredNote(TITLE, CONTENT);
  }

  @Test
  public void homeBeforeUnlockDoesNotBlankNoteAndSavesAfterUnlock() {
    var activity = activityRule.launchActivity(shortcutIntent());
    awaitPasswordPrompt();

    pressHome();
    waitForBackground(activity);
    assertStoredNote(TITLE, CONTENT);

    returnToApp();
    waitForResumedActivity(true);
    awaitPasswordPrompt();
    unlock();
    assertEditorShows(TITLE, CONTENT);

    String editedTitle = "Edited after unlock";
    String editedContent = "Saved after unlock";
    onView(withId(R.id.detail_title)).perform(replaceText(editedTitle), closeSoftKeyboard());
    onView(withId(R.id.detail_content)).perform(replaceText(editedContent), closeSoftKeyboard());
    pressHome();
    waitForBackground(activity);

    waitForStoredNote(editedTitle, editedContent);
  }

  @Test
  public void recreationAtPasswordPromptKeepsLockedNote() {
    var originalActivity = activityRule.launchActivity(shortcutIntent());
    awaitPasswordPrompt();

    getInstrumentation().runOnMainSync(originalActivity::recreate);
    waitForDestroyed(originalActivity);
    waitForResumedActivity(true);
    awaitPasswordPrompt();
    unlock();

    assertEditorShows(TITLE, CONTENT);
  }

  private Intent shortcutIntent() {
    Uri shortcutUri = new Uri.Builder()
        .scheme("app")
        .authority(testContext.getString(R.string.app_package))
        .appendQueryParameter("id", String.valueOf(lockedNote.get_id()))
        .build();
    return new Intent(Intent.ACTION_VIEW, shortcutUri);
  }

  private void awaitPasswordPrompt() {
    onView(isRoot()).inRoot(isDialog()).perform(waitId(R.id.password_request, TIMEOUT));
  }

  private void unlock() {
    onView(withId(R.id.password_request)).inRoot(isDialog())
        .perform(replaceText(PASSWORD), closeSoftKeyboard());
    onView(allOf(withId(R.id.md_buttonDefaultPositive), isDisplayed())).inRoot(isDialog())
        .perform(click());
  }

  private void assertEditorShows(String title, String content) {
    onView(withId(R.id.detail_title)).check(matches(withText(title)));
    onView(withId(R.id.detail_content)).check(matches(withText(content)));
  }

  private void assertStoredNote(String title, String content) {
    var stored = dbHelper.getNote(lockedNote.get_id());
    assertNotNull(stored);
    assertEquals(title, stored.getTitle());
    assertEquals(content, stored.getContent());
  }

  private void waitForStoredNote(String title, String content) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var stored = dbHelper.getNote(lockedNote.get_id());
      if (stored != null && title.equals(stored.getTitle())
          && content.equals(stored.getContent())) {
        return;
      }
      sleep();
    }
    assertStoredNote(title, content);
  }

  private static void pressHome() {
    getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_HOME);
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

  private static void waitForResumedActivity(boolean expected) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var found = new boolean[1];
      getInstrumentation().runOnMainSync(() -> found[0] = !activitiesIn(Stage.RESUMED).isEmpty());
      if (found[0] == expected) {
        return;
      }
      sleep();
    }
    var found = new boolean[1];
    getInstrumentation().runOnMainSync(() -> found[0] = !activitiesIn(Stage.RESUMED).isEmpty());
    assertEquals("Unexpected resumed activity state", expected, found[0]);
  }

  private static void waitForBackground(Activity activity) {
    // Below API 28 HOME on the dialog-themed PasswordActivity only pauses MainActivity instead
    // of reliably stopping it.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      waitForActivityStage(activity, Stage.STOPPED, Stage.PAUSED);
    } else {
      waitForActivityStage(activity, Stage.STOPPED);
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

  private static void waitForDestroyed(Activity activity) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var destroyed = new boolean[1];
      getInstrumentation().runOnMainSync(() -> destroyed[0] = activity.isDestroyed());
      if (destroyed[0]) {
        return;
      }
      sleep();
    }
    assertTrue("Activity was not recreated", activity.isDestroyed());
  }

  private static Collection<Activity> activitiesIn(Stage stage) {
    return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage);
  }

  private static void sleep() {
    try {
      Thread.sleep(POLL_INTERVAL);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      fail("Interrupted while waiting for condition");
    }
  }
}