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

import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_DISMISS;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_POSTPONE;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_SNOOZE;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_NOTE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.SnoozeActivity;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.async.notes.SaveNoteTask;
import it.feio.android.omninotes.helpers.IntentHelper;
import it.feio.android.omninotes.helpers.date.RecurrenceHelper;
import it.feio.android.omninotes.helpers.notifications.NotificationChannels.NotificationChannelNames;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.receiver.AlarmReceiver;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.ReminderHelper;
import java.util.Calendar;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SnoozeActivityTest extends BaseAndroidTestCase {

  private static final long TIMEOUT = 5000;
  private static final long POLL_INTERVAL = 50;
  private static final String RECURRENCE = "FREQ=DAILY;COUNT=30;WKST=MO";
  private static final int SNOOZE_DELAY_MINUTES = 10;
  private static final long SNOOZE_DELAY_MILLIS = TimeUnit.MINUTES.toMillis(SNOOZE_DELAY_MINUTES);

  @Rule
  public ActivityTestRule<SnoozeActivity> activityRule =
      new ActivityTestRule<>(SnoozeActivity.class, false, false);

  private NotificationManager notificationManager;

  @Before
  public void setUpSnoozeTests() {
    Context context = ApplicationProvider.getApplicationContext();
    notificationManager =
        (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    new NotificationsHelper(context).initNotificationChannels();
    notificationManager.cancelAll();
    setSnoozeDelayMinutes(SNOOZE_DELAY_MINUTES);
  }

  @After
  public void cleanUpRemindersAndNotifications() {
    Context context = ApplicationProvider.getApplicationContext();
    for (Note note : dbHelper.getAllNotesWithReminder()) {
      ReminderHelper.removeReminder(context, note);
    }
    notificationManager.cancelAll();
  }

  @Test
  public void dismissingStaleReminderKeepsLatestCategoryAndContent() {
    var category = new Category(9401L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    var note = createRecurringNote("stale content");
    var staleNote = new Note(note);

    var currentNote = dbHelper.getNote(note.get_id());
    currentNote.setCategory(category);
    currentNote.setContent("current content with #work");
    dbHelper.updateNote(currentNote, false);

    var intent = new Intent(ApplicationProvider.getApplicationContext(), SnoozeActivity.class);
    intent.setAction(ACTION_DISMISS);
    intent.putExtra(INTENT_NOTE, (android.os.Parcelable) staleNote);
    activityRule.launchActivity(intent);

    waitForNextReminder(note.get_id(), currentNote.getAlarm());
    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(category, reloaded.getCategory());
    assertEquals("current content with #work", reloaded.getContent());
  }

  @Test
  public void doneWithNonRecurringStaleParcelKeepsCurrentContentCategoryAndLastModification()
      throws Exception {
    var category = new Category(9404L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    long creation = Calendar.getInstance().getTimeInMillis() - 10_000;
    var note = new Note();
    note.setTitle("Pinned");
    note.setContent("stale content");
    note.setCreation(creation);
    note.setLastModification(creation);
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    dbHelper.updateNote(note, false);
    var staleNote = new Note(note);
    showPinnedNotification(note);

    var current = dbHelper.getNote(note.get_id());
    current.setCategory(category);
    current.setContent("current content");
    dbHelper.updateNote(current, true);
    long lastModification = dbHelper.getNote(note.get_id()).getLastModification();

    var updateLatch = new CountDownLatch(1);
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent event) {
        if (event.getNotes().stream().anyMatch(n -> note.get_id().equals(n.get_id()))) {
          updateLatch.countDown();
        }
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      launchDoneAction(staleNote);
      assertTrue("Reminder update did not complete",
          updateLatch.await(TIMEOUT, TimeUnit.MILLISECONDS));
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }

    waitForNotificationDismissed(note.get_id());
    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals("current content", reloaded.getContent());
    assertEquals(category, reloaded.getCategory());
    assertEquals(lastModification, reloaded.getLastModification().longValue());
  }

  @Test
  public void reminderUpdateUsesCurrentStateAtExecutionTime() throws Exception {
    var category = new Category(9402L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    var note = createRecurringNote("stale content");
    var staleNote = new Note(note);
    var currentNote = dbHelper.getNote(note.get_id());
    currentNote.setCategory(category);
    currentNote.setContent("current content with #work");
    dbHelper.updateNote(currentNote, false);

    var saved = runReminderUpdate(staleNote);

    assertNotNull(saved);
    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(category, reloaded.getCategory());
    assertEquals("current content with #work", reloaded.getContent());
    assertNotEquals(currentNote.getAlarm(), reloaded.getAlarm());
  }

  @Test
  public void reminderUpdateDoesNotResurrectDeletedNote() throws Exception {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    dbHelper.deleteNote(note);

    var saved = runReminderUpdate(staleNote);

    assertNull(saved);
    assertNull(dbHelper.getNote(note.get_id()));
  }

  @Test
  public void batchRecurrenceUpdateKeepsCurrentCategoryAndContent() {
    var category = new Category(9403L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    var first = createRecurringNote("first stale content");
    var second = createRecurringNote("second stale content");
    var staleNotes = new Note[]{new Note(first), new Note(second)};
    var firstCurrent = dbHelper.getNote(first.get_id());
    firstCurrent.setCategory(category);
    firstCurrent.setContent("first current content");
    dbHelper.updateNote(firstCurrent, false);
    var secondCurrent = dbHelper.getNote(second.get_id());
    secondCurrent.setCategory(category);
    secondCurrent.setContent("second current content");
    dbHelper.updateNote(secondCurrent, false);

    var intent = new Intent(ApplicationProvider.getApplicationContext(), SnoozeActivity.class);
    intent.putExtra(INTENT_NOTE, staleNotes);
    activityRule.launchActivity(intent);
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> activityRule.getActivity().onRecurrenceReminderPicked(RECURRENCE));

    waitForNextReminder(first.get_id(), firstCurrent.getAlarm());
    waitForNextReminder(second.get_id(), secondCurrent.getAlarm());
    var firstReloaded = dbHelper.getNote(first.get_id());
    var secondReloaded = dbHelper.getNote(second.get_id());
    assertEquals(category, firstReloaded.getCategory());
    assertEquals("first current content", firstReloaded.getContent());
    assertEquals(category, secondReloaded.getCategory());
    assertEquals("second current content", secondReloaded.getContent());
  }

  @Test
  public void doneWithStaleParcelAfterPermanentDeletionDismissesNotification() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    dbHelper.deleteNote(note);

    launchDoneAction(staleNote);

    waitForNotificationDismissed(note.get_id());
    assertNull(dbHelper.getNote(note.get_id()));
    assertFalse(
        ReminderHelper.checkReminder(ApplicationProvider.getApplicationContext(), staleNote));
  }

  @Test
  public void doneWithStaleParcelAfterTrashKeepsTrashedStateAndReminder() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    dbHelper.trashNote(note, true);
    var alarmBefore = dbHelper.getNote(note.get_id()).getAlarm();

    launchDoneAction(staleNote);

    waitForNotificationDismissed(note.get_id());
    waitForReminderWrite(note.get_id(), alarmBefore);
    var reloaded = dbHelper.getNote(note.get_id());
    assertTrue(reloaded.isTrashed());
    assertEquals(alarmBefore, reloaded.getAlarm());
    assertFalse(
        ReminderHelper.checkReminder(ApplicationProvider.getApplicationContext(), reloaded));
  }

  @Test
  public void snoozeWithRemovedAlarmDismissesWithoutScheduling() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    var current = dbHelper.getNote(note.get_id());
    current.setAlarm(null);
    current.setRecurrenceRule(null);
    dbHelper.updateNote(current, false);

    launchReminderAction(ACTION_SNOOZE, staleNote);

    waitForNotificationDismissed(note.get_id());
    var reloaded = dbHelper.getNote(note.get_id());
    assertNull(reloaded.getAlarm());
    assertFalse(
        ReminderHelper.checkReminder(ApplicationProvider.getApplicationContext(), reloaded));
  }

  @Test
  public void snoozeWithChangedAlarmDismissesWithoutScheduling() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    var changedAlarm = String.valueOf(Calendar.getInstance().getTimeInMillis() + 120_000);
    var current = dbHelper.getNote(note.get_id());
    current.setAlarm(changedAlarm);
    dbHelper.updateNote(current, false);

    launchReminderAction(ACTION_SNOOZE, staleNote);

    waitForNotificationDismissed(note.get_id());
    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals(changedAlarm, reloaded.getAlarm());
    assertFalse(
        ReminderHelper.checkReminder(ApplicationProvider.getApplicationContext(), reloaded));
  }

  @Test
  public void snoozePersistsRequestedAlarmAndResetsFired() {
    Context context = ApplicationProvider.getApplicationContext();
    var category = new Category(9405L, "Work", "work category", "#123456");
    dbHelper.updateCategory(category);
    var note = createSnoozableNote("content");
    note.setCategory(category);
    dbHelper.updateNote(note, false);
    String previousAlarm = note.getAlarm();
    long previousLastModification = note.getLastModification();
    long earliestSnooze = System.currentTimeMillis() + SNOOZE_DELAY_MILLIS;

    awaitNoteUpdate(note, () -> launchReminderAction(ACTION_SNOOZE, new Note(note)));

    long latestSnooze = System.currentTimeMillis() + SNOOZE_DELAY_MILLIS;
    var reloaded = dbHelper.getNote(note.get_id());
    long snoozedAlarm = Long.parseLong(reloaded.getAlarm());
    assertTrue("Snooze time was not persisted",
        snoozedAlarm >= earliestSnooze && snoozedAlarm <= latestSnooze);
    assertNotEquals(previousAlarm, reloaded.getAlarm());
    assertFalse(reloaded.isReminderFired());
    assertEquals("content", reloaded.getContent());
    assertEquals(category, reloaded.getCategory());
    assertEquals(previousLastModification, reloaded.getLastModification().longValue());
    assertTrue(ReminderHelper.checkReminder(context, reloaded));
  }

  @Test
  public void snoozeThenEditAndFireKeepsCurrentContentAndReminder() {
    Context context = ApplicationProvider.getApplicationContext();
    setSnoozeDelayMinutes(120);
    var note = createSnoozableNote("stale content");
    awaitNoteUpdate(note, () -> launchReminderAction(ACTION_SNOOZE, new Note(note)));
    var snoozed = dbHelper.getNote(note.get_id());
    String snoozedAlarm = snoozed.getAlarm();
    assertFalse(snoozed.isReminderFired());
    var scheduledReminder = findScheduledReminder(context, snoozed);
    assertNotNull("Snooze was not scheduled", scheduledReminder);

    var edited = dbHelper.getNote(note.get_id());
    edited.setContent("edited content");
    dbHelper.updateNote(edited, false);
    long editedLastModification = dbHelper.getNote(note.get_id()).getLastModification();
    notificationManager.cancelAll();

    awaitNoteUpdate(note, () -> sendReminder(scheduledReminder));

    var reloaded = dbHelper.getNote(note.get_id());
    assertEquals("edited content", reloaded.getContent());
    assertEquals(snoozedAlarm, reloaded.getAlarm());
    assertEquals(editedLastModification, reloaded.getLastModification().longValue());
    var notification = waitForNotification(note.get_id());
    assertNotNull("The snoozed reminder notification was not shown", notification);
    assertEquals("edited content", notification.extras.getString(Notification.EXTRA_TEXT));
  }

  @Test
  public void recurringSnoozePersistsRequestedAlarmThenAdvancesAfterFiring() {
    Context context = ApplicationProvider.getApplicationContext();
    var note = createSnoozableNote("recurring content", RECURRENCE);
    long earliestSnooze = System.currentTimeMillis() + SNOOZE_DELAY_MILLIS;

    awaitNoteUpdate(note, () -> launchReminderAction(ACTION_SNOOZE, new Note(note)));

    long latestSnooze = System.currentTimeMillis() + SNOOZE_DELAY_MILLIS;
    var snoozed = dbHelper.getNote(note.get_id());
    long snoozedAlarm = Long.parseLong(snoozed.getAlarm());
    assertTrue("Requested snooze was not persisted",
        snoozedAlarm >= earliestSnooze && snoozedAlarm <= latestSnooze);
    assertFalse(snoozed.isReminderFired());
    assertEquals(RECURRENCE, snoozed.getRecurrenceRule());
    var scheduledReminder = findScheduledReminder(context, snoozed);
    assertNotNull("Requested snooze was not scheduled", scheduledReminder);

    awaitNoteUpdate(note, () -> sendReminder(scheduledReminder));

    var advanced = dbHelper.getNote(note.get_id());
    long expectedNextReminder =
        RecurrenceHelper.nextReminderFromRecurrenceRule(snoozedAlarm, snoozedAlarm, RECURRENCE);
    assertEquals(expectedNextReminder, Long.parseLong(advanced.getAlarm()));
    assertFalse(advanced.isReminderFired());
    assertTrue(ReminderHelper.checkReminder(context, advanced));
  }

  @Test
  public void scheduleAllRemindersRearmsSnoozedReminder() {
    Context context = ApplicationProvider.getApplicationContext();
    var note = createSnoozableNote("content");

    awaitNoteUpdate(note, () -> launchReminderAction(ACTION_SNOOZE, new Note(note)));

    var snoozed = dbHelper.getNote(note.get_id());
    String snoozedAlarm = snoozed.getAlarm();
    assertFalse(snoozed.isReminderFired());
    ReminderHelper.removeReminder(context, snoozed);
    assertFalse(ReminderHelper.checkReminder(context, snoozed));

    ReminderHelper.scheduleAllReminders(context);

    assertTrue(ReminderHelper.checkReminder(context, snoozed));
    assertEquals(snoozedAlarm, dbHelper.getNote(note.get_id()).getAlarm());
  }

  @Test
  public void postponeWithRemovedAlarmDismissesWithoutCrashing() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    var current = dbHelper.getNote(note.get_id());
    current.setAlarm(null);
    current.setRecurrenceRule(null);
    dbHelper.updateNote(current, false);

    launchReminderAction(ACTION_POSTPONE, staleNote);

    waitForNotificationDismissed(note.get_id());
    waitForActivityToFinish();
    assertNull(dbHelper.getNote(note.get_id()).getAlarm());
  }

  @Test
  public void postponeWithChangedAlarmDismissesWithoutOpeningPicker() {
    var note = createRecurringNote("content");
    var staleNote = new Note(note);
    showPinnedNotification(note);
    var changedAlarm = String.valueOf(Calendar.getInstance().getTimeInMillis() + 120_000);
    var current = dbHelper.getNote(note.get_id());
    current.setAlarm(changedAlarm);
    dbHelper.updateNote(current, false);

    launchReminderAction(ACTION_POSTPONE, staleNote);

    waitForNotificationDismissed(note.get_id());
    waitForActivityToFinish();
    assertEquals(changedAlarm, dbHelper.getNote(note.get_id()).getAlarm());
  }

  @Test
  public void reminderUpdateSkipsTrashedNote() throws Exception {
    var note = createRecurringNote("content");
    note.setTrashed(true);
    dbHelper.updateNote(note, false);
    var alarmBefore = note.getAlarm();

    var saved = runReminderUpdate(new Note(note));

    assertNull(saved);
    assertEquals(alarmBefore, dbHelper.getNote(note.get_id()).getAlarm());
  }

  private void launchReminderAction(String action, Note staleNote) {
    var intent = IntentHelper.getNoteIntent(ApplicationProvider.getApplicationContext(),
        SnoozeActivity.class, action, staleNote);
    activityRule.launchActivity(intent);
  }

  private void waitForActivityToFinish() {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var activity = activityRule.getActivity();
      if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
        return;
      }
      sleep(POLL_INTERVAL);
    }
    var activity = activityRule.getActivity();
    assertTrue("SnoozeActivity did not finish",
        activity == null || activity.isFinishing() || activity.isDestroyed());
  }

  private void launchDoneAction(Note staleNote) {
    var intent = new Intent(ApplicationProvider.getApplicationContext(), SnoozeActivity.class);
    intent.setAction(ACTION_DISMISS);
    intent.putExtra(INTENT_NOTE, (android.os.Parcelable) staleNote);
    activityRule.launchActivity(intent);
  }

  private void showPinnedNotification(Note note) {
    new NotificationsHelper(ApplicationProvider.getApplicationContext())
        .createOngoingNotification(NotificationChannelNames.PINNED,
            R.drawable.ic_stat_notification, note.getTitle(), null)
        .setMessage(note.getContent())
        .show(note.get_id());
  }

  private void waitForNotificationDismissed(long noteId) {
    var notificationManager = (NotificationManager) ApplicationProvider.getApplicationContext()
        .getSystemService(Context.NOTIFICATION_SERVICE);
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      if (!isNotificationActive(notificationManager, noteId)) {
        return;
      }
      sleep(POLL_INTERVAL);
    }
    assertFalse("The pinned notification was not dismissed",
        isNotificationActive(notificationManager, noteId));
  }

  private boolean isNotificationActive(NotificationManager notificationManager, long noteId) {
    for (var activeNotification : notificationManager.getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(noteId).equals(activeNotification.getTag())) {
        return true;
      }
    }
    return false;
  }

  private void waitForReminderWrite(long noteId, String previousAlarm) {
    long deadline = System.currentTimeMillis() + 1000;
    while (System.currentTimeMillis() < deadline) {
      var note = dbHelper.getNote(noteId);
      if (note != null && !previousAlarm.equals(note.getAlarm())) {
        return;
      }
      sleep(POLL_INTERVAL);
    }
  }

  private void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void setSnoozeDelayMinutes(int minutes) {
    prefs.edit()
        .putString("settings_notification_snooze_delay", String.valueOf(minutes))
        .commit();
  }

  private Note createSnoozableNote(String content) {
    return createSnoozableNote(content, null);
  }

  private Note createSnoozableNote(String content, String recurrenceRule) {
    var note = new Note();
    note.setTitle("Snoozed note");
    note.setContent(content);
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() - 60_000));
    note.setRecurrenceRule(recurrenceRule);
    note = dbHelper.updateNote(note, false);
    dbHelper.setReminderFired(note.get_id(), true);
    return dbHelper.getNote(note.get_id());
  }

  private void awaitNoteUpdate(Note note, Runnable action) {
    var latch = new CountDownLatch(1);
    Long noteId = note.get_id();
    Object subscriber = new Object() {
      public void onEvent(NotesUpdatedEvent event) {
        if (event.getNotes().stream().anyMatch(updated -> noteId.equals(updated.get_id()))) {
          latch.countDown();
        }
      }
    };
    EventBus.getDefault().register(subscriber);
    try {
      action.run();
      assertTrue("Note update did not complete", latch.await(TIMEOUT, TimeUnit.MILLISECONDS));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError("Interrupted waiting for note update", e);
    } finally {
      EventBus.getDefault().unregister(subscriber);
    }
  }

  private PendingIntent findScheduledReminder(Context context, Note note) {
    var intent = new Intent(context, AlarmReceiver.class);
    return PendingIntent.getBroadcast(context, note.getCreation().intValue(), intent,
        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
  }

  private void sendReminder(PendingIntent scheduledReminder) {
    try {
      scheduledReminder.send();
    } catch (PendingIntent.CanceledException e) {
      throw new AssertionError("Scheduled reminder was cancelled", e);
    }
  }

  private Notification waitForNotification(long noteId) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var notification = findNotification(noteId);
      if (notification != null) {
        return notification;
      }
      sleep(POLL_INTERVAL);
    }
    return findNotification(noteId);
  }

  private Notification findNotification(long noteId) {
    for (var activeNotification : notificationManager.getActiveNotifications()) {
      if (activeNotification.getId() == 0
          && String.valueOf(noteId).equals(activeNotification.getTag())) {
        return activeNotification.getNotification();
      }
    }
    return null;
  }

  private Note runReminderUpdate(Note source) throws Exception {
    var task = SaveNoteTask.forReminderUpdate(true);
    InstrumentationRegistry.getInstrumentation().runOnMainSync(
        () -> task.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, source));
    return task.get(5, TimeUnit.SECONDS);
  }

  private Note createRecurringNote(String content) {
    var note = new Note();
    note.setTitle("Recurring reminder");
    note.setContent(content);
    note.setAlarm(String.valueOf(Calendar.getInstance().getTimeInMillis() + 60_000));
    note.setRecurrenceRule(RECURRENCE);
    dbHelper.updateNote(note, false);
    return note;
  }

  private void waitForNextReminder(long noteId, String previousAlarm) {
    long deadline = System.currentTimeMillis() + TIMEOUT;
    while (System.currentTimeMillis() < deadline) {
      var note = dbHelper.getNote(noteId);
      if (note != null && !previousAlarm.equals(note.getAlarm())) {
        return;
      }
      try {
        Thread.sleep(POLL_INTERVAL);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
    assertNotEquals("The recurring reminder was not saved", previousAlarm,
        dbHelper.getNote(noteId).getAlarm());
  }

}
