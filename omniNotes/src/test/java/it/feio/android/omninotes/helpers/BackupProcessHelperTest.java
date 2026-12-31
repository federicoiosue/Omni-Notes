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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import it.feio.android.omninotes.BaseUnitTest;
import org.junit.Test;

public class BackupProcessHelperTest extends BaseUnitTest {

  @Test
  public void checkUtilityClassWellDefined() throws Exception {
    assertUtilityClassWellDefined(BackupProcessHelper.class);
  }

  @Test
  public void filtersOnlyLogsFolderFromBackupEntries() {
    assertArrayEquals(new String[]{"backup", "Logs", "logs-old"},
        BackupProcessHelper.filterBackupEntries(
            new String[]{null, "backup", "logs", "Logs", "logs-old"}));
    assertArrayEquals(new String[0], BackupProcessHelper.filterBackupEntries(null));
  }

  @Test
  public void splitsDuration() {
    assertArrayEquals(new long[]{0, 0}, BackupProcessHelper.splitDuration(0));
    assertArrayEquals(new long[]{0, 59}, BackupProcessHelper.splitDuration(59_999));
    assertArrayEquals(new long[]{1, 0}, BackupProcessHelper.splitDuration(60_000));
    assertArrayEquals(new long[]{2, 5}, BackupProcessHelper.splitDuration(125_000));
  }

  @Test
  public void detectsAttachmentsCountMismatch() {
    assertFalse(BackupProcessHelper.isAttachmentsCountMismatch(5, 5));
    assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(5, 4));
    assertTrue(BackupProcessHelper.isAttachmentsCountMismatch(4, 5));
  }

  @Test
  public void formatsAttachmentsSummary() {
    String summary = "Attachments %1$d/%2$d";
    String warning = "Attachments %1$d/%2$d: check the log";

    assertEquals("Attachments 5/5",
        BackupProcessHelper.formatAttachmentsSummary(5, 5, summary, warning));
    assertEquals("Attachments 4/5: check the log",
        BackupProcessHelper.formatAttachmentsSummary(5, 4, summary, warning));
  }
}