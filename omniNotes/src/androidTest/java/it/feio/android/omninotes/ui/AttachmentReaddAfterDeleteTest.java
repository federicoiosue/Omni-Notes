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
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.intent.Intents.intending;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anything;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.PerformException;
import androidx.test.espresso.intent.Intents;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.adapters.AttachmentAdapter;
import it.feio.android.omninotes.models.views.ExpandableHeightGridView;
import it.feio.android.omninotes.utils.FileProviderHelper;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Regression test for #1025: after deleting the only attachment, adding a new one must show it in
 * the editor grid and persist only the new attachment.
 */
@RunWith(AndroidJUnit4.class)
public class AttachmentReaddAfterDeleteTest extends BaseEspressoTest {

  private static final long TIMEOUT_MS = 5000;

  private File sourceImage;
  private File deletedAttachmentFile;
  private File newAttachmentFile;

  @Test
  public void readdAfterDeleteAllShowsAndPersistsOnlyNewAttachment() throws Exception {
    Intents.init();
    try {
      Uri imageUri = createTempImageUri();
      stubCameraResult();
      stubGalleryResult(imageUri);

      openNewNote();
      addPhotoWithCamera();
      waitForModelCount(1);
      waitForAdapterCount(1);

      Uri deletedUri = getModelAttachments().get(0).getUri();
      deletedAttachmentFile = new File(deletedUri.getPath());
      String deletedUriString = deletedUri.toString();

      deleteAllAttachments();
      waitForModelCount(0);
      waitForAdapterCount(0);

      addPhotoFromGallery();
      waitForModelCount(1);
      waitForAdapterCount(1);
      waitForGridChildCount(1);

      DetailFragment fragment = getDetailFragment();
      AttachmentAdapter adapter = getAdapter(fragment);
      ExpandableHeightGridView grid = getGrid(fragment);
      List<Attachment> modelAttachments = getModelAttachments();

      assertEquals("model must contain only the new attachment", 1, modelAttachments.size());
      assertEquals("adapter must be backed by the model list", 1, adapter.getCount());
      assertEquals("adapter and model must expose the same attachment",
          modelAttachments.get(0).getUri().toString(),
          adapter.getItem(0).getUri().toString());
      assertTrue("grid must have a child", grid.getChildCount() > 0);
      assertTrue("grid must be shown", grid.isShown());
      assertTrue("grid child must be shown", grid.getChildAt(0).isShown());
      assertTrue("grid child must have a visible area",
          grid.getChildAt(0).getGlobalVisibleRect(new android.graphics.Rect()));
      onView(withId(R.id.gridview_item_picture)).check(matches(isDisplayed()));

      Uri newAttachmentUri = modelAttachments.get(0).getUri();
      newAttachmentFile = new File(newAttachmentUri.getPath());
      String newUri = newAttachmentUri.toString();
      assertFalse("the re-added attachment must differ from the deleted one",
          deletedUriString.equals(newUri));

      saveAndExit(fragment);
      Note savedNote = waitForSavedNote();
      assertEquals("database must contain exactly one note", 1,
          dbHelper.getAllNotes(false).size());
      assertEquals("database note must contain exactly one attachment", 1,
          savedNote.getAttachmentsList().size());
      assertEquals("database must retain the new attachment",
          newUri, savedNote.getAttachmentsList().get(0).getUri().toString());
      assertFalse("database must not retain the deleted attachment",
          deletedUriString.equals(savedNote.getAttachmentsList().get(0).getUri().toString()));
    } finally {
      Intents.release();
      deleteQuietly(sourceImage);
      deleteQuietly(deletedAttachmentFile);
      deleteQuietly(newAttachmentFile);
    }
  }

  private void stubCameraResult() {
    Bitmap icon = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
    icon.eraseColor(0xFF336699);
    Intent resultData = new Intent();
    resultData.putExtra("data", icon);
    intending(hasAction(MediaStore.ACTION_IMAGE_CAPTURE)).respondWith(
        new Instrumentation.ActivityResult(Activity.RESULT_OK, resultData));
  }

  private void stubGalleryResult(Uri imageUri) {
    Intent resultData = new Intent();
    resultData.setData(imageUri);
    intending(hasAction(Intent.ACTION_GET_CONTENT)).respondWith(
        new Instrumentation.ActivityResult(Activity.RESULT_OK, resultData));
  }

  private Uri createTempImageUri() throws Exception {
    Bitmap image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
    image.eraseColor(0xFF336699);
    sourceImage = new File(InstrumentationRegistry.getInstrumentation().getTargetContext()
        .getExternalFilesDir(null), "readd-after-delete-source.png");
    try (FileOutputStream out = new FileOutputStream(sourceImage)) {
      assertTrue("temp image must be encoded", image.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
    return FileProviderHelper.getFileProvider(sourceImage);
  }

  private void openNewNote() {
    onView(allOf(withId(R.id.fab_expand_menu_button), isDisplayed())).perform(click());
    onView(allOf(withId(R.id.fab_note), isDisplayed())).perform(click());
    onView(withId(R.id.detail_title)).perform(replaceText("attachment test"),
        closeSoftKeyboard());
  }

  private void addPhotoWithCamera() {
    onView(withId(R.id.menu_attachment)).perform(click());
    onView(withId(R.id.camera)).perform(click());
  }

  private void addPhotoFromGallery() {
    onView(withId(R.id.menu_attachment)).perform(click());
    onView(withId(R.id.files)).perform(click());
  }

  private void deleteAllAttachments() {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (true) {
      try {
        // On small screens the grid can be taller than its scrolling viewport, so the
        // regular longClick() would fail Espresso's 90% visibility constraint.
        onData(anything()).inAdapterView(withId(R.id.gridview)).atPosition(0)
            .perform(getLongClickAction());
        onView(withText("Delete All")).perform(click());
        break;
      } catch (NoMatchingViewException | PerformException e) {
        // Thumbnail loading can rebind the grid item during the long-click, and its trailing
        // touch can dismiss the popup as soon as it appears.
        if (System.currentTimeMillis() >= deadline) {
          throw e;
        }
      }
    }
    onView(withText(R.string.confirm)).perform(click());
  }

  private void saveAndExit(DetailFragment fragment) {
    InstrumentationRegistry.getInstrumentation().runOnMainSync(fragment::saveAndExit);
  }

  private Note waitForSavedNote() throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      List<Note> notes = dbHelper.getAllNotes(false);
      if (notes.size() == 1 && !notes.get(0).getAttachmentsList().isEmpty()) {
        return notes.get(0);
      }
      Thread.sleep(50);
    }
    throw new AssertionError("note was not saved with its attachment");
  }

  private DetailFragment getDetailFragment() {
    DetailFragment fragment = (DetailFragment) activityRule.getActivity()
        .getSupportFragmentManager().findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
    assertNotNull("detail fragment should exist", fragment);
    return fragment;
  }

  private AttachmentAdapter getAdapter(DetailFragment fragment) throws Exception {
    Field field = DetailFragment.class.getDeclaredField("mAttachmentAdapter");
    field.setAccessible(true);
    return (AttachmentAdapter) field.get(fragment);
  }

  private ExpandableHeightGridView getGrid(DetailFragment fragment) throws Exception {
    Field field = DetailFragment.class.getDeclaredField("mGridView");
    field.setAccessible(true);
    return (ExpandableHeightGridView) field.get(fragment);
  }

  private List<Attachment> getModelAttachments() throws Exception {
    Field field = DetailFragment.class.getDeclaredField("noteTmp");
    field.setAccessible(true);
    Note note = (Note) field.get(getDetailFragment());
    return note.getAttachmentsList();
  }

  private void waitForModelCount(int expected) throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final int[] count = new int[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        try {
          count[0] = getModelAttachments().size();
        } catch (Exception e) {
          count[0] = -1;
        }
      });
      if (count[0] == expected) {
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError("model attachment count did not become " + expected);
  }

  private void waitForAdapterCount(int expected) throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final int[] count = new int[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        try {
          count[0] = getAdapter(getDetailFragment()).getCount();
        } catch (Exception e) {
          count[0] = -1;
        }
      });
      if (count[0] == expected) {
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError("adapter attachment count did not become " + expected);
  }

  private void waitForGridChildCount(int expected) throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final int[] count = new int[1];
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        try {
          count[0] = getGrid(getDetailFragment()).getChildCount();
        } catch (Exception e) {
          count[0] = -1;
        }
      });
      if (count[0] == expected) {
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError("grid child count did not become " + expected);
  }

  private static void deleteQuietly(File file) {
    if (file != null && file.exists() && !file.delete()) {
      file.deleteOnExit();
    }
  }
}