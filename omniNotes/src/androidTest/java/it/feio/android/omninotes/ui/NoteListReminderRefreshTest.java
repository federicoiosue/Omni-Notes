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
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withClassName;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.OmniNotes;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.adapters.NoteAdapter;
import it.feio.android.omninotes.utils.ReminderHelper;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class NoteListReminderRefreshTest extends BaseEspressoTest {

  private static final long UI_TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;

  private Note note;

  @Before
  @Override
  public void setUp() {
    note = createTestNote("Reminder note", "", 0);
    super.setUp();
  }

  @After
  public void removeTestReminder() {
    ReminderHelper.removeReminder(OmniNotes.getAppContext(), dbHelper.getNote(note.get_id()));
  }

  @Test
  public void addingReminderToOnlyNoteShowsAlarmIconWithoutReopeningList() {
    onView(isRoot()).perform(waitId(R.id.alarmIcon, UI_TIMEOUT));
    onView(withId(R.id.alarmIcon)).check(matches(withEffectiveVisibility(Visibility.GONE)));

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
    onView(allOf(
        withClassName(endsWith("OverflowMenuButton")),
        isDescendantOfA(withClassName(is("androidx.appcompat.widget.ActionBarContextView")))))
        .perform(click());
    onView(withText(R.string.add_reminder)).perform(click());
    onView(allOf(withId(R.id.buttonPositive), isDisplayed())).perform(click());

    onView(isRoot()).perform(waitUntilLastNoteHasAlarm());
    onView(isRoot()).perform(waitVisible(R.id.alarmIcon, UI_TIMEOUT));
    onView(withId(R.id.alarmIcon)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
    String alarm = dbHelper.getNote(note.get_id()).getAlarm();
    assertNotNull(alarm);
    assertTrue(Long.parseLong(alarm) > System.currentTimeMillis());
  }

  private static ViewAction waitUntilLastNoteHasAlarm() {
    return new ViewAction() {
      @Override
      public Matcher<View> getConstraints() {
        return isRoot();
      }

      @Override
      public String getDescription() {
        return "wait until the last adapter row contains the saved reminder";
      }

      @Override
      public void perform(UiController uiController, View view) {
        uiController.loopMainThreadUntilIdle();
        long deadline = System.currentTimeMillis() + UI_TIMEOUT;
        while (System.currentTimeMillis() < deadline) {
          RecyclerView list = view.getRootView().findViewById(R.id.list);
          if (list != null && list.getAdapter() instanceof NoteAdapter) {
            var notes = ((NoteAdapter) list.getAdapter()).getNotes();
            if (!notes.isEmpty() && notes.get(notes.size() - 1).getAlarm() != null) {
              return;
            }
          }
          uiController.loopMainThreadForAtLeast(POLL_INTERVAL);
        }
        throw new AssertionError("The last list row was not updated with the reminder");
      }
    };
  }
}