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
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.fail;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class EditorDeletedNoteNavigationTest extends BaseEspressoTest {

  @Test
  public void saveAfterExternalDeletionClosesEditor() {
    var note = createTestNote("Delete me", "content", 0);
    selectNoteInList(0);
    onView(withId(R.id.detail_title)).perform(replaceText("Edited"), closeSoftKeyboard());
    dbHelper.deleteNote(note);

    var fragment = (DetailFragment) activityRule.getActivity().getSupportFragmentManager()
        .findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
    assertNotNull(fragment);
    activityRule.getActivity().runOnUiThread(fragment::saveAndExit);

    waitUntilEditorIsClosed();
    assertNull(dbHelper.getNote(note.get_id()));
  }

  private void waitUntilEditorIsClosed() {
    long deadline = System.currentTimeMillis() + 5000;
    while (System.currentTimeMillis() < deadline) {
      var detailShown = new boolean[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> detailShown[0] =
          activityRule.getActivity().getSupportFragmentManager()
              .findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG) != null);
      if (!detailShown[0]) {
        return;
      }
      try {
        Thread.sleep(50);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
    fail("Editor did not close after the note was deleted");
  }

}