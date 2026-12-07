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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SingleNoteContentParser {

  public static List<Row> parse(String content) {
    if (content == null || content.isEmpty()) {
      return Collections.emptyList();
    }

    String[] lines = content.split("\n", -1);
    List<Row> rows = new ArrayList<>(lines.length);
    for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
      String line = lines[lineIndex];
      if (line.isEmpty()) {
        rows.add(new Row(RowType.EMPTY, "", lineIndex, false));
      } else if (ChecklistHelper.isChecklistItem(line)) {
        boolean checked = line.startsWith(CHECKED_SYM);
        String prefix = checked ? CHECKED_SYM : UNCHECKED_SYM;
        rows.add(new Row(RowType.CHECKLIST, line.substring(prefix.length()), lineIndex, checked));
      } else {
        rows.add(new Row(RowType.TEXT, line, lineIndex, false));
      }
    }
    return rows;
  }

  public enum RowType {
    TEXT, CHECKLIST, EMPTY
  }

  public static final class Row {

    private final RowType type;
    private final String text;
    private final int lineIndex;
    private final boolean checked;

    public Row(RowType type, String text, int lineIndex, boolean checked) {
      this.type = type;
      this.text = text;
      this.lineIndex = lineIndex;
      this.checked = checked;
    }

    public RowType getType() {
      return type;
    }

    public String getText() {
      return text;
    }

    public int getLineIndex() {
      return lineIndex;
    }

    public boolean isChecked() {
      return checked;
    }
  }

}