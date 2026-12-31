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

package it.feio.android.omninotes.helpers;

import static it.feio.android.omninotes.utils.ConstantsBase.PREF_BACKUP_FOLDER_URI;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_PASSWORD;
import static java.util.stream.IntStream.range;
import static org.junit.Assert.*;

import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.lazygeniouz.dfc.file.DocumentFileCompat;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.exceptions.BackupException;
import it.feio.android.omninotes.exceptions.checked.BackupAttachmentException;
import it.feio.android.omninotes.helpers.notifications.NotificationsHelper;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.Constants;
import it.feio.android.omninotes.utils.Security;
import it.feio.android.omninotes.utils.StorageHelper;
import it.feio.android.omninotes.utils.TextHelper;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class BackupHelperTest extends BaseAndroidTestCase {

  private DocumentFileCompat backupDir;
  private DocumentFileCompat attachmentsBackupDir;


  @Before
  public void setUp() throws IOException {
    backupDir = DocumentFileCompat.Companion.fromFile(testContext, Files.createTempDirectory("backupDir").toFile());
    attachmentsBackupDir = backupDir.createDirectory(StorageHelper.getAttachmentDir().getName());
    assertTrue(attachmentsBackupDir.canWrite());
  }

  @After
  public void tearDown() {
    if (backupDir.exists()) {
      backupDir.delete();
    }
  }

  @Test
  public void checkUtilityClassWellDefined() throws Exception {
    assertUtilityClassWellDefined(BackupHelper.class);
  }

  @Test
  public void getBackupNoteFile() {
    Note note = createTestNote("Note", "content", 0);
    DocumentFileCompat backupFile = BackupHelper.getBackupNoteFile(backupDir, note);

    assertTrue(backupFile.exists());
    assertTrue(StringUtils.isNotEmpty(backupFile.getExtension()));
  }

  @Test
  public void exportNotes_nothingToExport() throws IOException {
    var backupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("testBackupFolder").toFile());

    BackupHelper.exportNotes(backupDir);

    assertTrue(backupDir.exists());
    assertTrue(backupDir.findFile(".nomedia").exists());
    assertEquals(1, backupDir.listFiles().size());
  }

  @Test
  public void exportNotes() throws IOException {
    range(1, 4).forEach(i -> createTestNote("Note" + i, "content" + i, 1));
    var backupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("testBackupFolder").toFile());

    BackupHelper.exportNotes(backupDir);

    assertTrue(backupDir.exists());
    assertTrue(backupDir.findFile(".nomedia").exists());
    assertEquals(4, backupDir.listFiles().size());
  }

  @Test
  public void exportNotes_notifiesNoteProgress() {
    List<String> messages = new ArrayList<>();
    NotificationsHelper notificationsHelper = new NotificationsHelper(testContext) {
      @Override
      public void updateMessage(String message) {
        messages.add(message);
      }
    };
    createTestNote("Note1", "content1", 0, 1000L);
    createTestNote("Note2", "content2", 0, 2000L);

    BackupHelper.exportNotes(backupDir, notificationsHelper);

    assertEquals(2, messages.size());
    assertEquals(testContext.getString(R.string.backup_note_progress, 1, 2), messages.get(0));
    assertEquals(testContext.getString(R.string.backup_note_progress, 2, 2), messages.get(1));
  }

  @Test
  public void getBackupEntries_excludesLogsFolder() {
    String backupName = "backup";
    backupDir.createDirectory("logs");
    backupDir.createDirectory(backupName);

    var entries = BackupHelper.getBackupEntries(backupDir);

    assertTrue(entries.contains(backupName));
    assertFalse(entries.contains("logs"));
  }

  @Test
  public void exportNote() {
    Note note = createTestNote("test title", "test content", 0);

    BackupHelper.exportNote(backupDir, note);

    var noteFiles = backupDir.listFiles().stream()
        .filter(f -> f.getName().matches("\\d{13}.json"))
        .collect(Collectors.toList());
    assertEquals(1, noteFiles.size());
    var retrievedNote = noteFiles.stream().map(BackupHelper::importNote).findFirst().get();
    assertEquals(note, retrievedNote);
  }

  @Test
  public void exportAttachments() throws IOException {
    Note note = createTestNote("test title", "test content", 1);

    BackupHelper.exportAttachments(null, attachmentsBackupDir,
        note.getAttachmentsList(), note.getAttachmentsListOld());

    String retrievedAttachmentContent = DocumentFileHelper.readContent(testContext,
        attachmentsBackupDir.findFile(
            FilenameUtils.getName(note.getAttachmentsList().get(0).getUriPath())));
    assertEquals(
        FileUtils.readFileToString(new File(note.getAttachmentsList().get(0).getUri().getPath())),
        retrievedAttachmentContent
    );
  }

  @Test
  public void importNote() throws IOException {
    var note = createTestNote("test title", "test content", 0);
    var noteFile = File.createTempFile(String.valueOf(note.get_id()), ".json");
    FileUtils.write(noteFile, note.toJSON());

    var importedNote = BackupHelper.importNote(DocumentFileCompat.Companion.fromFile(testContext, noteFile));

    assertNotNull(importedNote);
    assertEquals(note.getTitle(), importedNote.getTitle());
    assertEquals(note.getContent(), importedNote.getContent());
  }

  @Test
  public void importNote_lockedAndPasswordIsSet() throws IOException {
    var password = "uglypassword";
    var content = "test content";
    Prefs.putString(PREF_PASSWORD, Security.md5(password));
    var note = createTestNote("test title",
        Security.encrypt(content, Prefs.getString(PREF_PASSWORD, "")), 0);
    note.setLocked(true);
    var noteFile = File.createTempFile(String.valueOf(note.get_id()), ".json");
    FileUtils.write(noteFile, note.toJSON());

    var importedNote = BackupHelper.importNote(DocumentFileCompat.Companion.fromFile(testContext, noteFile));

    assertNotNull(Prefs.getString(PREF_PASSWORD, ""));
    assertNotNull(importedNote);
    assertEquals(note.getTitle(), importedNote.getTitle());
    assertEquals(content, importedNote.getContent());
  }

  @Test
  public void importNote_lockedButNoPasswordIsSet() throws IOException {
    var password = "uglypassword";
    var content = "test content";
    var note = createTestNote("test title", Security.encrypt(content, password), 0);
    note.setLocked(true);
    var noteFile = File.createTempFile(String.valueOf(note.get_id()), ".json");
    FileUtils.write(noteFile, note.toJSON());

    var importedNote = BackupHelper.importNote(DocumentFileCompat.Companion.fromFile(testContext, noteFile));

    assertTrue(StringUtils.isBlank(Prefs.getString(PREF_PASSWORD, "")));
    assertNull(importedNote);
  }

  @Test
  public void importAttachments() {
    Attachment attachment = createTestAttachmentBackup();

    var result = BackupHelper.importAttachments(backupDir, null);

    assertEquals(1, result.getExpected());
    assertEquals(1, result.getActual());
    assertTrue(new File(attachment.getUri().getPath()).exists());
  }

  @Test
  public void exportAttachments_missingSourceFileIsNotCountedAsExported() {
    Note note = createTestNote("test title", "test content", 1);
    File source = new File(note.getAttachmentsList().get(0).getUri().getPath());
    assertTrue(source.delete());
    List<String> messages = new ArrayList<>();
    NotificationsHelper notificationsHelper = new NotificationsHelper(testContext) {
      @Override
      public void updateMessage(String message) {
        messages.add(message);
      }
    };

    var count = BackupHelper.exportAttachments(backupDir, notificationsHelper);

    assertEquals(1, count.getExpected());
    assertEquals(0, count.getActual());
    assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(count.getExpected(),
        count.getActual()));
    String expectedMessage = TextHelper.capitalize(testContext.getString(R.string.attachment))
        + " 0/1 (1 " + testContext.getString(R.string.failed) + ")";
    assertEquals(expectedMessage, messages.get(0));
    assertEquals("Attachments 0/1: check the log",
        BackupProcessHelper.formatAttachmentsSummary(count.getExpected(), count.getActual(),
            testContext.getString(R.string.backup_attachments_summary),
            testContext.getString(R.string.backup_attachments_summary_warning)));
  }

  @Test
  public void importAttachments_missingBackupFileReportsMismatch() {
    Attachment missingAttachment = new Attachment(
        Uri.fromFile(new File(StorageHelper.getAttachmentDir(), "missingAttachment")),
        Constants.MIME_TYPE_FILES);
    dbHelper.updateAttachment(missingAttachment);

    var count = BackupHelper.importAttachments(backupDir, null);

    assertEquals(1, count.getExpected());
    assertEquals(0, count.getActual());
    assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(count.getExpected(),
        count.getActual()));
    assertEquals("Attachments 0/1: check the log",
        BackupProcessHelper.formatAttachmentsSummary(count.getExpected(), count.getActual(),
            testContext.getString(R.string.backup_attachments_summary),
            testContext.getString(R.string.backup_attachments_summary_warning)));
  }

  @Test
  public void importAttachments_missingAttachmentsFolderReportsMismatch() throws IOException {
    createTestNote("test title", "test content", 1);
    var emptyBackupDir = DocumentFileCompat.Companion.fromFile(testContext,
        Files.createTempDirectory("emptyBackupDir").toFile());

    var count = BackupHelper.importAttachments(emptyBackupDir, null);

    assertEquals(1, count.getExpected());
    assertEquals(0, count.getActual());
    assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(count.getExpected(),
        count.getActual()));
  }

  @Test
  public void importAttachments_copyFailureIsNotCountedAsImported() {
    Attachment attachment = createTestAttachmentBackup();
    File destination = new File(StorageHelper.getAttachmentDir(),
        attachment.getUri().getLastPathSegment());
    if (destination.exists()) {
      assertTrue(destination.delete());
    }
    assertTrue(destination.mkdir());

    try {
      var count = BackupHelper.importAttachments(backupDir, null);

      assertEquals(1, count.getExpected());
      assertEquals(0, count.getActual());
      assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(count.getExpected(),
          count.getActual()));
    } finally {
      assertTrue(destination.delete());
    }
  }

  @Test
  public void importAttachment() throws BackupAttachmentException {
    Attachment attachment = createTestAttachmentBackup();

    BackupHelper.importAttachment(attachmentsBackupDir.listFiles(), StorageHelper.getAttachmentDir(), attachment);
    LogDelegate.i("checking " + attachment.getUri().getPath());

    assertTrue(new File(attachment.getUri().getPath()).exists());
  }

  @Test
  public void getBackupFolderPath() {
    Prefs.putString(PREF_BACKUP_FOLDER_URI, "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FOmni%20Notes/document/primary%3ADocuments%2FOmni%20Notes");

    var backupFolder = BackupHelper.getBackupFolderPath();

    assertEquals("Documents/Omni Notes", backupFolder);
  }

  private Attachment createTestAttachmentBackup() {
    var testAttachment = attachmentsBackupDir.createFile("", "testAttachment");
    if (!testAttachment.exists() || !testAttachment.canRead()) {
      throw new BackupException("Error during test", null);
    }

    Attachment attachment = new Attachment(
        Uri.fromFile(new File(StorageHelper.getAttachmentDir(), testAttachment.getName())),
        Constants.MIME_TYPE_FILES);
    dbHelper.updateAttachment(attachment);

    return attachment;
  }

}
