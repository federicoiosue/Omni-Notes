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
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.Espresso.pressBack;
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
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static it.feio.android.omninotes.utils.ConstantsBase.MENU_FAVORITES_FIRST_ID;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_FAVORITES_FIRST;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_NAVIGATION;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.AsyncTask;
import android.os.SystemClock;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.pixplicity.easyprefs.library.Prefs;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.ListFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.async.bus.CategoriesUpdatedEvent;
import it.feio.android.omninotes.async.bus.NotesLoadedEvent;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.async.notes.NoteLoaderTask;
import it.feio.android.omninotes.async.notes.NoteProcessorFavorite;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.models.NavigationItem;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.adapters.NoteAdapter;
import it.feio.android.omninotes.models.misc.DynamicNavigationLookupTable;
import it.feio.android.omninotes.utils.Navigation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class FavoriteFeatureTest extends BaseEspressoTest {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;

  private Note note;

  @Before
  @Override
  public void setUp() {
    note = createTestNote("Favorite note", "content", 0);
    super.setUp();
  }

  @Test
  public void editorFavoriteOnlyTogglePersistsThroughRealSavePath() {
    long originalLastModification = note.getLastModification();
    openNoteInEditor();

    clickDetailMenuItem(R.id.menu_favorite, R.string.add_favorite);

    waitUntil("favorite is saved", () -> dbHelper.getNote(note.get_id()).isFavorite());
    DetailFragment fragment = getDetailFragment();
    waitUntil("editor baselines advanced", () -> getNoteField(fragment, "noteTmp").isFavorite()
        && getNoteField(fragment, "note").isFavorite()
        && getNoteField(fragment, "noteOriginal").isFavorite());
    assertTrue(getNoteField(fragment, "noteTmp").isFavorite());
    assertTrue(getNoteField(fragment, "note").isFavorite());
    assertTrue(getNoteField(fragment, "noteOriginal").isFavorite());
    assertEquals(originalLastModification,
        dbHelper.getNote(note.get_id()).getLastModification().longValue());
  }

  @Test
  public void processorUpdatesRowsAndPostsEvent() {
    AtomicReference<NotesUpdatedEvent> event = new AtomicReference<>();
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent notesUpdatedEvent) {
        event.set(notesUpdatedEvent);
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      new NoteProcessorFavorite(List.of(note), true).process();

      waitUntil("favorite is saved", () -> dbHelper.getNote(note.get_id()).isFavorite());
      waitUntil("row heart is shown", () -> isFavoriteIconVisible(true));
      waitUntil("update event is posted", () -> event.get() != null);
      assertTrue(event.get().getNotes().get(0).isFavorite());

      new NoteProcessorFavorite(List.of(note), false).process();

      waitUntil("favorite is removed", () -> !dbHelper.getNote(note.get_id()).isFavorite());
      waitUntil("row heart is hidden", () -> isFavoriteIconVisible(false));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void processorLeavesTrashedRowsUnchanged() {
    AtomicReference<NotesUpdatedEvent> event = new AtomicReference<>();
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent notesUpdatedEvent) {
        event.set(notesUpdatedEvent);
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      dbHelper.trashNote(dbHelper.getNote(note.get_id()), true);

      new NoteProcessorFavorite(List.of(note), true).process();

      waitUntil("processor completed", () -> event.get() != null);
      assertFalse(dbHelper.getNote(note.get_id()).isFavorite());
      assertFalse(note.isFavorite());
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  @Test
  public void bulkFavoritePersistsOnCommit() {
    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
    activityRule.getActivity().runOnUiThread(() -> {
      getListFragment().favoriteNotes(true);
      activityRule.getActivity().commitPending();
    });

    waitForFavoriteWrites();

    assertTrue(dbHelper.getNote(note.get_id()).isFavorite());
  }

  @Test
  public void favoriteCommitReordersVisibleNotes() {
    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    Note other = new Note();
    other.setTitle("Another note");
    other.setContent("content");
    dbHelper.updateNote(other, false);
    reloadNotes();
    waitUntil("initial order", () -> visibleOrderIs(other.get_id(), note.get_id()));

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(1, longClick()));
    activityRule.getActivity().runOnUiThread(() -> {
      getListFragment().favoriteNotes(true);
      activityRule.getActivity().commitPending();
    });

    waitUntil("favorite moved first", () -> visibleOrderIs(note.get_id(), other.get_id()));

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
    activityRule.getActivity().runOnUiThread(() -> {
      getListFragment().favoriteNotes(false);
      activityRule.getActivity().commitPending();
    });

    waitUntil("favorite moved back", () -> visibleOrderIs(other.get_id(), note.get_id()));
  }

  @Test
  public void favoritesFirstSortOptionReflectsStoredPreferenceAndTogglesIt() throws Exception {
    assertFalse(Prefs.getBoolean(PREF_FAVORITES_FIRST, false));
    ListFragment fragment = getListFragment();
    Menu menu = (Menu) getFieldValue(fragment, "menu");
    assertNotNull("options menu should exist", menu);

    getInstrumentation().runOnMainSync(() -> showSortingSubmenu(fragment));
    MenuItem favoritesFirstItem = menu.findItem(R.id.menu_sort).getSubMenu()
        .findItem(MENU_FAVORITES_FIRST_ID);
    assertNotNull(favoritesFirstItem);
    assertTrue(favoritesFirstItem.isCheckable());
    assertFalse(favoritesFirstItem.isChecked());

    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    getInstrumentation().runOnMainSync(() -> showSortingSubmenu(fragment));
    assertTrue(favoritesFirstItem.isChecked());

    getInstrumentation().runOnMainSync(() -> fragment.performAction(favoritesFirstItem, null));

    assertFalse(Prefs.getBoolean(PREF_FAVORITES_FIRST, false));
    assertFalse(favoritesFirstItem.isChecked());
  }

  @Test
  public void favoritesFirstSortOptionIsHiddenOutsideFavoriteOrderNavigations() throws Exception {
    ListFragment fragment = getListFragment();
    Menu menu = (Menu) getFieldValue(fragment, "menu");
    assertNotNull("options menu should exist", menu);

    Prefs.edit().putString(PREF_NAVIGATION, "Archive").commit();
    getInstrumentation().runOnMainSync(() -> showSortingSubmenu(fragment));
    MenuItem favoritesFirstItem = menu.findItem(R.id.menu_sort).getSubMenu()
        .findItem(MENU_FAVORITES_FIRST_ID);
    assertNotNull(favoritesFirstItem);
    assertFalse("archive must not show the toggle", favoritesFirstItem.isVisible());

    Prefs.edit().putString(PREF_NAVIGATION, "Trash").commit();
    getInstrumentation().runOnMainSync(() -> fragment.onPrepareOptionsMenu(menu));
    assertFalse("trash must not show the toggle", favoritesFirstItem.isVisible());

    Prefs.edit().putString(PREF_NAVIGATION, "Favorites").commit();
    getInstrumentation().runOnMainSync(() -> fragment.onPrepareOptionsMenu(menu));
    assertTrue("favorites must show the toggle", favoritesFirstItem.isVisible());

    Prefs.edit().putString(PREF_NAVIGATION, "Notes").commit();
    getInstrumentation().runOnMainSync(() -> fragment.onPrepareOptionsMenu(menu));
    assertTrue("notes must show the toggle", favoritesFirstItem.isVisible());
  }

  @Test
  public void favoriteCommitIgnoresUnrelatedUpdatesBeforeCommit() {
    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    Note other = new Note();
    other.setTitle("Another note");
    other.setContent("content");
    dbHelper.updateNote(other, false);
    reloadNotes();
    waitUntil("initial order", () -> visibleOrderIs(other.get_id(), note.get_id()));

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(1, longClick()));
    RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
    Object adapterBefore = list.getAdapter();
    activityRule.getActivity().runOnUiThread(() -> {
      getListFragment().favoriteNotes(true);
      EventBus.getDefault().post(new NotesUpdatedEvent(List.of(other)));
    });
    flushNoteLoaderQueue();
    getInstrumentation().waitForIdleSync();
    assertSame("unrelated update must not reload", adapterBefore, list.getAdapter());

    activityRule.getActivity().runOnUiThread(() -> activityRule.getActivity().commitPending());
    waitForFavoriteWrites();
    waitUntil("favorite moved first", () -> visibleOrderIs(note.get_id(), other.get_id()));
  }

  @Test
  public void editorFavoriteSaveReordersVisibleNotes() {
    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    Note other = new Note();
    other.setTitle("Another note");
    other.setContent("content");
    dbHelper.updateNote(other, false);
    reloadNotes();
    waitUntil("initial order", () -> visibleOrderIs(other.get_id(), note.get_id()));

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(1, click()));
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT));
    clickDetailMenuItem(R.id.menu_favorite, R.string.add_favorite);
    waitUntil("favorite is saved", () -> dbHelper.getNote(note.get_id()).isFavorite());

    pressBack();

    waitUntil("favorite moved first", () -> visibleOrderIs(note.get_id(), other.get_id()));
  }

  @Test
  public void favoritesSearchSurvivesBulkUnfavoriteCommit() throws Exception {
    Note matching = new Note();
    matching.setTitle("match favorite");
    matching.setContent("content");
    dbHelper.updateNote(matching, false);
    assertTrue(dbHelper.updateNoteFavorite(matching.get_id(), true));
    Note otherFavorite = new Note();
    otherFavorite.setTitle("other favorite");
    otherFavorite.setContent("content");
    dbHelper.updateNote(otherFavorite, false);
    assertTrue(dbHelper.updateNoteFavorite(otherFavorite.get_id(), true));

    Prefs.putString(PREF_NAVIGATION, "Favorites");
    reloadNotes();
    waitUntil("favorites loaded", () -> visibleNoteCount() == 2);

    activityRule.getActivity().runOnUiThread(() -> {
      ListFragment fragment = getListFragment();
      setFieldValue(fragment, "searchQuery", "match");
      setFieldValue(fragment, "searchTags", null);
      fragment.toggleSearchLabel(true);
      NoteLoaderTask.getInstance().execute("getNotesByPattern", "match");
    });
    waitUntil("search filtered", () -> visibleNoteCount() == 1
        && visibleNoteIdAt(0) == matching.get_id());

    CountDownLatch reloaded = new CountDownLatch(1);
    Object subscriber = new Object() {
      public void onEvent(NotesLoadedEvent event) {
        reloaded.countDown();
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      onView(withId(R.id.list)).perform(
          RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
      activityRule.getActivity().runOnUiThread(() -> {
        getListFragment().favoriteNotes(false);
        activityRule.getActivity().commitPending();
      });
      assertTrue("favorite reload completed", reloaded.await(5, TimeUnit.SECONDS));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }

    assertEquals(0, visibleNoteCount());
    assertEquals("match", getFieldValue(getListFragment(), "searchQuery"));
    assertEquals(Boolean.TRUE, getFieldValue(getListFragment(), "searchLabelActive"));
    TextView searchLabel = activityRule.getActivity().findViewById(R.id.search_query);
    assertTrue(searchLabel.getText().toString().contains("match"));
  }

  @Test
  public void failedFavoriteCommitSettlesPendingAndAllowsLaterReloads() throws Exception {
    Note target = new Note();
    target.setTitle("aaa target");
    target.setContent("content");
    dbHelper.updateNote(target, false);
    assertTrue(dbHelper.updateNoteFavorite(target.get_id(), true));
    Note other = new Note();
    other.setTitle("bbb other");
    other.setContent("content");
    dbHelper.updateNote(other, false);
    assertTrue(dbHelper.updateNoteFavorite(other.get_id(), true));

    Prefs.putString(PREF_NAVIGATION, "Favorites");
    reloadNotes();
    waitUntil("favorites loaded", () -> visibleNoteCount() == 2);

    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
    activityRule.getActivity().runOnUiThread(() -> getListFragment().favoriteNotes(false));
    dbHelper.trashNote(dbHelper.getNote(target.get_id()), true);
    activityRule.getActivity().runOnUiThread(() -> activityRule.getActivity().commitPending());
    waitForFavoriteWrites();
    getInstrumentation().waitForIdleSync();

    assertTrue("pending favorite writes settled",
        ((Set<?>) getFieldValue(getListFragment(), "pendingFavoriteOrder")).isEmpty());

    Note persistedOther = dbHelper.getNote(other.get_id());
    Note editor = new Note(persistedOther);
    editor.setFavorite(false);
    new SaveNoteTask(true, persistedOther, new Note(persistedOther))
        .executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, editor);

    waitUntil("editor favorite saved", () -> !dbHelper.getNote(other.get_id()).isFavorite());
    waitUntil("favorite list reloaded", () -> visibleNoteCount() == 0);
  }

  @Test
  public void bulkFavoriteUndoRestoresPreviousState() {
    onView(withId(R.id.list)).perform(
        RecyclerViewActions.actionOnItemAtPosition(0, longClick()));
    activityRule.getActivity().runOnUiThread(() -> {
      ListFragment fragment = getListFragment();
      fragment.favoriteNotes(true);
      fragment.onUndo(null);
    });

    waitForFavoriteWrites();

    assertFalse(dbHelper.getNote(note.get_id()).isFavorite());
    waitUntil("row heart is hidden", () -> isFavoriteIconVisible(false));
  }

  @Test
  public void drawerFavoritesItemFollowsFavoriteCount() throws Exception {
    DynamicNavigationLookupTable lookupTable = DynamicNavigationLookupTable.getInstance();
    lookupTable.update();
    assertFalse(containsFavorites(buildMainMenu()));

    assertTrue(dbHelper.updateNoteFavorite(note.get_id(), true));
    lookupTable.update();

    assertTrue(containsFavorites(buildMainMenu()));
  }

  private void openNoteInEditor() {
    onView(withId(R.id.list)).perform(RecyclerViewActions.actionOnItemAtPosition(0, click()));
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT));
  }

  private void clickDetailMenuItem(int itemId, int textRes) {
    try {
      onView(withId(itemId)).perform(click());
    } catch (NoMatchingViewException e) {
      openActionBarOverflowOrOptionsMenu(getInstrumentation().getTargetContext());
      onView(withText(textRes)).perform(click());
    }
  }

  private void clickActionModeItem(int itemId, int textRes) {
    try {
      onView(withId(itemId)).perform(click());
    } catch (NoMatchingViewException e) {
      onView(allOf(
          withClassName(endsWith("OverflowMenuButton")),
          isDisplayed(),
          isDescendantOfA(withClassName(is("androidx.appcompat.widget.ActionBarContextView")))))
          .perform(click());
      onView(withText(textRes)).perform(click());
    }
  }

  private boolean isFavoriteIconVisible(boolean visible) {
    View root = activityRule.getActivity().findViewById(R.id.list);
    if (root == null) {
      return false;
    }
    View icon = root.findViewById(R.id.favoriteIcon);
    return icon != null && (icon.getVisibility() == View.VISIBLE) == visible;
  }

  private static boolean containsFavorites(List<NavigationItem> items) {
    for (NavigationItem item : items) {
      if (Navigation.getNavigationCode(item.getArrayIndex()) == Navigation.FAVORITES) {
        return true;
      }
    }
    return false;
  }

  @SuppressWarnings("unchecked")
  private List<NavigationItem> buildMainMenu() throws Exception {
    var fragment = activityRule.getActivity().getSupportFragmentManager()
        .findFragmentByTag(MainActivity.FRAGMENT_LIST_TAG);
    assertNotNull(fragment);
    Method method = Class.forName("it.feio.android.omninotes.async.MainMenuTask")
        .getDeclaredMethod("buildMainMenu");
    method.setAccessible(true);
    return (List<NavigationItem>) method.invoke(
        new it.feio.android.omninotes.async.MainMenuTask(fragment));
  }

  private DetailFragment getDetailFragment() {
    DetailFragment fragment = (DetailFragment) activityRule.getActivity()
        .getSupportFragmentManager().findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
    assertNotNull("detail fragment should exist", fragment);
    return fragment;
  }

  private ListFragment getListFragment() {
    ListFragment fragment = (ListFragment) activityRule.getActivity()
        .getSupportFragmentManager().findFragmentByTag(MainActivity.FRAGMENT_LIST_TAG);
    assertNotNull("list fragment should exist", fragment);
    return fragment;
  }

  private void reloadNotes() {
    activityRule.getActivity().runOnUiThread(() ->
        EventBus.getDefault().post(new CategoriesUpdatedEvent()));
  }

  private boolean visibleOrderIs(long firstNoteId, long secondNoteId) {
    RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
    if (list == null || !(list.getAdapter() instanceof NoteAdapter)) {
      return false;
    }
    NoteAdapter adapter = (NoteAdapter) list.getAdapter();
    return adapter.getItemCount() == 2
        && adapter.getItem(0).get_id() == firstNoteId
        && adapter.getItem(1).get_id() == secondNoteId;
  }

  private int visibleNoteCount() {
    RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
    return list == null || list.getAdapter() == null ? 0 : list.getAdapter().getItemCount();
  }

  private long visibleNoteIdAt(int position) {
    RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
    return ((NoteAdapter) list.getAdapter()).getItem(position).get_id();
  }

  private static void flushNoteLoaderQueue() {
    CountDownLatch latch = new CountDownLatch(1);
    AsyncTask.SERIAL_EXECUTOR.execute(latch::countDown);
    try {
      assertTrue("note loader queue drained", latch.await(5, TimeUnit.SECONDS));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  private static Object getFieldValue(Object target, String name) {
    try {
      Field field = target.getClass().getDeclaredField(name);
      field.setAccessible(true);
      return field.get(target);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static void setFieldValue(Object target, String name, Object value) {
    try {
      Field field = target.getClass().getDeclaredField(name);
      field.setAccessible(true);
      field.set(target, value);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static void showSortingSubmenu(ListFragment fragment) {
    try {
      Method method = ListFragment.class.getDeclaredMethod("initSortingSubmenu");
      method.setAccessible(true);
      method.invoke(fragment);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static Note getNoteField(DetailFragment fragment, String name) {
    try {
      Field field = DetailFragment.class.getDeclaredField(name);
      field.setAccessible(true);
      return (Note) field.get(fragment);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static void waitForFavoriteWrites() {
    ThreadPoolExecutor executor = (ThreadPoolExecutor) AsyncTask.THREAD_POOL_EXECUTOR;
    SystemClock.sleep(100L);
    waitUntil("favorite writes completed",
        () -> executor.getActiveCount() == 0 && executor.getQueue().isEmpty());
  }

  private static void waitUntil(String description, BooleanSupplier condition) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (condition.getAsBoolean()) {
        return;
      }
      try {
        Thread.sleep(POLL_INTERVAL);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    assertTrue(description, condition.getAsBoolean());
  }
}