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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import it.feio.android.omninotes.BaseUnitTest;
import org.junit.Test;

public class ChecklistHelperTest extends BaseUnitTest {

  @Test
  public void checkUtilityClassWellDefined() throws Exception {
    assertUtilityClassWellDefined(ChecklistHelper.class);
  }

  @Test
  public void isChecklistItemRecognizesOnlyChecklistLines() {
    assertTrue(ChecklistHelper.isChecklistItem(UNCHECKED_SYM + "milk"));
    assertTrue(ChecklistHelper.isChecklistItem(CHECKED_SYM));
    assertFalse(ChecklistHelper.isChecklistItem("milk"));
    assertFalse(ChecklistHelper.isChecklistItem(" " + UNCHECKED_SYM + "milk"));
    assertFalse(ChecklistHelper.isChecklistItem(""));
    assertFalse(ChecklistHelper.isChecklistItem(null));
  }

  @Test
  public void toggleAtChecksUncheckedItem() {
    String content = UNCHECKED_SYM + "milk\n" + UNCHECKED_SYM + "bread";

    assertEquals(CHECKED_SYM + "milk\n" + UNCHECKED_SYM + "bread",
        ChecklistHelper.toggleAt(content, 0));
  }

  @Test
  public void toggleAtUnchecksCheckedItem() {
    String content = UNCHECKED_SYM + "milk\n" + CHECKED_SYM + "bread";

    assertEquals(UNCHECKED_SYM + "milk\n" + UNCHECKED_SYM + "bread",
        ChecklistHelper.toggleAt(content, 1));
  }

  @Test
  public void toggleAtPreservesEmptyLinesAndTrailingNewline() {
    String content = UNCHECKED_SYM + "milk\n\n" + CHECKED_SYM + "bread\n";

    assertEquals(UNCHECKED_SYM + "milk\n\n" + UNCHECKED_SYM + "bread\n",
        ChecklistHelper.toggleAt(content, 2));
  }

  @Test
  public void toggleAtPreservesContentWithoutTrailingNewline() {
    String content = "\n" + UNCHECKED_SYM + "milk";

    assertEquals("\n" + CHECKED_SYM + "milk", ChecklistHelper.toggleAt(content, 1));
  }

  @Test
  public void toggleAtRejectsNullOrEmptyContent() {
    assertNull(ChecklistHelper.toggleAt(null, 0));
    assertNull(ChecklistHelper.toggleAt("", 0));
  }

  @Test
  public void toggleAtRejectsOutOfRangeIndex() {
    String content = UNCHECKED_SYM + "milk";

    assertNull(ChecklistHelper.toggleAt(content, -1));
    assertNull(ChecklistHelper.toggleAt(content, 1));
  }

  @Test
  public void toggleAtRejectsNonChecklistLine() {
    String content = UNCHECKED_SYM + "milk\nplain text\n" + CHECKED_SYM + "bread";

    assertNull(ChecklistHelper.toggleAt(content, 1));
  }

}
