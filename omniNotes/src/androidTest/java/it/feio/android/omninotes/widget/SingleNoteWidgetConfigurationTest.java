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

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.not;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.rule.ActivityTestRule;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SingleNoteWidgetConfigurationTest extends BaseAndroidTestCase {

  private static final int APP_WIDGET_ID = 12345;

  @Rule
  public ActivityTestRule<SingleNoteWidgetConfigurationActivity> activityRule =
      new ActivityTestRule<>(SingleNoteWidgetConfigurationActivity.class, false, false);

  @Test
  public void selectionIsShownAndConfirmFollowsIt() {
    createTestNote("First note", "First content", 0, 1000L);
    createTestNote("Second note", "Second content", 0, 2000L);
    activityRule.launchActivity(createIntent());

    onView(withId(R.id.single_note_widget_confirm)).check(matches(not(isEnabled())));

    onData(anything()).inAdapterView(withId(R.id.single_note_widget_list))
        .atPosition(0).perform(click());

    onView(withId(R.id.single_note_widget_confirm)).check(matches(isEnabled()));
    onData(anything()).inAdapterView(withId(R.id.single_note_widget_list))
        .atPosition(0).check(matches(isActivated()));

    onData(anything()).inAdapterView(withId(R.id.single_note_widget_list))
        .atPosition(1).perform(click());

    onView(withId(R.id.single_note_widget_confirm)).check(matches(isEnabled()));
    onData(anything()).inAdapterView(withId(R.id.single_note_widget_list))
        .atPosition(0).check(matches(not(isActivated())));
    onData(anything()).inAdapterView(withId(R.id.single_note_widget_list))
        .atPosition(1).check(matches(isActivated()));
  }

  private static Intent createIntent() {
    Intent intent = new Intent(ApplicationProvider.getApplicationContext(),
        SingleNoteWidgetConfigurationActivity.class);
    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, APP_WIDGET_ID);
    return intent;
  }

  private static Matcher<View> isActivated() {
    return new TypeSafeMatcher<View>() {
      @Override
      public void describeTo(Description description) {
        description.appendText("is activated");
      }

      @Override
      protected boolean matchesSafely(View view) {
        return view.isActivated();
      }
    };
  }

}