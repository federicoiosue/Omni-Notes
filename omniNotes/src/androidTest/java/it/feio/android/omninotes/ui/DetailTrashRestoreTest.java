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

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.view.View;
import android.widget.ListAdapter;
import android.widget.ListView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.async.notes.NoteProcessorTrash;
import it.feio.android.omninotes.helpers.notifications.NotificationChannels.NotificationChannelNames;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.NavigationItem;
import it.feio.android.omninotes.utils.Navigation;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DetailTrashRestoreTest extends BaseEspressoTest {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;

  @After
  public void cancelNotifications() {
    notificationManager().cancelAll();
  }

  @Test
  public void restoringFromEditorDoesNotRepostPinnedNotification() {
    var note = createTestNote("Restore from editor", "content", 0);
    showPinnedNotification(note);
    new NoteProcessorTrash(List.of(note), true).process();
    waitForTrash(note);
    assertFalse(isPinnedNotificationActive(note));

    navigateToTrash();
    onView(withId(R.id.list)).perform(RecyclerViewActions.actionOnItemAtPosition(0, click()));
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT));
    clickUntrash();

    waitForRestore(note);
    assertFalse(dbHelper.getNote(note.get_id()).isTrashed());
    assertFalse(isPinnedNotificationActive(note));
  }

  @Test
  public void pinningFromEditorUsesUnsavedTitleAndContent() {
    var note = createTestNote("Saved title", "Saved content", 0);
    notificationManager().cancelAll();
    new NotificationsHelper(ApplicationProvider.getApplicationContext())
        .initNotificationChannels();
    selectNoteInList(0);
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT));
    onView(withId(R.id.detail_title)).perform(replaceText("Unsaved title"), closeSoftKeyboard());
    onView(withId(R.id.detail_content))
        .perform(scrollTo(), replaceText("Unsaved content"), closeSoftKeyboard());

    pinNoteFromEditor();

    var notification = findPinnedNotification(note);
    assertNotNull("Pinned notification was not shown", notification);
    assertEquals("Unsaved title", notification.extras.getString(Notification.EXTRA_TITLE));
    assertEquals("Unsaved content", notification.extras.getString(Notification.EXTRA_TEXT));
  }

  private void pinNoteFromEditor() {
    try {
      onView(withId(R.id.menu_pin_note)).perform(click());
    } catch (NoMatchingViewException e) {
      openActionBarOverflowOrOptionsMenu(getInstrumentation().getTargetContext());
      onView(withText(R.string.pin_note)).perform(click());
    }
  }

  private Notification findPinnedNotification(Note note) {
    for (var activeNotification : notificationManager().getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(note.get_id()).equals(activeNotification.getTag())) {
        return activeNotification.getNotification();
      }
    }
    return null;
  }

  private void clickUntrash() {
    try {
      onView(withId(R.id.menu_untrash)).perform(click());
    } catch (NoMatchingViewException e) {
      openActionBarOverflowOrOptionsMenu(getInstrumentation().getTargetContext());
      onView(withText(R.string.untrash)).perform(click());
    }
  }

  private void navigateToTrash() {
    openDrawer();
    onView(isRoot()).perform(waitUntil("trash item is shown in the drawer",
        () -> isTrashItemPresent(activityRule.getActivity().findViewById(R.id.drawer_nav_list))));
    onData(isTrashItem())
        .inAdapterView(allOf(withId(R.id.drawer_nav_list),
            childAtPosition(withId(R.id.left_drawer), 1)))
        .perform(scrollTo(), click());
    onView(isRoot()).perform(waitUntil("trash list is shown", () -> notesListSize() == 1));
  }

  private static boolean isTrashItemPresent(ListView navigationList) {
    ListAdapter adapter = navigationList.getAdapter();
    if (adapter == null) {
      return false;
    }
    for (int i = 0; i < adapter.getCount(); i++) {
      if (isTrashItem().matches(adapter.getItem(i))) {
        return true;
      }
    }
    return false;
  }

  private static Matcher<Object> isTrashItem() {
    return new TypeSafeMatcher<>() {
      @Override
      protected boolean matchesSafely(Object item) {
        return item instanceof NavigationItem
            && ((NavigationItem) item).getArrayIndex() == Navigation.TRASH;
      }

      @Override
      public void describeTo(Description description) {
        description.appendText("the trash navigation item");
      }
    };
  }

  private int notesListSize() {
    RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
    return list.getAdapter() == null ? 0 : list.getAdapter().getItemCount();
  }

  private void waitForTrash(Note note) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var stored = dbHelper.getNote(note.get_id());
      if (stored != null && stored.isTrashed()) {
        return;
      }
      sleep(POLL_INTERVAL);
    }
    assertTrue("The note was not trashed", dbHelper.getNote(note.get_id()).isTrashed());
  }

  private void waitForRestore(Note note) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var stored = dbHelper.getNote(note.get_id());
      if (stored != null && !stored.isTrashed()) {
        return;
      }
      sleep(POLL_INTERVAL);
    }
    assertTrue("The note was not restored", !dbHelper.getNote(note.get_id()).isTrashed());
  }

  private void showPinnedNotification(Note note) {
    new NotificationsHelper(ApplicationProvider.getApplicationContext())
        .createOngoingNotification(NotificationChannelNames.PINNED,
            R.drawable.ic_stat_notification, note.getTitle(), null)
        .setMessage(note.getContent())
        .show(note.get_id());
  }

  private boolean isPinnedNotificationActive(Note note) {
    for (var activeNotification : notificationManager().getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(note.get_id()).equals(activeNotification.getTag())) {
        return true;
      }
    }
    return false;
  }

  private NotificationManager notificationManager() {
    return (NotificationManager) ApplicationProvider.getApplicationContext()
        .getSystemService(Context.NOTIFICATION_SERVICE);
  }

  private static ViewAction waitUntil(String description, BooleanSupplier condition) {
    return new ViewAction() {
      @Override
      public Matcher<View> getConstraints() {
        return isRoot();
      }

      @Override
      public String getDescription() {
        return "wait until " + description;
      }

      @Override
      public void perform(UiController uiController, View view) {
        uiController.loopMainThreadUntilIdle();
        long deadline = System.currentTimeMillis() + TIMEOUT;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
          uiController.loopMainThreadForAtLeast(POLL_INTERVAL);
        }
      }
    };
  }

  private void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}