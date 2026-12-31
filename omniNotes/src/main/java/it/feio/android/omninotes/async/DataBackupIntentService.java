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

package it.feio.android.omninotes.async;

import static android.app.PendingIntent.FLAG_UPDATE_CURRENT;
import static it.feio.android.omninotes.helpers.IntentHelper.immutablePendingIntentFlag;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_RESTART_APP;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_BACKUP_FOLDER_URI;

import android.annotation.TargetApi;
import android.app.IntentService;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build.VERSION_CODES;
import android.os.SystemClock;
import com.lazygeniouz.dfc.file.DocumentFileCompat;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.exceptions.BackupException;
import it.feio.android.omninotes.helpers.BackupHelper;
import it.feio.android.omninotes.helpers.BackupProcessHelper;
import it.feio.android.omninotes.helpers.DocumentFileHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.helpers.notifications.NotificationChannels.NotificationChannelNames;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.listeners.OnAttachingFileListener;
import it.feio.android.omninotes.utils.ReminderHelper;

import java.io.IOException;

public class DataBackupIntentService extends IntentService implements OnAttachingFileListener {

  public static final String INTENT_BACKUP_NAME = "backup_name";
  public static final String ACTION_DATA_EXPORT = "action_data_export";
  public static final String ACTION_DATA_IMPORT = "action_data_import";
  public static final String ACTION_DATA_DELETE = "action_data_delete";

  private NotificationsHelper mNotificationsHelper;

//    {
//        File autoBackupDir = StorageHelper.getBackupDir(Constants.AUTO_BACKUP_DIR);
//        BackupHelper.exportNotes(autoBackupDir);
//        BackupHelper.exportAttachments(autoBackupDir);
//    }


  public DataBackupIntentService() {
    super("DataBackupIntentService");
  }

  @Override
  protected void onHandleIntent(Intent intent) {
    mNotificationsHelper = new NotificationsHelper(this).start(NotificationChannelNames.BACKUPS,
        R.drawable.ic_content_save_white_24dp, getString(R.string.working));

    // If an alarm has been fired a notification must be generated
    if (ACTION_DATA_EXPORT.equals(intent.getAction())) {
      exportData(intent);
    } else if (ACTION_DATA_IMPORT.equals(intent.getAction())) {
      importData(intent);
    } else if (ACTION_DATA_DELETE.equals(intent.getAction())) {
      deleteData(intent);
    }
  }

  private void exportData(Intent intent) {
    long startTime = SystemClock.elapsedRealtime();
    String backupName = intent.getStringExtra(INTENT_BACKUP_NAME);
    var backupDir = DocumentFileCompat.Companion.fromTreeUri(getBaseContext(),
        Uri.parse(Prefs.getString(PREF_BACKUP_FOLDER_URI, null))).createDirectory(backupName);

    BackupHelper.exportNotes(backupDir, mNotificationsHelper);
    var attachmentsCount = BackupHelper.exportAttachments(backupDir, mNotificationsHelper);

    String duration = formatDuration(SystemClock.elapsedRealtime() - startTime);
    LogDelegate.d("Data export completed in " + duration);
    logAttachmentsCount("exported", attachmentsCount);
    var readableBackupFolder = BackupHelper.getBackupFolderPath() + "/" + backupName;
    mNotificationsHelper.finish(getString(R.string.data_export_completed),
        withDuration(readableBackupFolder, duration) + "\n" + attachmentsSummary(attachmentsCount));
  }

  @TargetApi(VERSION_CODES.O)
  private synchronized void importData(Intent intent) {
    var backupDir = DocumentFileCompat.Companion.fromTreeUri(getBaseContext(),
            Uri.parse(Prefs.getString(PREF_BACKUP_FOLDER_URI, null))).listFiles().stream()
        .filter(f -> f.getName().equals(intent.getStringExtra(INTENT_BACKUP_NAME))).findFirst();

    if (!backupDir.isPresent()) {
      throw new BackupException("Backup folder not found", new RuntimeException());
    }

    long startTime = SystemClock.elapsedRealtime();
    BackupProcessHelper.AttachmentsCount attachmentsCount;
    try {
      BackupHelper.restoreNotes(backupDir.get(), mNotificationsHelper);
      attachmentsCount = BackupHelper.importAttachments(backupDir.get(), mNotificationsHelper);
    } finally {
      rescheduleReminders();
    }

    String duration = formatDuration(SystemClock.elapsedRealtime() - startTime);
    LogDelegate.d("Data import completed in " + duration);
    logAttachmentsCount("imported", attachmentsCount);
    mNotificationsHelper.cancel();

    createNotification(intent, this, getString(R.string.data_import_completed),
        withDuration(getString(R.string.click_to_refresh_application), duration) + "\n"
            + attachmentsSummary(attachmentsCount));

    // Performs auto-backup filling after backup restore
//        if (Prefs.getBoolean(Constants.PREF_ENABLE_AUTOBACKUP, false)) {
//            File autoBackupDir = StorageHelper.getBackupDir(Constants.AUTO_BACKUP_DIR);
//            BackupHelper.exportNotes(autoBackupDir);
//            BackupHelper.exportAttachments(autoBackupDir);
//        }
  }

  private synchronized void deleteData(Intent intent) {
    String backupName = intent.getStringExtra(INTENT_BACKUP_NAME);
    var backupDir = DocumentFileCompat.Companion.fromTreeUri(getBaseContext(),
            Uri.parse(Prefs.getString(PREF_BACKUP_FOLDER_URI, null))).listFiles().stream()
        .filter(f -> f.getName().equals(intent.getStringExtra(INTENT_BACKUP_NAME)))
        .findFirst();

    if (backupDir.isPresent()) {
      try {
        if (DocumentFileHelper.delete(backupDir.get())) {
          mNotificationsHelper.finish(getString(R.string.data_deletion_completed),
              backupName + " " + getString(R.string.deleted));
        } else {
          LogDelegate.e("Can't delete backup " + backupName);
          mNotificationsHelper.finish(getString(R.string.data_deletion_error), backupName);
        }
      } catch (IOException e) {
        LogDelegate.e("Can't delete backup " + backupName, e);
        mNotificationsHelper.finish(getString(R.string.data_deletion_error), backupName);
      }
    }
  }

  private String formatDuration(long elapsedMillis) {
    long[] duration = BackupProcessHelper.splitDuration(elapsedMillis);
    if (duration[0] == 0) {
      return getString(R.string.backup_duration_seconds, duration[1]);
    }
    return getString(R.string.backup_duration_minutes_seconds, duration[0], duration[1]);
  }

  private String withDuration(String message, String duration) {
    return message + " (" + getString(R.string.backup_completed_in, duration) + ")";
  }

  private String attachmentsSummary(BackupProcessHelper.AttachmentsCount count) {
    return BackupProcessHelper.formatAttachmentsSummary(count.getExpected(), count.getActual(),
        getString(R.string.backup_attachments_summary),
        getString(R.string.backup_attachments_summary_warning));
  }

  private void logAttachmentsCount(String operation,
      BackupProcessHelper.AttachmentsCount count) {
    String message = "Attachments " + operation + ": " + count.getActual() + "/"
        + count.getExpected();
    if (BackupProcessHelper.isAttachmentsCountMismatch(count.getExpected(), count.getActual())) {
      LogDelegate.w(message);
    } else {
      LogDelegate.d(message);
    }
  }

  private void createNotification(Intent intent, Context context, String title, String message) {
    Intent intentLaunch;
    if (DataBackupIntentService.ACTION_DATA_IMPORT.equals(intent.getAction())) {
      intentLaunch = new Intent(context, MainActivity.class);
      intentLaunch.setAction(ACTION_RESTART_APP);
    } else {
      intentLaunch = new Intent();
    }
    // Add this bundle to the intent
    intentLaunch.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
    intentLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent notifyIntent = PendingIntent.getActivity(context, 0, intentLaunch,
        immutablePendingIntentFlag(FLAG_UPDATE_CURRENT));

    NotificationsHelper notificationsHelper = new NotificationsHelper(context);
    notificationsHelper.createStandardNotification(NotificationChannelNames.BACKUPS,
        R.drawable.ic_content_save_white_24dp, title, notifyIntent)
        .setMessage(message).setRingtone(Prefs.getString("settings_notification_ringtone", null))
        .setLedActive();
    if (Prefs.getBoolean("settings_notification_vibration", true)) {
      notificationsHelper.setVibration();
    }
    notificationsHelper.show();
  }


  private void rescheduleReminders() {
    try {
      ReminderHelper.scheduleAllReminders(getBaseContext());
    } catch (Exception e) {
      LogDelegate.e("Error rescheduling reminders after a data import", e);
    }
  }


  @Override
  public void onAttachingFileErrorOccurred(Attachment mAttachment) {
  }

  @Override
  public void onAttachingFileFinished(Attachment mAttachment) {
  }

}
