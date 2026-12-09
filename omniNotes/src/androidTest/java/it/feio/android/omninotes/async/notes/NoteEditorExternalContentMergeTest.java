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

package it.feio.android.omninotes.async.notes;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.ui.BaseEspressoTest;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class NoteEditorExternalContentMergeTest extends BaseEspressoTest {

  private static final long TIMEOUT_MS = 10000;
  private static final long POLL_MS = 50;
  private static final String ORIGINAL_TITLE = "original title";
  private static final String ORIGINAL_CONTENT = "original content";
  private static final String EXTERNAL_CONTENT = "external content";

  @Test
  public void titleOnlySaveKeepsExternalContentWrittenWhileEditorIsOpen() {
    var note = createTestNote(ORIGINAL_TITLE, ORIGINAL_CONTENT, 0);
    awaitNoteList();
    onView(withId(R.id.list)).perform(RecyclerViewActions.actionOnItemAtPosition(0, click()));
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT_MS));
    awaitEditorContent(ORIGINAL_CONTENT);

    assertTrue(dbHelper.updateNoteContent(note.get_id(), ORIGINAL_CONTENT, EXTERNAL_CONTENT));
    assertEquals(EXTERNAL_CONTENT, dbHelper.getNote(note.get_id()).getContent());
    assertEquals("the editor must not have been reloaded", ORIGINAL_CONTENT, editorContent());

    onView(withId(R.id.detail_title))
        .perform(replaceText("edited title"), closeSoftKeyboard());
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> getDetailFragment().saveAndExit());

    awaitStoredNote(note.get_id(), "edited title", EXTERNAL_CONTENT);
  }

  private void awaitNoteList() {
    onView(isRoot()).perform(waitId(R.id.list, TIMEOUT_MS));
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      var count = new int[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
        count[0] = list != null && list.getAdapter() != null ? list.getAdapter().getItemCount() : 0;
      });
      if (count[0] > 0) {
        return;
      }
      sleep();
    }
    throw new AssertionError("note list did not show the saved note");
  }

  private void awaitEditorContent(String expected) {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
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
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      try {
        content[0] = ((Note) getField(getDetailFragment(), "noteTmp")).getContent();
      } catch (ReflectiveOperationException e) {
        throw new AssertionError(e);
      }
    });
    return content[0];
  }

  private void awaitStoredNote(long noteId, String expectedTitle, String expectedContent) {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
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

  private DetailFragment getDetailFragment() {
    var fragment = (DetailFragment) activityRule.getActivity().getSupportFragmentManager()
        .findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
    assertNotNull("detail fragment should exist", fragment);
    return fragment;
  }

  private static Object getField(Object target, String name) throws ReflectiveOperationException {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }

  private static void sleep() {
    try {
      Thread.sleep(POLL_MS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}