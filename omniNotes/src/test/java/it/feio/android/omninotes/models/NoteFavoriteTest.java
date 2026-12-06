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

package it.feio.android.omninotes.models;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import it.feio.android.omninotes.commons.models.BaseNote;
import org.junit.Test;

public class NoteFavoriteTest {

  @Test
  public void favoriteOnlyChangeIsDetected() {
    Note persisted = note();
    Note editor = new Note(persisted);
    editor.setFavorite(true);

    assertTrue(editor.isChanged(persisted));
  }

  @Test
  public void unchangedFavoriteStateIsNotChanged() {
    Note persisted = note();
    Note editor = new Note(persisted);

    assertFalse(editor.isChanged(persisted));
  }

  @Test
  public void contentChangeIsStillDetected() {
    Note persisted = note();
    Note editor = new Note(persisted);
    editor.setTitle("edited");

    assertTrue(editor.isChanged(persisted));
  }

  @Test
  public void favoriteChangeIsDetectedThroughBaseNoteReference() {
    Note persisted = note();
    BaseNote baseNote = new Note(persisted);
    Note editor = new Note(persisted);
    editor.setFavorite(true);

    assertTrue(editor.isChanged(baseNote));
  }

  private static Note note() {
    Note note = new Note();
    note.set_id(42L);
    note.setTitle("title");
    note.setContent("content");
    return note;
  }
}