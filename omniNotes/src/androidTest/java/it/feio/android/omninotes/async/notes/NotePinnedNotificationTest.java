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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.content.Context;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.helpers.notifications.NotificationChannels.NotificationChannelNames;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * A note pinned as an ongoing notification must not survive trashing or permanent deletion of the
 * note (see issue #1037).
 */
@RunWith(AndroidJUnit4.class)
public class NotePinnedNotificationTest extends BaseAndroidTestCase {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;

  private NotificationManager notificationManager;

  @Before
  public void setUpNotifications() {
    notificationManager =
        (NotificationManager) testContext.getSystemService(Context.NOTIFICATION_SERVICE);
    new NotificationsHelper(testContext).initNotificationChannels();
    notificationManager.cancelAll();
  }

  @After
  public void tearDownNotifications() {
    notificationManager.cancelAll();
  }

  @Test
  public void trashingNoteThroughProcessorDismissesPinnedNotification() {
    var note = createTestNote("Pinned trashed", "content", 0);
    var otherNote = createTestNote("Pinned unrelated", "content", 0,
        note.getCreation() + 1);
    assertNotEquals("Notes must have distinct ids", note.get_id(), otherNote.get_id());
    showPinnedNotification(note);
    waitForNotificationActive(note);
    showPinnedNotification(otherNote);
    waitForNotificationActive(otherNote);

    new NoteProcessorTrash(List.of(note), true).processNote(note);

    waitForNotificationDismissed(note);
    waitForNotificationActive(otherNote);
  }

  @Test
  public void trashingNoteThroughSaveNoteTaskDismissesPinnedNotification() {
    var note = createTestNote("Pinned saved", "content", 0);
    var otherNote = createTestNote("Pinned unrelated save", "content", 0,
        note.getCreation() + 1);
    assertNotEquals("Notes must have distinct ids", note.get_id(), otherNote.get_id());
    showPinnedNotification(note);
    waitForNotificationActive(note);
    showPinnedNotification(otherNote);
    waitForNotificationActive(otherNote);
    var original = new Note(note);
    note.setTrashed(true);

    new SaveNoteTask(false, original, note, null).doInBackground(note);

    waitForNotificationDismissed(note);
    waitForNotificationActive(otherNote);
  }

  @Test
  public void permanentlyDeletingNoteDismissesPinnedNotification() {
    var note = createTestNote("Pinned deleted", "content", 0);
    var otherNote = createTestNote("Pinned unrelated delete", "content", 0,
        note.getCreation() + 1);
    assertNotEquals("Notes must have distinct ids", note.get_id(), otherNote.get_id());
    showPinnedNotification(note);
    waitForNotificationActive(note);
    showPinnedNotification(otherNote);
    waitForNotificationActive(otherNote);

    new NoteProcessorDelete(List.of(note)).processNote(note);

    waitForNotificationDismissed(note);
    waitForNotificationActive(otherNote);
  }

  private void showPinnedNotification(Note note) {
    new NotificationsHelper(testContext)
        .createOngoingNotification(NotificationChannelNames.PINNED,
            R.drawable.ic_stat_notification, note.getTitle(), null)
        .setMessage(note.getContent())
        .show(note.get_id());
  }

  private void waitForNotificationActive(Note note) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (isPinnedNotificationActive(note)) {
        return;
      }
      SystemClock.sleep(POLL_INTERVAL);
    }
    assertTrue("The pinned notification did not become active within " + TIMEOUT
        + " ms: it may be genuinely missing, not merely delayed",
        isPinnedNotificationActive(note));
  }

  private void waitForNotificationDismissed(Note note) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (!isPinnedNotificationActive(note)) {
        return;
      }
      SystemClock.sleep(POLL_INTERVAL);
    }
    assertFalse("The pinned notification was not dismissed", isPinnedNotificationActive(note));
  }

  private boolean isPinnedNotificationActive(Note note) {
    for (var activeNotification : notificationManager.getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(note.get_id()).equals(activeNotification.getTag())) {
        return true;
      }
    }
    return false;
  }
}