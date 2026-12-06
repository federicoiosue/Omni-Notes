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
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_NOTE;
import static it.feio.android.omninotes.utils.ConstantsBase.MIME_TYPE_IMAGE;
import static org.hamcrest.Matchers.anything;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.DetailFragment;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.async.bus.CategoriesUpdatedEvent;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.receiver.AlarmReceiver;
import it.feio.android.omninotes.utils.ParcelableUtil;
import it.feio.android.omninotes.utils.ReminderHelper;
import it.feio.android.omninotes.utils.StorageHelper;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DiscardAfterReminderTest extends BaseEspressoTest {

  private static final long TIMEOUT_MS = 10000;
  private static final long POLL_MS = 50;

  private File savedImage;
  private File newImage;
  private Note savedNote;

  @After
  public void deleteTestFiles() {
    deleteQuietly(savedImage);
    deleteQuietly(newImage);
    if (savedNote != null) {
      ReminderHelper.removeReminder(testContext, savedNote);
    }
  }

  @Test
  public void discardAfterReminderPreservesSavedImageFileAndReference() throws Exception {
    var saved = createNoteWithSavedImage("reminder discard");
    openNoteInEditor();
    editTitle();
    var fragment = getDetailFragment();
    var editorAttachment = getNoteTmp(fragment).getAttachmentsList().get(0);
    assertTrue("saved image must exist before the reminder", savedImage.exists());

    fireReminder(saved);
    awaitEditorBaselineReplaced(fragment, editorAttachment);
    cancelNotifications();
    assertIdentityMismatch(fragment);

    var afterReminder = dbHelper.getNote(saved.get_id());
    assertEquals(1, afterReminder.getAttachmentsList().size());
    assertTrue("reminder alone must not delete the file", savedImage.exists());

    discardChanges();
    awaitNoteList();

    assertTrue("discard must not delete the saved image file", savedImage.exists());
    var reloaded = dbHelper.getNote(saved.get_id());
    assertNotNull(reloaded);
    assertEquals("discard must keep the saved attachment reference",
        1, reloaded.getAttachmentsList().size());
    assertEquals(saved.getAttachmentsList().get(0).getId(),
        reloaded.getAttachmentsList().get(0).getId());
  }

  @Test
  public void discardAfterReminderKeepsSavedImageOpenable() throws Exception {
    var saved = createNoteWithSavedImage("reminder open");
    openNoteInEditor();
    editTitle();
    var fragment = getDetailFragment();
    var editorAttachment = getNoteTmp(fragment).getAttachmentsList().get(0);

    fireReminder(saved);
    awaitEditorBaselineReplaced(fragment, editorAttachment);
    cancelNotifications();

    discardChanges();
    awaitNoteList();

    openNoteInEditor();
    onView(withId(R.id.gridview_item_picture)).check(matches(isDisplayed()));
    onData(anything()).inAdapterView(withId(R.id.gridview)).atPosition(0).perform(click());
    onView(isRoot()).perform(waitId(R.id.gallery_root, TIMEOUT_MS));
  }

  @Test
  public void discardAfterReminderDeletesOnlyNewUnsavedAttachment() throws Exception {
    var saved = createNoteWithSavedImage("reminder new attachment");
    openNoteInEditor();
    editTitle();
    var fragment = getDetailFragment();
    var editorAttachment = getNoteTmp(fragment).getAttachmentsList().get(0);

    fireReminder(saved);
    awaitEditorBaselineReplaced(fragment, editorAttachment);
    cancelNotifications();

    newImage = new File(StorageHelper.getAttachmentDir(),
        "discard-new-" + System.nanoTime() + ".jpeg");
    writeTestImage(newImage);
    var newAttachment = new Attachment(Uri.fromFile(newImage), MIME_TYPE_IMAGE);
    newAttachment.setName("new image");
    addAttachment(fragment, newAttachment);
    waitForModelCount(2);

    discardChanges();
    awaitNoteList();

    assertFalse("discard must delete the new unsaved attachment file", newImage.exists());
    assertTrue("discard must keep the saved attachment file", savedImage.exists());
    var reloaded = dbHelper.getNote(saved.get_id());
    assertEquals(1, reloaded.getAttachmentsList().size());
    assertEquals(saved.getAttachmentsList().get(0).getId(),
        reloaded.getAttachmentsList().get(0).getId());
  }

  private Note createNoteWithSavedImage(String title) throws Exception {
    savedImage = new File(StorageHelper.getAttachmentDir(),
        "discard-saved-" + System.nanoTime() + ".jpeg");
    writeTestImage(savedImage);
    var note = new Note();
    note.setTitle(title);
    note.setContent("content");
    long now = System.currentTimeMillis();
    note.setCreation(now);
    note.setLastModification(now);
    note.setAlarm(String.valueOf(now + 3_600_000));
    var attachment = new Attachment(Uri.fromFile(savedImage), MIME_TYPE_IMAGE);
    attachment.setName("saved image");
    note.addAttachment(attachment);
    dbHelper.updateNote(note, false);
    var saved = dbHelper.getNote(note.get_id());
    savedNote = saved;
    EventBus.getDefault().post(new NotesUpdatedEvent(Collections.singletonList(saved)));
    EventBus.getDefault().post(new CategoriesUpdatedEvent());
    return saved;
  }

  private void openNoteInEditor() throws Exception {
    awaitNoteList();
    selectNoteInList(0);
    onView(isRoot()).perform(waitId(R.id.detail_title, TIMEOUT_MS));
  }

  private void editTitle() {
    onView(withId(R.id.detail_title)).perform(replaceText("edited title"), closeSoftKeyboard());
  }

  private void fireReminder(Note saved) {
    var intent = new Intent(testContext, AlarmReceiver.class);
    intent.putExtra(INTENT_NOTE, ParcelableUtil.marshall(saved));
    new AlarmReceiver().onReceive(testContext, intent);
  }

  private void awaitEditorBaselineReplaced(DetailFragment fragment, Attachment editorAttachment)
      throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final boolean[] replaced = {false};
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        try {
          var baseline = getField(fragment, "note");
          replaced[0] = baseline != null && !baseline.getAttachmentsList().isEmpty()
              && baseline.getAttachmentsList().get(0) != editorAttachment;
        } catch (Exception ignored) {
          // keep polling
        }
      });
      if (replaced[0]) {
        return;
      }
      Thread.sleep(POLL_MS);
    }
    throw new AssertionError("reminder did not replace the editor baseline note");
  }

  private void assertIdentityMismatch(DetailFragment fragment) throws Exception {
    final Note[] baseline = new Note[1];
    final Note[] editor = new Note[1];
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      try {
        baseline[0] = getField(fragment, "note");
        editor[0] = getField(fragment, "noteTmp");
      } catch (Exception e) {
        throw new AssertionError(e);
      }
    });
    var baselineAttachment = baseline[0].getAttachmentsList().get(0);
    var editorAttachment = editor[0].getAttachmentsList().get(0);
    assertNotSame("reminder must reload the attachment as a new instance", editorAttachment,
        baselineAttachment);
    assertEquals("both copies must point to the same saved attachment",
        editorAttachment.getId(), baselineAttachment.getId());
    assertFalse("identity-based contains must fail for the reloaded copy",
        baseline[0].getAttachmentsList().contains(editorAttachment));
    assertFalse("identity-based list equality must fail for the reloaded copy",
        editor[0].getAttachmentsList().equals(baseline[0].getAttachmentsList()));
  }

  private void discardChanges() throws Exception {
    awaitWindowFocus();
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      try {
        Method discard = DetailFragment.class.getDeclaredMethod("discard");
        discard.setAccessible(true);
        discard.invoke(getDetailFragment());
      } catch (Exception e) {
        throw new AssertionError(e);
      }
    });
    onView(withText(R.string.ok)).inRoot(isDialog()).perform(click());
  }

  private void cancelNotifications() {
    var notificationManager = (NotificationManager) testContext.getSystemService(
        Context.NOTIFICATION_SERVICE);
    notificationManager.cancelAll();
  }

  private void awaitWindowFocus() throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final boolean[] focused = {false};
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
          focused[0] = activityRule.getActivity().getWindow().getDecorView().hasWindowFocus());
      if (focused[0]) {
        return;
      }
      Thread.sleep(POLL_MS);
    }
    throw new AssertionError("activity window did not regain focus");
  }

  private void addAttachment(DetailFragment fragment, Attachment attachment) {
    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
      try {
        Method addAttachment = DetailFragment.class.getDeclaredMethod("addAttachment",
            Attachment.class);
        addAttachment.setAccessible(true);
        addAttachment.invoke(fragment, attachment);
      } catch (Exception e) {
        throw new AssertionError(e);
      }
    });
  }

  private void waitForModelCount(int expected) throws Exception {
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final int[] count = {-1};
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        try {
          count[0] = getNoteTmp(getDetailFragment()).getAttachmentsList().size();
        } catch (Exception ignored) {
          // keep polling
        }
      });
      if (count[0] == expected) {
        return;
      }
      Thread.sleep(POLL_MS);
    }
    throw new AssertionError("editor attachment count did not become " + expected);
  }

  private void awaitNoteList() throws Exception {
    onView(isRoot()).perform(waitId(R.id.list, TIMEOUT_MS));
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (System.currentTimeMillis() < deadline) {
      final int[] count = {0};
      InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
        RecyclerView list = activityRule.getActivity().findViewById(R.id.list);
        count[0] = list != null && list.getAdapter() != null ? list.getAdapter().getItemCount() : 0;
      });
      if (count[0] > 0) {
        return;
      }
      Thread.sleep(POLL_MS);
    }
    throw new AssertionError("note list did not show the saved note");
  }

  private DetailFragment getDetailFragment() {
    DetailFragment fragment = (DetailFragment) activityRule.getActivity()
        .getSupportFragmentManager().findFragmentByTag(MainActivity.FRAGMENT_DETAIL_TAG);
    assertNotNull("detail fragment should exist", fragment);
    return fragment;
  }

  private static Note getNoteTmp(DetailFragment fragment) throws Exception {
    return getField(fragment, "noteTmp");
  }

  private static Note getField(DetailFragment fragment, String name) throws Exception {
    Field field = DetailFragment.class.getDeclaredField(name);
    field.setAccessible(true);
    return (Note) field.get(fragment);
  }

  private static void writeTestImage(File file) throws Exception {
    Bitmap image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
    image.eraseColor(0xFF336699);
    try (FileOutputStream out = new FileOutputStream(file)) {
      assertTrue("temp image must be encoded", image.compress(Bitmap.CompressFormat.JPEG, 100, out));
    } finally {
      image.recycle();
    }
  }

  private static void deleteQuietly(File file) {
    if (file != null && file.exists() && !file.delete()) {
      file.deleteOnExit();
    }
  }
}