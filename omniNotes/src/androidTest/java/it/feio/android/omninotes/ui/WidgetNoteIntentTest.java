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

import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_SHORTCUT;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_WIDGET;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_NOTE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import android.content.Intent;
import android.os.Parcelable;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class WidgetNoteIntentTest extends BaseAndroidTestCase {

  private static final long TIMEOUT = 5000;

  @Rule
  public ActivityTestRule<MainActivity> activityRule =
      new ActivityTestRule<>(MainActivity.class, false, false);

  @Test
  public void oldWidgetParcelOpensFreshNoteFromDatabase() {
    var stored = createTestNote("Fresh title", "fresh #work", 0);
    var stale = new Note(stored);
    stale.setTitle("Stale title");
    stale.setContent("stale");
    var intent = widgetIntent();
    intent.putExtra(INTENT_NOTE, (Parcelable) stale);

    activityRule.launchActivity(intent);

    var opened = waitForDetailNote();
    assertEquals(stored.get_id(), opened.get_id());
    assertEquals("Fresh title", opened.getTitle());
    assertEquals("fresh #work", opened.getContent());
  }

  @Test
  public void widgetNoteIdExtraOpensFreshNoteFromDatabase() {
    var stored = createTestNote("Fresh by id", "fresh content", 0);
    var intent = widgetIntent();
    intent.putExtra(INTENT_KEY, stored.get_id());

    activityRule.launchActivity(intent);

    var opened = waitForDetailNote();
    assertEquals(stored.get_id(), opened.get_id());
    assertEquals("Fresh by id", opened.getTitle());
    assertEquals("fresh content", opened.getContent());
  }

  @Test
  public void deletedWidgetNoteDoesNotOpenStaleParcel() {
    var stored = createTestNote("Deleted", "obsolete", 0);
    var stale = new Note(stored);
    dbHelper.deleteNote(stored);
    var intent = widgetIntent();
    intent.putExtra(INTENT_NOTE, (Parcelable) stale);

    activityRule.launchActivity(intent);

    assertNoDetailOpened();
    assertNull(dbHelper.getNote(stored.get_id()));
  }

  @Test
  public void widgetIntentWithoutNoteReferenceOpensNewNote() {
    activityRule.launchActivity(widgetIntent());

    var opened = waitForDetailNote();

    assertNull(opened.get_id());
  }


  @Test
  public void deletedWidgetNoteIdExtraDoesNotOpenEditor() {
    var stored = createTestNote("Deleted by id", "obsolete", 0);
    var intent = widgetIntent();
    intent.putExtra(INTENT_KEY, stored.get_id());
    dbHelper.deleteNote(stored);

    activityRule.launchActivity(intent);

    assertNoDetailOpened();
    assertNull(dbHelper.getNote(stored.get_id()));
  }

  @Test
  public void shortcutIntentStillOpensFreshNoteByLongId() {
    var stored = createTestNote("Shortcut", "fresh shortcut content", 0);
    var intent = new Intent(testContext, MainActivity.class);
    intent.setAction(ACTION_SHORTCUT);
    intent.putExtra(INTENT_KEY, stored.get_id());

    activityRule.launchActivity(intent);

    var opened = waitForDetailNote();
    assertEquals(stored.get_id(), opened.get_id());
    assertEquals("Shortcut", opened.getTitle());
    assertEquals("fresh shortcut content", opened.getContent());
  }

  private static Intent widgetIntent() {
    var intent = new Intent(testContext, MainActivity.class);
    intent.setAction(ACTION_WIDGET);
    return intent;
  }

  private Note waitForDetailNote() {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var fragment = findDetailFragment();
      if (fragment != null && fragment.getCurrentNote() != null) {
        return fragment.getCurrentNote();
      }
      sleep();
    }
    fail("The note editor was not opened");
    return null;
  }

  private void assertNoDetailOpened() {
    long deadline = System.currentTimeMillis() + 1000;
    while (System.currentTimeMillis() < deadline) {
      if (findDetailFragment() != null) {
        fail("A stale widget note was opened");
      }
      sleep();
    }
  }

  private DetailFragment findDetailFragment() {
    var reference = new DetailFragment[1];
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      var activity = activityRule.getActivity();
      if (activity != null) {
        reference[0] = (DetailFragment) activity.getSupportFragmentManager()
            .findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
      }
    });
    return reference[0];
  }

  private static void sleep() {
    try {
      Thread.sleep(50);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}