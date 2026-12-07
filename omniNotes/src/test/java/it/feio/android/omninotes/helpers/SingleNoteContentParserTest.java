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
import static it.feio.android.omninotes.helpers.SingleNoteContentParser.RowType.CHECKLIST;
import static it.feio.android.omninotes.helpers.SingleNoteContentParser.RowType.EMPTY;
import static it.feio.android.omninotes.helpers.SingleNoteContentParser.RowType.TEXT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import it.feio.android.omninotes.BaseUnitTest;
import java.util.List;
import org.junit.Test;

public class SingleNoteContentParserTest extends BaseUnitTest {

  @Test
  public void checkUtilityClassWellDefined() throws Exception {
    assertUtilityClassWellDefined(SingleNoteContentParser.class);
  }

  @Test
  public void parsesTextChecklistAndEmptyRowsKeepingOriginalIndexes() {
    String content = "Shopping\n\n" + UNCHECKED_SYM + "milk\n"
        + CHECKED_SYM + "bread\nremember " + UNCHECKED_SYM + "bags";

    List<SingleNoteContentParser.Row> rows = SingleNoteContentParser.parse(content);

    assertEquals(5, rows.size());
    assertRow(rows.get(0), TEXT, "Shopping", 0, false);
    assertRow(rows.get(1), EMPTY, "", 1, false);
    assertRow(rows.get(2), CHECKLIST, "milk", 2, false);
    assertRow(rows.get(3), CHECKLIST, "bread", 3, true);
    assertRow(rows.get(4), TEXT, "remember " + UNCHECKED_SYM + "bags", 4, false);
  }

  @Test
  public void preservesTrailingEmptyLineAndDoesNotRequireFinalNewline() {
    List<SingleNoteContentParser.Row> withTrailingNewline =
        SingleNoteContentParser.parse(UNCHECKED_SYM + "milk\n");
    List<SingleNoteContentParser.Row> withoutTrailingNewline =
        SingleNoteContentParser.parse(UNCHECKED_SYM + "milk");

    assertEquals(2, withTrailingNewline.size());
    assertRow(withTrailingNewline.get(1), EMPTY, "", 1, false);
    assertEquals(1, withoutTrailingNewline.size());
    assertRow(withoutTrailingNewline.get(0), CHECKLIST, "milk", 0, false);
  }

  @Test
  public void nullAndEmptyContentProduceNoRows() {
    assertTrue(SingleNoteContentParser.parse(null).isEmpty());
    assertTrue(SingleNoteContentParser.parse("").isEmpty());
  }

  @Test
  public void longContentIsNotTruncated() {
    String longLine = "a".repeat(5000);
    String content = longLine + "\n" + UNCHECKED_SYM + "b".repeat(5000);

    List<SingleNoteContentParser.Row> rows = SingleNoteContentParser.parse(content);

    assertEquals(2, rows.size());
    assertEquals(longLine, rows.get(0).getText());
    assertEquals("b".repeat(5000), rows.get(1).getText());
    assertEquals(5000, rows.get(1).getText().length());
  }

  private static void assertRow(SingleNoteContentParser.Row row,
      SingleNoteContentParser.RowType type, String text, int lineIndex, boolean checked) {
    assertEquals(type, row.getType());
    assertEquals(text, row.getText());
    assertEquals(lineIndex, row.getLineIndex());
    if (checked) {
      assertTrue(row.isChecked());
    } else {
      assertFalse(row.isChecked());
    }
  }

}