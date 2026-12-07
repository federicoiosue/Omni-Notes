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

import static it.feio.android.checklistview.interfaces.Constants.CHECKED_SYM;
import static it.feio.android.checklistview.interfaces.Constants.UNCHECKED_SYM;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ChecklistHelper {

  public static boolean isChecklistItem(String line) {
    return line != null && (line.startsWith(UNCHECKED_SYM) || line.startsWith(CHECKED_SYM));
  }

  public static String toggleAt(String content, int lineIndex) {
    if (content == null || content.isEmpty() || lineIndex < 0) {
      return null;
    }
    String[] lines = content.split("\n", -1);
    if (lineIndex >= lines.length) {
      return null;
    }
    String line = lines[lineIndex];
    if (line.startsWith(UNCHECKED_SYM)) {
      lines[lineIndex] = CHECKED_SYM + line.substring(UNCHECKED_SYM.length());
    } else if (line.startsWith(CHECKED_SYM)) {
      lines[lineIndex] = UNCHECKED_SYM + line.substring(CHECKED_SYM.length());
    } else {
      return null;
    }
    return String.join("\n", lines);
  }

}
