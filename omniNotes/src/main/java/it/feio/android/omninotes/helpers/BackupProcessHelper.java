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

import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import lombok.experimental.UtilityClass;

@UtilityClass
public final class BackupProcessHelper {

  private static final String LOGS_FOLDER_NAME = "logs";

  public static boolean isVisibleBackupEntry(String entryName) {
    return entryName != null && !LOGS_FOLDER_NAME.equals(entryName);
  }

  public static String[] filterBackupEntries(String[] entryNames) {
    if (entryNames == null) {
      return new String[0];
    }
    return Arrays.stream(entryNames)
        .filter(BackupProcessHelper::isVisibleBackupEntry)
        .toArray(String[]::new);
  }

  public static long[] splitDuration(long elapsedMillis) {
    long totalSeconds = TimeUnit.MILLISECONDS.toSeconds(elapsedMillis);
    return new long[]{totalSeconds / 60, totalSeconds % 60};
  }

  public static boolean isAttachmentsCountMismatch(int expected, int actual) {
    return expected != actual;
  }

  public static String formatAttachmentsSummary(int expected, int actual,
      String summaryFormat, String mismatchFormat) {
    String format = isAttachmentsCountMismatch(expected, actual) ? mismatchFormat : summaryFormat;
    return String.format(format, actual, expected);
  }

  public static final class AttachmentsCount {

    private final int expected;
    private final int actual;

    public AttachmentsCount(int expected, int actual) {
      this.expected = expected;
      this.actual = actual;
    }

    public int getExpected() {
      return expected;
    }

    public int getActual() {
      return actual;
    }
  }
}